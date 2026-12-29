package com.travelplanner.ai;

import static com.travelplanner.ai.WorkflowException.Code.*;
import static com.travelplanner.ai.WorkflowJson.MAPPER;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.context.annotation.PropertySource;
import org.springframework.stereotype.Component;

@Component
@Profile("ai-live")
@PropertySource("${travel.ai.config:file:backend/.env.ai}")
final class OpenAiLlmClient implements LlmClient, AutoCloseable {
  private final PromptBuilder prompts;
  private final HttpClient http;
  private final URI endpoint;
  private final String model;
  private final String apiKey;

  OpenAiLlmClient(
      @Value("${TRAVEL_AI_URL}") String url,
      @Value("${TRAVEL_AI_MODEL}") String model,
      @Value("${TRAVEL_AI_API_KEY}") String apiKey)
      throws IOException {
    endpoint = URI.create(url);
    boolean loopback =
        "http".equals(endpoint.getScheme()) && "127.0.0.1".equals(endpoint.getHost());
    if (endpoint.getHost() == null
        || endpoint.getUserInfo() != null
        || endpoint.getQuery() != null
        || endpoint.getFragment() != null
        || (!"https".equals(endpoint.getScheme()) && !loopback)) {
      throw new IllegalArgumentException("TRAVEL_AI_URL must be an HTTPS endpoint");
    }
    if (model.isBlank()
        || model.startsWith("${")
        || apiKey.startsWith("${")
        || !apiKey.matches("[!-~]+")
        || apiKey.startsWith("\"")
        || apiKey.startsWith("'")) {
      throw new IllegalArgumentException("Set TRAVEL_AI_MODEL and TRAVEL_AI_API_KEY in .env.ai");
    }
    this.model = model;
    this.apiKey = apiKey;
    prompts = new PromptBuilder();
    http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  }

  @Override
  public String complete(Task task, ObjectNode input) throws IOException, InterruptedException {
    var request =
        HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(85))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer " + apiKey)
            .POST(
                HttpRequest.BodyPublishers.ofString(prompts.request(task, input, model).toString()))
            .build();
    HttpResponse<String> response;
    try {
      response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    } catch (HttpTimeoutException timeout) {
      throw new WorkflowException(AI_TIMEOUT, timeout);
    }
    int status = response.statusCode();
    if (status == 408 || status == 504) throw new WorkflowException(AI_TIMEOUT, null);
    if (status != 200) {
      // Provider error bodies can echo request data or credentials.
      throw new WorkflowException(AI_FAILED, new IOException("Model HTTP status " + status));
    }
    return decode(task, input, response.body());
  }

  static String decode(Task task, ObjectNode input, String response) {
    try {
      var envelope = MAPPER.readTree(response);
      if ("failed".equals(envelope.path("status").asText())) {
        throw new WorkflowException(AI_FAILED, null);
      }
      if (!"completed".equals(envelope.path("status").asText())) throw invalid();
      String text = null;
      for (var message : envelope.path("output")) {
        if (!"message".equals(message.path("type").asText())) continue;
        for (var part : message.path("content")) {
          if (!"output_text".equals(part.path("type").asText())
              || text != null
              || !part.path("text").isTextual()) throw invalid();
          text = part.get("text").textValue();
        }
      }
      if (text == null) throw invalid();
      var result = MAPPER.readValue(text, ObjectNode.class);
      if (result == null) throw invalid();
      if (task == Task.CHAT) checkEdits(input, result);
      return result.toString();
    } catch (JsonProcessingException malformed) {
      // Do not propagate parser messages containing model output.
      throw invalid();
    }
  }

  // Edit metadata is private to the model protocol. Group 2 only receives reply + itinerary.
  private static void checkEdits(JsonNode input, ObjectNode result) {
    var original = input.path("itinerary");
    var noteChanges = requestedNoteEdits(input.path("messages"), result.remove("note_edits"));
    var removed = result.remove("removed_item_ids");
    var itinerary = result.path("itinerary");
    if (removed == null || !removed.isArray() || itinerary.isMissingNode()) throw invalid();
    if (itinerary.isNull()) {
      if (!removed.isEmpty() || !noteChanges.isEmpty()) throw invalid();
      return;
    }
    var remaining = new HashMap<String, JsonNode>();
    for (var item : itineraryItems(original)) {
      if (item.hasNonNull("item_id")) {
        remaining.put(item.get("item_id").textValue(), item);
      }
    }
    for (var item : itineraryItems(itinerary)) {
      if (!item.hasNonNull("item_id")) continue;
      String id = item.get("item_id").textValue();
      var before = remaining.remove(id);
      if (id == null
          || before == null
          || !Objects.equals(
              before.path("place").path("place_id").textValue(), item.path("place_id").textValue())
          || item.hasNonNull("place_name")) throw invalid();
      boolean changed =
          !Objects.equals(before.path("notes").textValue(), item.path("notes").textValue());
      if (changed != noteChanges.remove(id)
          || (changed && !item.has("notes"))
          || (item.hasNonNull("notes") && !item.get("notes").isTextual())) throw invalid();
    }
    // A model declaration accounts for a missing ID but cannot verify the user's intent.
    for (var id : removed) {
      if (!id.isTextual() || !remaining.containsKey(id.textValue())) throw invalid();
      remaining.remove(id.textValue());
    }
    if (!remaining.isEmpty() || !noteChanges.isEmpty()) throw invalid();
  }

  // The quote ties edits to this turn. Interpreting the request still relies on the model.
  private static HashSet<String> requestedNoteEdits(JsonNode messages, JsonNode edits) {
    var noteChanges = new HashSet<String>();
    if (edits != null) {
      if (!edits.isArray()) throw invalid();
      var latest = messages.path(messages.size() - 1);
      for (var edit : edits) {
        String id = edit.path("item_id").textValue();
        String quote = edit.path("request_quote").textValue();
        if (id == null
            || !noteChanges.add(id)
            || quote == null
            || quote.isBlank()
            || !"user".equals(latest.path("role").textValue())
            || !latest.path("content").asText("").contains(quote)) throw invalid();
      }
    }
    return noteChanges;
  }

  private static List<JsonNode> itineraryItems(JsonNode itinerary) {
    var items = new ArrayList<JsonNode>();
    for (var day : itinerary.path("days")) {
      day.path("items").forEach(items::add);
    }
    itinerary.path("unscheduled").forEach(items::add);
    return items;
  }

  private static WorkflowException invalid() {
    return new WorkflowException(AI_INVALID_OUTPUT, null);
  }

  @Override
  public void close() {
    http.close();
  }
}
