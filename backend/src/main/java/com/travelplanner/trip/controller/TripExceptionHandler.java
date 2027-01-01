package com.travelplanner.trip.controller;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.travelplanner.trip.client.GooglePlacesCityClient;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.service.CreateTripService;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(
    assignableTypes = {
      TripCreationController.class,
      TripManagementController.class,
      PlaceController.class,
      TripAiController.class
    })
public class TripExceptionHandler {
  @ExceptionHandler(TripProblem.class)
  public ResponseEntity<ErrorResponse> problem(TripProblem error) {
    return ResponseEntity.status(error.status())
        .body(response(error.code(), error.getMessage(), error.details()));
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ErrorResponse missingParameter(MissingServletRequestParameterException error) {
    return response(
        "VALIDATION_ERROR",
        "Check the request.",
        Map.of(error.getParameterName(), "This field is required."));
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ErrorResponse badParameter(MethodArgumentTypeMismatchException error) {
    return response(
        "VALIDATION_ERROR",
        "Check the request.",
        Map.of(error.getName(), "The value has the wrong format."));
  }

  @ExceptionHandler(CreateTripService.ValidationException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ErrorResponse invalidTrip(CreateTripService.ValidationException error) {
    return response("VALIDATION_ERROR", error.getMessage(), error.details());
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public ErrorResponse unreadableBody(HttpMessageNotReadableException error) {
    return response(
        "VALIDATION_ERROR",
        "Check the request JSON.",
        Map.of(fieldPath(error.getCause()), "The value is missing or has the wrong format."));
  }

  @ExceptionHandler(TripRequestUser.SignInRequired.class)
  @ResponseStatus(HttpStatus.UNAUTHORIZED)
  public ErrorResponse signInRequired() {
    return response("UNAUTHORIZED", "Sign in to continue.", null);
  }

  @ExceptionHandler(GooglePlacesCityClient.LookupFailed.class)
  @ResponseStatus(HttpStatus.BAD_GATEWAY)
  public ErrorResponse cityLookupFailed() {
    return response("UPSTREAM_ERROR", "Unable to look up the city. Try again.", null);
  }

  @ExceptionHandler({DataAccessException.class, TransactionException.class})
  @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
  public ErrorResponse databaseFailed() {
    return response("INTERNAL_ERROR", "Unable to save the trip.", null);
  }

  static String fieldPath(Throwable error) {
    if (!(error instanceof JsonMappingException mapping)) {
      return "body";
    }
    StringBuilder path = new StringBuilder();
    for (JsonMappingException.Reference reference : mapping.getPath()) {
      if (reference.getFieldName() != null) {
        if (!path.isEmpty()) {
          path.append('.');
        }
        path.append(reference.getFieldName());
      } else if (reference.getIndex() >= 0) {
        path.append('[').append(reference.getIndex()).append(']');
      }
    }
    return path.isEmpty() ? "body" : path.toString();
  }

  private static ErrorResponse response(String code, String message, Map<String, ?> details) {
    return new ErrorResponse(new ErrorBody(code, message, details));
  }

  public record ErrorResponse(ErrorBody error) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record ErrorBody(String code, String message, Map<String, ?> details) {}
}
