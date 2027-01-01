package com.travelplanner.trip.controller;

import com.travelplanner.trip.model.CreateTripRequest;
import com.travelplanner.trip.model.CreateTripResponse;
import com.travelplanner.trip.service.CreateTripService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips")
public class TripCreationController {
  private final CreateTripService createTripService;

  public TripCreationController(CreateTripService createTripService) {
    this.createTripService = createTripService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public CreateTripResponse create(
      @AuthenticationPrincipal UUID userId, @RequestBody CreateTripRequest request) {
    // TODO(auth): Confirm that Group 1 exposes the users.id UUID as the session principal.
    return CreateTripResponse.from(
        createTripService.create(TripRequestUser.requireUser(userId), request));
  }
}
