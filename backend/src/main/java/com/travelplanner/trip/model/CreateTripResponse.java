package com.travelplanner.trip.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The Trip response for a newly created itinerary, which has no activities yet. */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record CreateTripResponse(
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
    JsonNode generation,
    List<Day> days,
    List<JsonNode> unscheduled) {

  public static CreateTripResponse from(NewTrip trip) {
    return new CreateTripResponse(
        trip.id(),
        trip.title(),
        trip.city().name(),
        trip.city().timezone(),
        trip.cityPlaceId(),
        trip.city().latitude(),
        trip.city().longitude(),
        trip.startDate(),
        trip.endDate(),
        trip.travelerCount(),
        trip.budget(),
        trip.preferences(),
        trip.version(),
        null,
        trip.days().stream().map(Day::from).toList(),
        List.of());
  }

  @JsonInclude(JsonInclude.Include.ALWAYS)
  public record Day(
      UUID day_id,
      int day_index,
      @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate date,
      String theme,
      JsonNode hotel,
      String hotel_notes,
      List<JsonNode> items) {

    static Day from(NewTrip.Day day) {
      return new Day(day.id(), day.index(), day.date(), null, null, null, List.of());
    }
  }
}
