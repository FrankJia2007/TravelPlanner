package com.travelplanner.ai;

import static com.travelplanner.ai.WorkflowJson.MAPPER;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.travelplanner.ai.LlmClient.Task;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class PromptBuilder {
  private final String system = read("system.txt");
  private final String generate = read("generate.txt");
  private final String chat = read("chat.txt");
  private final ObjectNode schemas;

  PromptBuilder() throws IOException {
    schemas = MAPPER.readValue(read("schemas.json"), ObjectNode.class);
  }

  ObjectNode request(Task task, ObjectNode input, String model) {
    String name = task.name().toLowerCase(Locale.ROOT);
    var request = MAPPER.createObjectNode();
    request.put("model", model);
    request.put("store", false);
    request.put("instructions", system + "\n" + (task == Task.GENERATE ? generate : chat));
    // Keep all user-controlled text in the data message, never in system instructions.
    request.putArray("input").addObject().put("role", "user").put("content", input.toString());

    ObjectNode schema = (ObjectNode) schemas.required(name).deepCopy();
    schema.set("$defs", schemas.required("$defs").deepCopy());
    var format = request.putObject("text").putObject("format");
    format.put("type", "json_schema").put("name", name).put("strict", true);
    format.set("schema", schema);
    return request;
  }

  private static String read(String name) {
    try (var stream = PromptBuilder.class.getResourceAsStream("/ai/prompts/" + name)) {
      if (stream == null) throw new IllegalStateException("Missing prompt resource: " + name);
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("Cannot read prompt resource: " + name, e);
    }
  }
}
