package com.travelplanner.ai;

import static com.travelplanner.ai.WorkflowException.Code.*;
import static org.junit.jupiter.api.Assertions.*;

import com.travelplanner.ai.Contracts.*;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkflowTest {
  private final AiWorkflowService service = new DefaultAiWorkflowService(new FakeLlmClient());
  private GenerateInput generate;
  private ChatInput chat;

  @BeforeEach
  void load() throws IOException {
    generate =
        WorkflowJson.MAPPER.readValue(
            getClass().getResource("/ai/generate.json"), GenerateInput.class);
    chat = WorkflowJson.MAPPER.readValue(getClass().getResource("/ai/chat.json"), ChatInput.class);
  }

  @Test
  void modelSeesAliasesAndCallerGetsOriginalIds() {
    var workflow =
        new DefaultAiWorkflowService(
            (task, input) -> {
              assertEquals("P1", input.at("/preferences/must_visit/0/place_id").asText());
              assertFalse(input.toString().contains("00000000-"));
              return new FakeLlmClient().complete(task, input);
            });
    var days = workflow.generate(generate).days();
    assertEquals(2, days.size());
    assertEquals(
        generate.preferences().mustVisit().getFirst().placeId(),
        days.getFirst().items().getFirst().placeId());
  }

  @Test
  void moveRetainsOtherItemsNotesAndIds() throws Exception {
    var result = service.chat(chat);
    var days = result.itinerary().days();
    var moved = days.get(1).items().getFirst();
    var original = chat.itinerary().days().getFirst().items();
    assertEquals(2, original.size());
    assertEquals(original.get(0).itemId(), moved.itemId());
    assertEquals(original.get(0).place().placeId(), moved.placeId());
    assertEquals("带相机", moved.notes());
    assertEquals(new Money(java.math.BigDecimal.valueOf(1200), "JPY"), moved.estCost());
    assertEquals(original.get(1).itemId(), days.getFirst().items().getFirst().itemId());
    assertEquals(
        chat.itinerary().unscheduled().getFirst().itemId(),
        result.itinerary().unscheduled().getFirst().itemId());
    assertFalse(WorkflowJson.MAPPER.writeValueAsString(result).contains("hotel"));
  }

  @Test
  void missingItineraryIsDifferentFromExplicitNull() {
    var workflow = new DefaultAiWorkflowService((task, input) -> "{\"reply\":\"OK\"}");
    assertEquals(
        AI_INVALID_OUTPUT, assertThrows(WorkflowException.class, () -> workflow.chat(chat)).code());
  }

  @Test
  void questionLeavesItineraryAlone() {
    var request =
        new ChatInput(
            chat.trip(),
            chat.preferences(),
            List.of(new Message("user", "今天去哪？")),
            chat.itinerary());
    assertNull(service.chat(request).itinerary());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "bad json",
        "{}",
        "{\"days\":[]}",
        """
            {"days":[{"day_index":1,"theme":"A","items":[]},{"day_index":2,"theme":"B","items":[]}]}
            """
      })
  void rejectMalformedOrIncompleteResults(String response) {
    expectInvalid((task, input) -> response);
  }

  @ParameterizedTest
  @ValueSource(strings = {"P999", "I1", "hotel"})
  void rejectInventedIdsAndHotels(String bad) {
    expectInvalid(
        (task, input) ->
            new FakeLlmClient()
                .complete(task, input)
                .replace(bad.equals("hotel") ? "attraction" : "P1", bad));
  }

  @ParameterizedTest
  @ValueSource(strings = {"USD", "negative", "equal"})
  void rejectInvalidCostsAndTimes(String scenario) {
    expectInvalid(
        (task, input) -> {
          var result = WorkflowJson.MAPPER.readTree(new FakeLlmClient().complete(task, input));
          var item = (com.fasterxml.jackson.databind.node.ObjectNode) result.at("/days/0/items/0");
          item.putObject("est_cost")
              .put("amount", scenario.equals("negative") ? -1 : 100)
              .put("currency", scenario.equals("USD") ? "USD" : "JPY");
          if (scenario.equals("equal")) item.put("start_time", "12:00").put("end_time", "12:00");
          return result.toString();
        });
  }

  @Test
  void allowOvernightActivity() {
    var workflow =
        new DefaultAiWorkflowService(
            (task, input) -> {
              var result = WorkflowJson.MAPPER.readTree(new FakeLlmClient().complete(task, input));
              var item =
                  (com.fasterxml.jackson.databind.node.ObjectNode) result.at("/days/0/items/0");
              item.put("start_time", "23:00").put("end_time", "01:00");
              return result.toString();
            });
    assertEquals(
        "01:00", workflow.generate(generate).days().getFirst().items().getFirst().endTime());
  }

  private void expectInvalid(LlmClient client) {
    var workflow = new DefaultAiWorkflowService(client);
    assertEquals(
        AI_INVALID_OUTPUT,
        assertThrows(WorkflowException.class, () -> workflow.generate(generate)).code());
  }

  @Test
  void distinguishProviderFailure() {
    var workflow =
        new DefaultAiWorkflowService(
            (task, input) -> {
              throw new IOException();
            });
    assertEquals(
        AI_FAILED, assertThrows(WorkflowException.class, () -> workflow.generate(generate)).code());
  }

  @Test
  @Timeout(3)
  void enforceDeadline() {
    var workflow =
        new DefaultAiWorkflowService(
            (task, input) -> {
              Thread.sleep(5000);
              return "{}";
            },
            Duration.ofMillis(50));
    assertEquals(
        AI_TIMEOUT, assertThrows(WorkflowException.class, () -> workflow.chat(chat)).code());
  }
}
