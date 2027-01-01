package com.travelplanner.trip.model;

import java.util.List;

public final class PlaceCategory {
  private PlaceCategory() {}

  public static String fromGoogleTypes(List<String> types) {
    if (types == null) return "other";
    if (types.contains("lodging")) return "hotel";
    if (types.contains("restaurant") || types.contains("cafe") || types.contains("bar")) {
      return "restaurant";
    }
    if (types.contains("tourist_attraction")
        || types.contains("museum")
        || types.contains("park")) {
      return "attraction";
    }
    return "other";
  }
}
