package com.travelplanner.trip.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class TripModels {
  private TripModels() {}

  public record TripList(List<Summary> trips, long total) {}

  public record Summary(
      UUID trip_id,
      String title,
      String city,
      @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate start_date,
      @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate end_date,
      @JsonFormat(shape = JsonFormat.Shape.STRING) Instant updated_at) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Trip(
      UUID trip_id,
      String title,
      String city,
      String timezone,
      String city_place_id,
      double city_lat,
      double city_lng,
      @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate start_date,
      @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate end_date,
      int traveler_count,
      CreateTripRequest.Budget budget,
      CreateTripRequest.Preferences preferences,
      int version,
      Generation generation,
      List<Day> days,
      List<Item> unscheduled) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Day(
      UUID day_id,
      int day_index,
      @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate date,
      String theme,
      Place hotel,
      String hotel_notes,
      List<Item> items) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Item(
      UUID item_id,
      String type,
      Place place,
      String title,
      String start_time,
      String end_time,
      Money est_cost,
      String transport_mode,
      String notes) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Place(
      UUID place_id,
      String google_place_id,
      String name,
      String category,
      String address,
      Double lat,
      Double lng,
      List<String> tags,
      boolean resolved) {}

  public record Money(BigDecimal amount, String currency) {}

  public record Patch(
      Integer version,
      String title,
      LocalDate start_date,
      LocalDate end_date,
      @JsonDeserialize(using = CreateTripRequest.TravelerCountDeserializer.class)
          Integer traveler_count,
      CreateTripRequest.Budget budget,
      CreateTripRequest.Preferences preferences) {}

  public record SaveRequest(
      @JsonDeserialize(using = CreateTripRequest.TravelerCountDeserializer.class) Integer version,
      List<DayInput> days,
      List<ItemInput> unscheduled) {
    public ItineraryInput itinerary() {
      return new ItineraryInput(days, unscheduled);
    }
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record DayInput(
      UUID day_id, List<ItemInput> items, String theme, UUID hotel_place_id, String hotel_notes) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ItemInput(
      UUID item_id,
      String type,
      UUID place_id,
      String title,
      String start_time,
      String end_time,
      Money est_cost,
      String transport_mode,
      String notes) {}

  public record ItineraryInput(List<DayInput> days, List<ItemInput> unscheduled) {}

  public record SaveResponse(
      UUID trip_id, int version, @JsonFormat(shape = JsonFormat.Shape.STRING) Instant saved_at) {}

  public record Itinerary(List<Day> days, List<Item> unscheduled) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Generation(UUID job_id, String status, String error_code) {}

  public record Accepted(UUID job_id, String status) {}

  public record Message(String role, String content) {}

  public record ChatRequest(List<Message> messages, ItineraryInput itinerary) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Job(
      UUID job_id, UUID trip_id, String type, String status, String error_code, JsonNode result) {}

  public record GenerateResult(int version, List<String> unresolved_places) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record ChatResult(String reply, Itinerary proposed_itinerary) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PlaceSearchResult(
      String source,
      String google_place_id,
      String name,
      String address,
      String city,
      Double lat,
      Double lng,
      List<String> types,
      String category) {
    public AddPlace register() {
      return new AddPlace(source, google_place_id, name, lat, lng, types, address, city);
    }
  }

  public record PlaceRegistration(Place place, boolean created) {}

  public record PlaceSearchResponse(List<PlaceSearchResult> places) {}

  public record AddPlace(
      String source,
      String google_place_id,
      String name,
      Double lat,
      Double lng,
      List<String> types,
      String address,
      String city) {}
}
