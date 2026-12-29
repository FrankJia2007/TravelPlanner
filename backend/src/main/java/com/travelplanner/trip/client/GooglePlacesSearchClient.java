package com.travelplanner.trip.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.PlaceCategory;
import com.travelplanner.trip.model.TripModels;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GooglePlacesSearchClient {
  private static final URI ENDPOINT =
      URI.create("https://places.googleapis.com/v1/places:searchText");
  private static final String FIELDS =
      "places.id,places.displayName,places.formattedAddress,places.addressComponents,places.location,places.types";
  private static final Duration TIMEOUT = Duration.ofSeconds(8);
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
  private final ObjectMapper json;
  private final String apiKey;

  GooglePlacesSearchClient(ObjectMapper json, @Value("${GOOGLE_PLACES_API_KEY:}") String apiKey) {
    this.json = json;
    this.apiKey = apiKey;
  }

  public List<TripModels.PlaceSearchResult> search(
      String query, String city, int limit, Duration timeout) {
    if (apiKey.isBlank()) {
      throw TripProblem.upstream();
    }
    if (timeout.isNegative() || timeout.isZero()) {
      throw new IllegalArgumentException("Search timeout must be positive.");
    }
    String term = city == null || city.isBlank() ? query : query + " in " + city;
    try {
      HttpRequest request =
          HttpRequest.newBuilder(ENDPOINT)
              .timeout(timeout.compareTo(TIMEOUT) > 0 ? TIMEOUT : timeout)
              .header("Content-Type", "application/json")
              .header("X-Goog-Api-Key", apiKey)
              .header("X-Goog-FieldMask", FIELDS)
              .POST(
                  HttpRequest.BodyPublishers.ofString(
                      json.writeValueAsString(Map.of("textQuery", term, "pageSize", limit))))
              .build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        throw TripProblem.upstream();
      }
      return parse(json.readTree(response.body()), limit);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw TripProblem.upstream();
    } catch (IOException error) {
      throw TripProblem.upstream();
    }
  }

  static List<TripModels.PlaceSearchResult> parse(JsonNode response, int limit) {
    if (response == null
        || !response.isObject()
        || (response.has("places") && !response.path("places").isArray())) {
      throw TripProblem.upstream();
    }
    List<TripModels.PlaceSearchResult> places = new ArrayList<>();
    for (JsonNode place : response.path("places")) {
      String id = text(place.path("id"));
      String name = text(place.path("displayName").path("text"));
      if (id == null || name == null) {
        continue;
      }
      List<String> types = new ArrayList<>();
      place
          .path("types")
          .forEach(
              type -> {
                if (type.isTextual()) types.add(type.textValue());
              });
      places.add(
          new TripModels.PlaceSearchResult(
              "google",
              id,
              name,
              text(place.path("formattedAddress")),
              city(place),
              number(place.path("location").path("latitude")),
              number(place.path("location").path("longitude")),
              List.copyOf(types),
              PlaceCategory.fromGoogleTypes(types)));
      if (places.size() == limit) {
        break;
      }
    }
    return List.copyOf(places);
  }

  private static String city(JsonNode place) {
    for (JsonNode component : place.path("addressComponents")) {
      for (JsonNode type : component.path("types")) {
        if ("locality".equals(type.asText()) || "postal_town".equals(type.asText())) {
          return text(component.path("longText"));
        }
      }
    }
    return null;
  }

  private static String text(JsonNode node) {
    return node.isTextual() && !node.textValue().isBlank() ? node.textValue() : null;
  }

  private static Double number(JsonNode node) {
    return node.isNumber() ? node.doubleValue() : null;
  }
}
