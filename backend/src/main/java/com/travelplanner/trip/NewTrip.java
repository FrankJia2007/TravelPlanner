package com.travelplanner.trip;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The data the creation service hands to the database, before any AI generation. */
public record NewTrip(
    UUID id,
    UUID ownerId,
    String title,
    String cityPlaceId,
    CreateTripService.City city,
    LocalDate startDate,
    LocalDate endDate,
    int travelerCount,
    CreateTripRequest.Budget budget,
    CreateTripRequest.Preferences preferences,
    int version,
    List<Day> days) {

  public NewTrip {
    days = List.copyOf(days);
  }

  public record Day(UUID id, int index, LocalDate date) {}
}
