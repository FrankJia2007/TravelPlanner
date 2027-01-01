package com.travelplanner.trip.model;

import java.time.DateTimeException;
import java.time.ZoneId;

public record TripCity(String name, String timezone, double latitude, double longitude) {
  public TripCity {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("City name is required.");
    }
    if (timezone == null || !ZoneId.getAvailableZoneIds().contains(timezone)) {
      throw new DateTimeException("A city timezone from the IANA database is required.");
    }
    if (!Double.isFinite(latitude)
        || latitude < -90
        || latitude > 90
        || !Double.isFinite(longitude)
        || longitude < -180
        || longitude > 180) {
      throw new IllegalArgumentException("City coordinates are out of range.");
    }
  }
}
