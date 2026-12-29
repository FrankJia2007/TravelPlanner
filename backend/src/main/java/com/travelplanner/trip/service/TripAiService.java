package com.travelplanner.trip.service;

import com.travelplanner.ai.WorkflowException;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.repository.AiJobRepository;
import com.travelplanner.trip.repository.TripRepository;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class TripAiService {
  private static final Logger LOG = LoggerFactory.getLogger(TripAiService.class);
  private final TripRepository trips;
  private final TripManagementService management;
  private final AiJobRepository jobs;
  private final AiTripPlanningService planner;
  private final TransactionTemplate transaction;
  private final ExecutorService worker =
      new ThreadPoolExecutor(
          2,
          2,
          0,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(32),
          Thread.ofVirtual().name("trip-ai-", 0).factory());

  TripAiService(
      TripRepository trips,
      TripManagementService management,
      AiJobRepository jobs,
      AiTripPlanningService planner,
      PlatformTransactionManager manager) {
    this.trips = trips;
    this.management = management;
    this.jobs = jobs;
    this.planner = planner;
    this.transaction = new TransactionTemplate(manager);
  }

  public TripModels.Accepted start(UUID owner, UUID trip, TripModels.ChatRequest chat) {
    if (chat != null) validateMessages(chat.messages());
    AiJobRepository.Work task =
        transaction.execute(
            status -> {
              TripRepository.Row row = management.owned(owner, trip, true);
              jobs.requireIdle(trip);
              if (chat == null) {
                if (!trips.items(trip, row.budget().currency()).isEmpty()) {
                  throw TripProblem.conflict(
                      "TRIP_NOT_EMPTY", "First generation needs an empty trip.");
                }
              } else {
                management.validate(row, chat.itinerary(), "itinerary.");
              }
              return jobs.create(trip, owner, chat == null ? "generate" : "chat");
            });
    // Submit after commit so the worker can always see the pending job.
    try {
      worker.execute(() -> run(task, chat));
    } catch (RejectedExecutionException full) {
      jobs.fail(task.id(), "AI_FAILED");
    }
    return new TripModels.Accepted(task.id(), "pending");
  }

  public TripModels.Job get(UUID owner, UUID job) {
    var previous = jobs.find(owner, job).orElseThrow(TripProblem::jobNotFound);
    if (!"pending".equals(previous.status()) && !"running".equals(previous.status()))
      return previous;
    jobs.expire(previous.trip_id());
    return jobs.find(owner, job).orElseThrow(TripProblem::jobNotFound);
  }

  private void run(AiJobRepository.Work job, TripModels.ChatRequest chat) {
    Instant deadline = job.created().plusSeconds(AiJobRepository.JOB_LIMIT_SECONDS);
    try {
      AiTripPlanningService.Context context =
          transaction.execute(
              status -> {
                var row = management.owned(job.owner(), job.trip(), true);
                jobs.expire(job.trip());
                if (!jobs.claim(job)) return null;
                return planner.context(
                    row,
                    trips.days(row.id()),
                    chat == null ? management.storedItinerary(row) : chat.itinerary());
              });
      if (context == null) return;
      var draft = planner.draft(context, chat, deadline);
      transaction.executeWithoutResult(status -> finish(job, context, draft));
    } catch (RuntimeException error) {
      String code = failureCode(error, deadline);
      try {
        jobs.fail(job.id(), code);
      } catch (RuntimeException storageFailure) {
        LOG.warn("Unable to record failure for AI job {}", job.id());
      }
    }
  }

  private void finish(
      AiJobRepository.Work job,
      AiTripPlanningService.Context context,
      AiTripPlanningService.Draft draft) {
    var row = management.owned(job.owner(), job.trip(), true);
    Object result;
    if (draft.days() == null) {
      result = new TripModels.ChatResult(draft.reply(), null);
    } else {
      var plan = planner.resolve(context, draft);
      if ("generate".equals(job.type())) {
        var saved = management.persist(row, plan.itinerary(), "ai_generate");
        result = new TripModels.GenerateResult(saved.version(), plan.unresolved());
      } else {
        management.validate(row, plan.itinerary(), "itinerary.");
        result = new TripModels.ChatResult(draft.reply(), management.render(row, plan.itinerary()));
      }
    }
    if (!jobs.succeed(job, result)) {
      // Roll back the itinerary and newly registered places when the job has expired.
      throw new WorkflowException(WorkflowException.Code.AI_TIMEOUT, null);
    }
  }

  private static String failureCode(RuntimeException error, Instant deadline) {
    if (error instanceof WorkflowException workflow) return workflow.code().name();
    if (!Instant.now().isBefore(deadline)) return "AI_TIMEOUT";
    if (error instanceof TripProblem problem && "VALIDATION_ERROR".equals(problem.code())) {
      return "AI_INVALID_OUTPUT";
    }
    return "AI_FAILED";
  }

  private static void validateMessages(List<TripModels.Message> messages) {
    if (messages == null || messages.isEmpty() || messages.size() > 10) {
      throw TripProblem.invalid("messages", "Include 1 to 10 recent messages.");
    }
    for (int index = 0; index < messages.size(); index++) {
      var message = messages.get(index);
      String path = "messages[" + index + "]";
      if (message == null
          || !("user".equals(message.role()) || "assistant".equals(message.role()))) {
        throw TripProblem.invalid(path + ".role", "Use user or assistant.");
      }
      if (PlaceService.blank(message.content()) || PlaceService.length(message.content()) > 2000) {
        throw TripProblem.invalid(path + ".content", "Enter a message of at most 2000 characters.");
      }
    }
    if (!"user".equals(messages.getLast().role())) {
      throw TripProblem.invalid("messages", "The last message must come from the user.");
    }
  }

  @PreDestroy
  void shutdown() {
    worker.shutdownNow();
  }
}
