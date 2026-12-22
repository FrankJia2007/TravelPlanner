package com.travelplanner.ai;

import static com.travelplanner.ai.WorkflowJson.MAPPER;
import static org.junit.jupiter.api.Assertions.*;

import com.travelplanner.ai.Contracts.*;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** Manual, billable smoke test. Never discovered by the default JUnit suite. */
public final class PromptSmoke {
  public static void main(String[] args) throws IOException {
    if (args.length != 1
        || !List.of("--live", "--live-chat", "--live-generate").contains(args[0])) {
      throw new IllegalArgumentException(
          "Explicit --live, --live-chat or --live-generate required");
    }
    var generate =
        MAPPER.readValue(PromptSmoke.class.getResource("/ai/generate.json"), GenerateInput.class);
    var chat = MAPPER.readValue(PromptSmoke.class.getResource("/ai/chat.json"), ChatInput.class);
    // Check the test runtime and fixtures before making a billable request.
    assertNotNull(generate.trip());
    assertFalse(chat.messages().isEmpty());
    try (var context = new AnnotationConfigApplicationContext()) {
      var env = context.getEnvironment();
      env.setActiveProfiles("ai-live");
      // Use only the local config for this manual run, never unrelated environment credentials.
      env.getPropertySources().remove("systemEnvironment");
      env.getPropertySources().remove("systemProperties");
      context.register(OpenAiLlmClient.class, DefaultAiWorkflowService.class);
      context.refresh();
      var service = context.getBean(AiWorkflowService.class);
      boolean generated =
          args[0].equals("--live-chat")
              || run(
                  "generate",
                  () -> {
                    var result = service.generate(generate);
                    assertEquals(2, result.days().size());
                    System.out.println(
                        "Days: "
                            + result.days().size()
                            + ", items: "
                            + result.days().stream().mapToInt(day -> day.items().size()).sum());
                  });
      boolean edited =
          args[0].equals("--live-generate")
              || run(
                  "chat",
                  () -> {
                    var result = service.chat(chat);
                    assertNotNull(result.itinerary());
                    var days = result.itinerary().days();
                    var before = chat.itinerary().days().getFirst().items();
                    assertEquals(1, days.getFirst().items().size());
                    assertEquals(1, days.getLast().items().size());
                    var moved = days.getLast().items().getFirst();
                    assertEquals(before.getFirst().itemId(), moved.itemId());
                    assertEquals(before.getFirst().place().placeId(), moved.placeId());
                    assertEquals(before.getFirst().notes(), moved.notes());
                    assertNotNull(moved.estCost());
                    assertEquals(
                        0,
                        before.getFirst().estCost().amount().compareTo(moved.estCost().amount()));
                    assertEquals(
                        before.get(1).itemId(), days.getFirst().items().getFirst().itemId());
                    assertEquals(1, result.itinerary().unscheduled().size());
                    assertEquals(
                        chat.itinerary().unscheduled().getFirst().itemId(),
                        result.itinerary().unscheduled().getFirst().itemId());
                    assertTrue(
                        result
                            .reply()
                            .codePoints()
                            .anyMatch(
                                cp ->
                                    Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN));
                  });
      if (!generated || !edited) throw new AssertionError("Live smoke checks failed");
    }
  }

  private static boolean run(String task, Runnable check) {
    long start = System.nanoTime();
    try {
      check.run();
      System.out.println(task + " passed");
      return true;
    } catch (WorkflowException failure) {
      Throwable cause = failure.getCause();
      String detail = cause == null ? "" : cause.getClass().getSimpleName();
      if (cause instanceof IOException
          && String.valueOf(cause.getMessage()).matches("Model HTTP status [0-9]{3}")) {
        detail = cause.getMessage();
      }
      System.err.println(task + " failed " + failure.code() + " " + detail);
      return false;
    } catch (AssertionError failedCheck) {
      for (var frame : failedCheck.getStackTrace()) {
        if (frame.getClassName().equals(PromptSmoke.class.getName())) {
          System.err.println(task + " failed an assertion at " + frame);
          break;
        }
      }
      return false;
    } finally {
      System.out.println(
          task + " elapsed (ms): " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }
  }
}
