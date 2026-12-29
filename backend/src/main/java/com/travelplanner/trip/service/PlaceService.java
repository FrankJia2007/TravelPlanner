package com.travelplanner.trip.service;

import com.travelplanner.trip.client.GooglePlacesSearchClient;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.PlaceCategory;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.repository.PlaceRepository;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceService {
  private final GooglePlacesSearchClient google;
  private final PlaceRepository places;

  PlaceService(GooglePlacesSearchClient google, PlaceRepository places) {
    this.google = google;
    this.places = places;
  }

  public TripModels.PlaceSearchResponse search(String query, String city, int limit) {
    Map<String, String> errors = new LinkedHashMap<>();
    if (blank(query) || length(query) > 200) {
      errors.put("query", "Enter a search term of at most 200 characters.");
    }
    if (city != null && length(city) > 100) {
      errors.put("city", "Use at most 100 characters.");
    }
    if (limit < 1 || limit > 20) {
      errors.put("limit", "Choose between 1 and 20 results.");
    }
    if (!errors.isEmpty()) {
      throw TripProblem.invalid(errors);
    }
    return new TripModels.PlaceSearchResponse(
        google.search(query, city, limit, Duration.ofSeconds(8)));
  }

  @Transactional
  public TripModels.PlaceRegistration add(UUID owner, TripModels.AddPlace input) {
    boolean isGoogle = "google".equals(input.source());
    boolean isCustom = "custom".equals(input.source());
    Map<String, String> errors = new LinkedHashMap<>();
    if (!isGoogle && !isCustom) errors.put("source", "Choose google or custom.");
    int maxName = isCustom ? 100 : 200;
    if (blank(input.name()) || length(input.name()) > maxName) {
      errors.put("name", "Enter a name of at most " + maxName + " characters.");
    }
    if (input.lat() == null || !Double.isFinite(input.lat()) || Math.abs(input.lat()) > 90) {
      errors.put("lat", "Enter a latitude from -90 to 90.");
    }
    if (input.lng() == null || !Double.isFinite(input.lng()) || Math.abs(input.lng()) > 180) {
      errors.put("lng", "Enter a longitude from -180 to 180.");
    }
    if ((isCustom && blank(input.city())) || (input.city() != null && length(input.city()) > 100)) {
      errors.put("city", "Enter a city of at most 100 characters for a custom place.");
    }
    if (isGoogle && blank(input.google_place_id())) {
      errors.put("google_place_id", "A Google place ID is required.");
    } else if (isCustom && input.google_place_id() != null) {
      errors.put("google_place_id", "A custom place does not have a Google place ID.");
    }
    if (isCustom && input.types() != null) {
      errors.put("types", "Only Google places accept Google types.");
    }
    if (!errors.isEmpty()) {
      throw TripProblem.invalid(errors);
    }
    return places.register(owner, input, PlaceCategory.fromGoogleTypes(input.types()), true);
  }

  static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  static int length(String value) {
    return value.codePointCount(0, value.length());
  }
}
