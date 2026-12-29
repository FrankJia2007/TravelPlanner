package com.travelplanner.trip.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.TripModels;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AiJobRepository {
  public static final int JOB_LIMIT_SECONDS = 120;
  private final JdbcClient jdbc;
  private final TripRepository json;

  AiJobRepository(JdbcClient jdbc, TripRepository json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  public record Work(UUID id, UUID trip, UUID owner, String type, Instant created) {}

  public Work create(UUID trip, UUID owner, String type) {
    UUID id = UUID.randomUUID();
    Instant created =
        jdbc.sql(
                """
        INSERT INTO ai_jobs (id,trip_id,type,status) VALUES (:id,:trip,:type,'pending')
        RETURNING created_at
        """)
            .param("id", id)
            .param("trip", trip)
            .param("type", type)
            .query((rs, n) -> TripRepository.instant(rs, "created_at"))
            .single();
    return new Work(id, trip, owner, type, created);
  }

  public Optional<TripModels.Job> find(UUID owner, UUID id) {
    return jdbc.sql(
            """
        SELECT j.* FROM ai_jobs j JOIN trips t ON t.id = j.trip_id
        WHERE j.id = :id AND t.owner_id = :owner AND t.deleted_at IS NULL
        """)
        .param("id", id)
        .param("owner", owner)
        .query(
            (rs, n) -> {
              String result = rs.getString("result");
              return new TripModels.Job(
                  TripRepository.uuid(rs, "id"),
                  TripRepository.uuid(rs, "trip_id"),
                  rs.getString("type"),
                  rs.getString("status"),
                  rs.getString("error_code"),
                  result == null ? null : json.fromJson(result, JsonNode.class));
            })
        .optional();
  }

  public TripModels.Generation latestGeneration(UUID trip) {
    return jdbc.sql(
            """
        SELECT id, status, error_code FROM ai_jobs WHERE trip_id = :trip AND type = 'generate'
        ORDER BY created_at DESC, id DESC LIMIT 1
        """)
        .param("trip", trip)
        .query(
            (rs, n) ->
                new TripModels.Generation(
                    TripRepository.uuid(rs, "id"),
                    rs.getString("status"),
                    rs.getString("error_code")))
        .optional()
        .orElse(null);
  }

  public void requireIdle(UUID trip) {
    expire(trip);
    boolean active =
        jdbc.sql(
                """
        SELECT EXISTS (SELECT 1 FROM ai_jobs WHERE trip_id = :trip AND status IN ('pending','running'))
        """)
            .param("trip", trip)
            .query(Boolean.class)
            .single();
    if (active) {
      throw TripProblem.conflict("JOB_IN_PROGRESS", "An AI job is already running.");
    }
  }

  public void expire(UUID trip) {
    jdbc.sql(
            """
        UPDATE ai_jobs SET status = 'failed', error_code = 'AI_TIMEOUT', finished_at = clock_timestamp()
        WHERE trip_id = :trip AND status IN ('pending','running')
          AND created_at <= clock_timestamp() - make_interval(secs => :limit)
        """)
        .param("trip", trip)
        .param("limit", JOB_LIMIT_SECONDS)
        .update();
  }

  public boolean claim(Work job) {
    return jdbc.sql(
                """
        UPDATE ai_jobs SET status = 'running', started_at = clock_timestamp()
        WHERE id = :id AND status = 'pending'
          AND created_at > clock_timestamp() - make_interval(secs => :limit)
        """)
            .param("id", job.id())
            .param("limit", JOB_LIMIT_SECONDS)
            .update()
        == 1;
  }

  public boolean succeed(Work job, Object result) {
    return jdbc.sql(
                """
        UPDATE ai_jobs SET status = 'succeeded', result = CAST(:result AS jsonb),
          finished_at = clock_timestamp()
        WHERE id = :id AND status = 'running'
          AND created_at > clock_timestamp() - make_interval(secs => :limit)
        """)
            .param("id", job.id())
            .param("result", json.json(result))
            .param("limit", JOB_LIMIT_SECONDS)
            .update()
        == 1;
  }

  public void fail(UUID job, String error) {
    jdbc.sql(
            """
        UPDATE ai_jobs SET status = 'failed', error_code = :error, finished_at = clock_timestamp()
        WHERE id = :id AND status IN ('pending','running')
        """)
        .param("id", job)
        .param("error", error)
        .update();
  }

  public void cancel(UUID trip) {
    jdbc.sql(
            """
        UPDATE ai_jobs SET status = 'failed', error_code = 'AI_FAILED', finished_at = clock_timestamp()
        WHERE trip_id = :trip AND status IN ('pending','running')
        """)
        .param("trip", trip)
        .update();
  }
}
