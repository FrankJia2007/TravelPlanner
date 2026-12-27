package com.travelplanner.ai;

import static com.travelplanner.ai.WorkflowException.Code.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.travelplanner.ai.Contracts.*;
import java.time.Duration;
import java.util.concurrent.*;
import org.springframework.stereotype.Service;

@Service
public class DefaultAiWorkflowService implements AiWorkflowService {
  private final ObjectMapper json = WorkflowJson.MAPPER;
  private final LlmClient client;
  private final Duration timeout;

  @org.springframework.beans.factory.annotation.Autowired
  public DefaultAiWorkflowService(LlmClient client) {
    this(client, Duration.ofSeconds(90));
  }

  DefaultAiWorkflowService(LlmClient client, Duration timeout) {
    this.client = client;
    this.timeout = timeout;
  }

  public GenerateOutput generate(GenerateInput input) {
    return run(LlmClient.Task.GENERATE, input, GenerateOutput.class, input.trip());
  }

  public ChatOutput chat(ChatInput input) {
    return run(LlmClient.Task.CHAT, input, ChatOutput.class, input.trip());
  }

  private <T> T run(LlmClient.Task task, Object input, Class<T> type, Trip trip) {
    FutureTask<T> work =
        new FutureTask<>(
            () -> {
              var ids = new IdMapper();
              ObjectNode request = json.valueToTree(input);
              ids.rewrite(request, false);
              String raw = client.complete(task, request);
              try {
                var tree = json.readTree(raw);
                if (task == LlmClient.Task.CHAT && !tree.has("itinerary")) {
                  throw new IllegalArgumentException(
                      "Chat must include itinerary or explicit null");
                }
                ids.rewrite(tree, true);
                T result = json.treeToValue(tree, type);
                OutputValidator.check(trip, input, result);
                return result;
              } catch (Exception invalid) {
                throw new WorkflowException(AI_INVALID_OUTPUT, invalid);
              }
            });
    Thread.startVirtualThread(work);
    try {
      return work.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      work.cancel(true);
      throw new WorkflowException(AI_TIMEOUT, e);
    } catch (InterruptedException e) {
      work.cancel(true);
      Thread.currentThread().interrupt();
      throw new WorkflowException(AI_FAILED, e);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof WorkflowException failure) throw failure;
      throw new WorkflowException(AI_FAILED, e.getCause());
    }
  }
}
