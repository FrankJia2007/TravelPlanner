package com.travelplanner.trip.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplanner.trip.model.TripCity;
import com.travelplanner.trip.service.CreateTripService;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DateTimeException;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class GooglePlacesCityClient implements CreateTripService.CityLookup {
  private static final String FIELD_MASK = "displayName,location,timeZone,types";
  private static final Set<String> CITY_TYPES = Set.of("locality", "administrative_area_level_3");
  private static final Duration TIMEOUT = Duration.ofSeconds(8);

  private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
  private final ObjectMapper mapper;
  private final String apiKey;

  public GooglePlacesCityClient(
      ObjectMapper mapper, @Value("${GOOGLE_PLACES_API_KEY:}") String apiKey) {
    this.mapper = mapper;
    this.apiKey = apiKey;
  }

  @Override
  public Optional<TripCity> findCity(String cityPlaceId) {
    if (apiKey.isBlank()) {
      throw new LookupFailed("GOOGLE_PLACES_API_KEY is not configured.");
    }
    URI uri =
        UriComponentsBuilder.fromUriString("https://places.googleapis.com")
            .pathSegment("v1", "places", "{placeId}")
            .encode()
            .buildAndExpand(cityPlaceId)
            .toUri();
    HttpRequest request =
        HttpRequest.newBuilder(uri)
            .timeout(TIMEOUT)
            .header("X-Goog-Api-Key", apiKey)
            .header("X-Goog-FieldMask", FIELD_MASK)
            .GET()
            .build();
    try {
      HttpResponse<String> result = client.send(request, HttpResponse.BodyHandlers.ofString());
      if (result.statusCode() == HttpStatus.NOT_FOUND.value()) {
        return Optional.empty();
      }
      if (result.statusCode() != HttpStatus.OK.value()) {
        throw new LookupFailed("Place Details request failed with status " + result.statusCode());
      }
      return parseCity(mapper.readTree(result.body()));
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new LookupFailed("Place Details request was interrupted.", interrupted);
    } catch (IOException error) {
      throw new LookupFailed("Place Details request or JSON parsing failed.", error);
    }
  }

  public static Optional<TripCity> parseCity(JsonNode place) {
    if (place == null || !place.path("types").isArray()) {
      throw new LookupFailed("Place Details did not include place types.");
    }
    boolean city = false;
    for (JsonNode type : place.path("types")) {
      if (CITY_TYPES.contains(type.asText())) {
        city = true;
        break;
      }
    }
    if (!city) {
      return Optional.empty();
    }
    JsonNode name = place.path("displayName").path("text");
    JsonNode location = place.path("location");
    JsonNode latitude = location.path("latitude");
    JsonNode longitude = location.path("longitude");
    JsonNode timezone = place.path("timeZone").path("id");
    if (!name.isTextual()
        || !latitude.isNumber()
        || !longitude.isNumber()
        || !timezone.isTextual()) {
      throw new LookupFailed("Place Details did not include all required city fields.");
    }
    try {
      return Optional.of(
          new TripCity(
              name.textValue(),
              timezone.textValue(),
              latitude.doubleValue(),
              longitude.doubleValue()));
    } catch (IllegalArgumentException | DateTimeException error) {
      throw new LookupFailed("Place Details returned invalid city fields.", error);
    }
  }

  public static final class LookupFailed extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public LookupFailed(String message) {
      super(message);
    }

    LookupFailed(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
