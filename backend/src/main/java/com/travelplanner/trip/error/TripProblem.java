package com.travelplanner.trip.error;

import java.util.Map;
import org.springframework.http.HttpStatus;

public final class TripProblem extends RuntimeException {
  private final HttpStatus status;
  private final String code;
  private final Map<String, ?> details;

  private TripProblem(HttpStatus status, String code, String message, Map<String, ?> details) {
    super(message);
    this.status = status;
    this.code = code;
    this.details = details;
  }

  public static TripProblem invalid(String field, String message) {
    return invalid(Map.of(field, message));
  }

  public static TripProblem invalid(Map<String, String> details) {
    return new TripProblem(
        HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Check the request.", Map.copyOf(details));
  }

  public static TripProblem notFound() {
    return new TripProblem(HttpStatus.NOT_FOUND, "TRIP_NOT_FOUND", "Trip not found.", null);
  }

  public static TripProblem jobNotFound() {
    return new TripProblem(HttpStatus.NOT_FOUND, "JOB_NOT_FOUND", "Job not found.", null);
  }

  public static TripProblem versionConflict(int current) {
    return new TripProblem(
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "Trip was changed elsewhere.",
        Map.of("current_version", current));
  }

  public static TripProblem conflict(String code, String message) {
    return new TripProblem(HttpStatus.CONFLICT, code, message, null);
  }

  public static TripProblem upstream() {
    return new TripProblem(
        HttpStatus.BAD_GATEWAY, "UPSTREAM_ERROR", "Google Places is unavailable. Try again.", null);
  }

  public HttpStatus status() {
    return status;
  }

  public String code() {
    return code;
  }

  public Map<String, ?> details() {
    return details;
  }
}
