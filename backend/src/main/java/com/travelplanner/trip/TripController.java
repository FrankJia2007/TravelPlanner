package com.travelplanner.trip;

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
public class TripController {
  private final CreateTripService createTripService;

  public TripController(CreateTripService createTripService) {
    this.createTripService = createTripService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public CreateTripResponse create(
      @AuthenticationPrincipal UUID userId, @RequestBody CreateTripRequest request) {
    // TODO(auth): Confirm that Group 1 exposes the users.id UUID as the session principal.
    if (userId == null) {
      throw new SignInRequired();
    }
    return CreateTripResponse.from(createTripService.create(userId, request));
  }

  static final class SignInRequired extends RuntimeException {
    private static final long serialVersionUID = 1L;
  }
}
