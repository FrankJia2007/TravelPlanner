package com.travelplanner.trip.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.service.TripManagementService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips")
public class TripManagementController {
  private final TripManagementService service;
  private final ObjectMapper json;

  TripManagementController(TripManagementService service, ObjectMapper json) {
    this.service = service;
    this.json = json;
  }

  @GetMapping
  public TripModels.TripList list(
      @AuthenticationPrincipal UUID user,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.list(TripRequestUser.requireUser(user), page, size);
  }

  @GetMapping("/{tripId}")
  public TripModels.Trip get(@AuthenticationPrincipal UUID user, @PathVariable UUID tripId) {
    return service.get(TripRequestUser.requireUser(user), tripId);
  }

  @PatchMapping("/{tripId}")
  public TripModels.Trip patch(
      @AuthenticationPrincipal UUID user, @PathVariable UUID tripId, @RequestBody JsonNode body) {
    UUID owner = TripRequestUser.requireUser(user);
    if (!body.isObject()) throw TripProblem.invalid("body", "A JSON object is required.");
    for (String field :
        List.of("title", "start_date", "end_date", "traveler_count", "budget", "preferences")) {
      if (body.has(field) && body.path(field).isNull()) {
        throw TripProblem.invalid(field, "Omit this field to keep its current value.");
      }
    }
    if (!body.path("version").isIntegralNumber() || !body.path("version").canConvertToInt()) {
      throw TripProblem.invalid("version", "The current version is required.");
    }
    try {
      return service.patch(owner, tripId, json.treeToValue(body, TripModels.Patch.class));
    } catch (JsonProcessingException error) {
      throw TripProblem.invalid(
          TripExceptionHandler.fieldPath(error), "The value has the wrong format.");
    }
  }

  @DeleteMapping("/{tripId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal UUID user, @PathVariable UUID tripId) {
    service.delete(TripRequestUser.requireUser(user), tripId);
  }

  @PutMapping("/{tripId}/itinerary")
  public TripModels.SaveResponse save(
      @AuthenticationPrincipal UUID user,
      @PathVariable UUID tripId,
      @RequestBody TripModels.SaveRequest body) {
    return service.save(TripRequestUser.requireUser(user), tripId, body);
  }
}
