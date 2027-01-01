package com.travelplanner.trip.controller;

import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.service.PlaceService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/places")
public class PlaceController {
  private final PlaceService service;

  PlaceController(PlaceService service) {
    this.service = service;
  }

  @GetMapping("/search")
  public TripModels.PlaceSearchResponse search(
      @AuthenticationPrincipal UUID user,
      @RequestParam String query,
      @RequestParam(required = false) String city,
      @RequestParam(defaultValue = "10") int limit) {
    TripRequestUser.requireUser(user);
    return service.search(query, city, limit);
  }

  @PostMapping
  public ResponseEntity<TripModels.Place> add(
      @AuthenticationPrincipal UUID user, @RequestBody TripModels.AddPlace input) {
    var result = service.add(TripRequestUser.requireUser(user), input);
    return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(result.place());
  }
}
