package com.travelplanner.ai;

import static com.travelplanner.ai.WorkflowException.Code.*;
import static com.travelplanner.ai.WorkflowJson.MAPPER;
import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import com.travelplanner.ai.Contracts.*;
import com.travelplanner.ai.LlmClient.Task;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

class OpenAiLlmClientTest {
  private static final String KEY = "test-only-credential";

  @Test
  void defaultProfileNeedsNoFileAndNeverMakesLiveCalls() {
    try (var context = new AnnotationConfigApplicationContext()) {
      context.getEnvironment().setActiveProfiles("test");
      context.register(FakeLlmClient.class, OpenAiLlmClient.class);
      context.refresh();
      assertInstanceOf(FakeLlmClient.class, context.getBean(LlmClient.class));
    }
  }

  @Test
  void liveProfileReadsExternalConfigAndSendsOnlyAliasedData(@TempDir Path dir) throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var body = new AtomicReference<JsonNode>();
    var auth = new AtomicReference<String>();
    server.createContext(
        "/responses",
        exchange -> {
          try (exchange) {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(MAPPER.readTree(exchange.getRequestBody()));
            String generated =
                """
                {"days":[{"day_index":1,"theme":"Explore","items":[
                  {"type":"attraction","place_id":"P1"}]},
                  {"day_index":2,"theme":"Free day","items":[]}]}
                """;
            byte[] bytes = envelope(generated).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
          }
        });
    server.start();
    try (var context = new AnnotationConfigApplicationContext()) {
      var file = dir.resolve(".env.ai");
      Files.writeString(
          file,
          "TRAVEL_AI_URL="
              + url(server)
              + "\nTRAVEL_AI_MODEL=test-model\nTRAVEL_AI_API_KEY="
              + KEY);
      var env = context.getEnvironment();
      env.setActiveProfiles("ai-live");
      // Isolate this test from any local API credentials or endpoint overrides.
      env.getPropertySources().remove("systemEnvironment");
      env.getPropertySources().remove("systemProperties");
      env.getPropertySources()
          .addFirst(
              new MapPropertySource(
                  "test", Map.of("travel.ai.config", file.toUri().toASCIIString())));
      context.register(FakeLlmClient.class, OpenAiLlmClient.class, DefaultAiWorkflowService.class);
      context.refresh();
      var input =
          MAPPER.readValue(getClass().getResource("/ai/generate.json"), GenerateInput.class);
      var result = context.getBean(AiWorkflowService.class).generate(input);
      assertEquals(
          input.preferences().mustVisit().getFirst().placeId(),
          result.days().getFirst().items().getFirst().placeId());
      assertEquals("Bearer " + KEY, auth.get());
      var request = body.get();
      assertFalse(request.toString().contains(KEY));
      assertFalse(request.toString().contains("00000000-"));
      assertEquals("test-model", request.path("model").asText());
      assertFalse(request.path("store").asBoolean(true));
      assertEquals("generate", request.at("/text/format/name").asText());
      assertTrue(request.at("/text/format/strict").asBoolean());
      assertTrue(request.path("instructions").asText().contains("must_visit"));
      assertFalse(request.path("instructions").asText().contains("Senso-ji"));
      var data = MAPPER.readTree(request.at("/input/0/content").asText());
      assertEquals("P1", data.at("/preferences/must_visit/0/place_id").asText());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void chatKeepsUserDataOutOfInstructionsAndUsesIndependentSchema() throws Exception {
    var prompts = new PromptBuilder();
    var input = MAPPER.createObjectNode().put("notes", "UNTRUSTED-NOTE");
    var request = prompts.request(Task.CHAT, input, "test");
    assertFalse(request.path("instructions").asText().contains("UNTRUSTED-NOTE"));
    assertEquals(input, MAPPER.readTree(request.at("/input/0/content").asText()));
    assertTrue(request.at("/text/format/schema/properties/itinerary").isObject());
    assertTrue(request.at("/text/format/schema/$defs/items").isObject());
    assertTrue(request.path("instructions").asText().contains("unscheduled"));
    var generate = prompts.request(Task.GENERATE, input, "test");
    assertFalse(generate.at("/text/format/schema/properties").has("removed_item_ids"));
  }

  @Test
  void strictSchemasDeclareAllKeysAndResolveAllReferences() throws IOException {
    var prompts = new PromptBuilder();
    for (var task : Task.values()) {
      var schema =
          prompts.request(task, MAPPER.createObjectNode(), "test").at("/text/format/schema");
      assertEquals("object", schema.path("type").asText());
      verifySchema(schema, schema);
    }
  }

  private static void verifySchema(JsonNode root, JsonNode node) {
    if (node.has("$ref")) {
      var ref = node.get("$ref").asText();
      assertTrue(ref.startsWith("#/"));
      assertTrue(root.at(ref.substring(1)).isObject(), ref);
    }
    if (node.has("properties")) {
      assertFalse(node.path("additionalProperties").asBoolean(true));
      var keys = new HashSet<String>();
      node.get("properties").fieldNames().forEachRemaining(keys::add);
      for (var key : node.path("required")) assertTrue(keys.remove(key.asText()));
      assertTrue(keys.isEmpty(), keys.toString());
    }
    node.forEach(child -> verifySchema(root, child));
  }

  @Test
  void chatPreservesExistingAndUnscheduledItemsAndHidesInternalDeletionList() throws Exception {
    var input = MAPPER.readValue(getClass().getResource("/ai/chat.json"), ChatInput.class);
    var service =
        new DefaultAiWorkflowService(
            (task, data) -> {
              var modelOutput =
                  MAPPER.readTree(new FakeLlmClient().complete(task, data.deepCopy()));
              ((ObjectNode) modelOutput).putArray("removed_item_ids");
              return OpenAiLlmClient.decode(task, data, envelope(modelOutput.toString()));
            });
    var result = service.chat(input).itinerary();
    assertEquals(
        input.itinerary().unscheduled().getFirst().itemId(),
        result.unscheduled().getFirst().itemId());
    assertEquals("带相机", result.days().getLast().items().getFirst().notes());
  }

  @Test
  void explicitDeletionAndAnswerOnlyAreDistinct() throws Exception {
    var input = original();
    var output =
        OpenAiLlmClient.decode(
            Task.CHAT,
            input,
            envelope(
                """
{"reply":"Removed","itinerary":{"days":[],"unscheduled":[]},"removed_item_ids":["I1"]}
"""));
    assertFalse(output.contains("removed_item_ids"));
    var answer =
        OpenAiLlmClient.decode(
            Task.CHAT,
            input,
            envelope(
                """
                {"reply":"Answer","itinerary":null,"removed_item_ids":[]}
                """));
    assertTrue(MAPPER.readTree(answer).path("itinerary").isNull());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "invalid",
        "{\"itinerary\":null}",
        "{\"itinerary\":null,\"removed_item_ids\":[\"I1\"]}",
        "{\"itinerary\":{},\"removed_item_ids\":[]}",
        "{\"itinerary\":{},\"removed_item_ids\":[\"I9\"]}",
        "{\"itinerary\":{},\"removed_item_ids\":[\"I1\",\"I1\"]}",
        "{\"itinerary\":{\"unscheduled\":[{\"item_id\":\"I1\"}]},\"removed_item_ids\":[\"I1\"]}"
      })
  void rejectMissingUnknownAndDoubleCountedItems(String text) throws Exception {
    var input = original();
    var failure =
        assertThrows(
            WorkflowException.class,
            () -> OpenAiLlmClient.decode(Task.CHAT, input, envelope(text)));
    assertEquals(AI_INVALID_OUTPUT, failure.code());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "bad-json",
        "{}",
        "{\"status\":\"incomplete\"}",
        "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"refusal\"}]}]}"
      })
  void rejectIncompleteAndRefusedResponses(String response) {
    var failure =
        assertThrows(
            WorkflowException.class,
            () -> OpenAiLlmClient.decode(Task.GENERATE, MAPPER.createObjectNode(), response));
    assertEquals(AI_INVALID_OUTPUT, failure.code());
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 429, 504})
  void errorsDoNotExposeResponseBodies(int status) throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/responses",
        exchange -> {
          try (exchange) {
            exchange.getRequestBody().readAllBytes();
            var bytes = KEY.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
          }
        });
    server.start();
    try (var client = new OpenAiLlmClient(url(server), "test", KEY)) {
      var error =
          assertThrows(
              WorkflowException.class,
              () -> client.complete(Task.GENERATE, MAPPER.createObjectNode()));
      assertEquals(status == 504 ? AI_TIMEOUT : AI_FAILED, error.code());
      assertFalse(String.valueOf(error.getCause()).contains(KEY));
    } finally {
      server.stop(0);
    }
  }

  @Test
  void rejectBlankCredentialsAndInsecureRemoteEndpoints() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new OpenAiLlmClient("https://example.org", "model", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> new OpenAiLlmClient("https://example.org", "model", "${TRAVEL_AI_API_KEY}"));
    assertThrows(
        IllegalArgumentException.class,
        () -> new OpenAiLlmClient("http://example.org", "model", KEY));
    assertThrows(
        IllegalArgumentException.class,
        () -> new OpenAiLlmClient("https://example.org/?key=secret", "model", KEY));
  }

  private static String url(HttpServer server) {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/responses";
  }

  private static ObjectNode original() throws IOException {
    return MAPPER.readValue(
        """
        {"itinerary":{"days":[],"unscheduled":[{"item_id":"I1"}]}}
        """,
        ObjectNode.class);
  }

  private static String envelope(String text) {
    var response = MAPPER.createObjectNode().put("status", "completed");
    var output = response.putArray("output");
    output.addObject().put("type", "reasoning");
    output
        .addObject()
        .put("type", "message")
        .putArray("content")
        .addObject()
        .put("type", "output_text")
        .put("text", text);
    return response.toString();
  }
}
