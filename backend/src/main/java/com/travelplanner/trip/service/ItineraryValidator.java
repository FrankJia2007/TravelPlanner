package com.travelplanner.trip.service;

import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.repository.TripRepository;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

final class ItineraryValidator {
  private static final Set<String> TYPES =
      Set.of("attraction", "restaurant", "transport", "custom", "other");
  private static final Set<String> MODES = Set.of("WALK", "DRIVE", "TRANSIT", "BICYCLE");
  private static final Pattern TIME = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

  private ItineraryValidator() {}

  static Set<UUID> placeIds(TripModels.ItineraryInput input) {
    Set<UUID> ids = new HashSet<>();
    if (input == null) return ids;
    if (input.days() != null) {
      for (TripModels.DayInput day : input.days()) {
        if (day == null) continue;
        if (day.hotel_place_id() != null) ids.add(day.hotel_place_id());
        collectPlaces(ids, day.items());
      }
    }
    collectPlaces(ids, input.unscheduled());
    return ids;
  }

  private static void collectPlaces(Set<UUID> ids, List<TripModels.ItemInput> items) {
    if (items == null) return;
    for (TripModels.ItemInput item : items) {
      if (item != null && item.place_id() != null) ids.add(item.place_id());
    }
  }

  static Set<UUID> validate(
      TripModels.ItineraryInput input,
      List<TripRepository.DayRow> stored,
      Map<UUID, TripModels.Place> places,
      String currency,
      String prefix) {
    if (input == null)
      throw TripProblem.invalid(
          prefix.isEmpty() ? "body" : "itinerary", "An itinerary is required.");
    Map<String, String> errors = new LinkedHashMap<>();
    Set<UUID> days = new HashSet<>();
    Set<UUID> items = new HashSet<>();
    List<TripModels.DayInput> proposed = input.days();
    if (proposed == null) {
      errors.put(prefix + "days", "Include all existing days.");
    } else {
      Set<UUID> existing = new HashSet<>(stored.stream().map(TripRepository.DayRow::id).toList());
      for (int index = 0; index < proposed.size(); index++) {
        String path = prefix + "days[" + index + "]";
        TripModels.DayInput day = proposed.get(index);
        if (day == null) {
          errors.put(path, "A day is required.");
          continue;
        }
        if (!existing.contains(day.day_id()) || !days.add(day.day_id())) {
          errors.put(path + ".day_id", "Use each of this trip's days exactly once.");
        }
        length(day.theme(), 100, path + ".theme", errors);
        length(day.hotel_notes(), 1000, path + ".hotel_notes", errors);
        if (day.hotel_place_id() != null) {
          TripModels.Place hotel = places.get(day.hotel_place_id());
          if (hotel == null || !"hotel".equals(hotel.category())) {
            errors.put(path + ".hotel_place_id", "Choose an available hotel.");
          }
        }
        validateItems(day.items(), path + ".items", places, currency, items, errors);
      }
      if (days.size() != existing.size()) {
        errors.put(prefix + "days", "Include every day in this trip.");
      }
    }
    validateItems(input.unscheduled(), prefix + "unscheduled", places, currency, items, errors);
    if (!errors.isEmpty()) throw TripProblem.invalid(errors);
    return items;
  }

  private static void validateItems(
      List<TripModels.ItemInput> input,
      String path,
      Map<UUID, TripModels.Place> places,
      String currency,
      Set<UUID> seen,
      Map<String, String> errors) {
    if (input == null) {
      errors.put(path, "An activity list is required.");
      return;
    }
    for (int index = 0; index < input.size(); index++) {
      validateItem(input.get(index), path + "[" + index + "]", places, currency, seen, errors);
    }
  }

  private static void validateItem(
      TripModels.ItemInput item,
      String path,
      Map<UUID, TripModels.Place> places,
      String currency,
      Set<UUID> seen,
      Map<String, String> errors) {
    if (item == null) {
      errors.put(path, "An activity is required.");
      return;
    }
    if (item.item_id() == null || !seen.add(item.item_id())) {
      errors.put(path + ".item_id", "Each activity needs a unique ID.");
    }
    if (item.type() == null || !TYPES.contains(item.type())) {
      errors.put(path + ".type", "Choose a supported activity type.");
    }
    if (item.place_id() == null) {
      if (!"custom".equals(item.type()) && !"transport".equals(item.type())) {
        errors.put(path + ".place_id", "This activity needs a place.");
      }
      if (PlaceService.blank(item.title())) {
        errors.put(path + ".title", "An activity without a place needs a title.");
      }
    } else if (!places.containsKey(item.place_id())) {
      errors.put(path + ".place_id", "Choose an available place.");
    }
    length(item.title(), 200, path + ".title", errors);
    length(item.notes(), 1000, path + ".notes", errors);
    time(item.start_time(), path + ".start_time", errors);
    time(item.end_time(), path + ".end_time", errors);
    if (item.start_time() != null && item.start_time().equals(item.end_time())) {
      errors.put(path + ".end_time", "Start and end times must differ.");
    }
    if (item.est_cost() != null) {
      if (item.est_cost().amount() == null || item.est_cost().amount().signum() < 0) {
        errors.put(path + ".est_cost.amount", "Use a non-negative amount.");
      }
      if (!currency.equals(item.est_cost().currency())) {
        errors.put(path + ".est_cost.currency", "Use the trip currency.");
      }
    }
    if (item.transport_mode() != null && !MODES.contains(item.transport_mode())) {
      errors.put(path + ".transport_mode", "Choose a supported transport mode.");
    }
  }

  private static void length(String value, int max, String path, Map<String, String> errors) {
    if (value != null && PlaceService.length(value) > max) {
      errors.put(path, "Use at most " + max + " characters.");
    }
  }

  private static void time(String value, String path, Map<String, String> errors) {
    if (value != null && !TIME.matcher(value).matches()) {
      errors.put(path, "Use HH:mm.");
    }
  }
}
