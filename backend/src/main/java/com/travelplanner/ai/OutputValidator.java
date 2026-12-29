package com.travelplanner.ai;

import com.travelplanner.ai.Contracts.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class OutputValidator {
  private static final int MAX_CHAT_REPLY_LENGTH = 2000; // ChatMessage.content in openapi.yaml
  private static final Set<String> TYPES =
      Set.of("attraction", "restaurant", "transport", "custom", "other");
  private static final Set<String> MODES = Set.of("WALK", "DRIVE", "TRANSIT", "BICYCLE");

  static void check(Trip trip, Object input, Object result) {
    List<Day> days;
    var seen = new HashSet<UUID>();
    var places = new HashSet<UUID>();
    if (result instanceof ChatOutput chat) {
      String reply = chat.reply();
      require(reply != null && !reply.isBlank(), "Missing reply");
      require(
          reply.codePointCount(0, reply.length()) <= MAX_CHAT_REPLY_LENGTH,
          "Reply exceeds 2000 characters");
      if (chat.itinerary() == null) return;
      days = chat.itinerary().days();
      checkItems(chat.itinerary().unscheduled(), seen, places, trip.budget().currency());
    } else {
      days = ((GenerateOutput) result).days();
    }
    require(
        days.size() == ChronoUnit.DAYS.between(trip.startDate(), trip.endDate()) + 1,
        "Wrong day count");
    int index = 1;
    for (Day day : days) {
      require(day.dayIndex() == index++, "Invalid day_index");
      require(
          day.theme() == null ? input instanceof ChatInput : day.theme().length() <= 100,
          "Invalid theme");
      checkItems(day.items(), seen, places, trip.budget().currency());
    }
    if (input instanceof GenerateInput generate
        && generate.preferences() != null
        && generate.preferences().mustVisit() != null) {
      for (Place place : generate.preferences().mustVisit()) {
        require(places.contains(place.placeId()), "Missing must_visit");
      }
    }
  }

  private static void checkItems(
      List<Item> items, Set<UUID> seen, Set<UUID> places, String currency) {
    for (Item item : items) {
      require(TYPES.contains(item.type()), "Invalid item type");
      require(item.itemId() == null || seen.add(item.itemId()), "Duplicate item");
      if (item.placeId() != null) places.add(item.placeId());
      int choices =
          (item.placeId() == null ? 0 : 1)
              + (item.placeName() == null ? 0 : 1)
              + (item.title() == null ? 0 : 1);
      require(choices == 1, "Expected one of place_id, place_name or title");
      require(item.placeName() == null || !item.placeName().isBlank(), "Empty place_name");
      require(
          item.title() == null
              || (!item.title().isBlank()
                  && item.title().length() <= 200
                  && Set.of("custom", "transport").contains(item.type())),
          "Invalid title");
      require(item.notes() == null || item.notes().length() <= 1000, "Notes too long");
      require(
          item.transportMode() == null || MODES.contains(item.transportMode()),
          "Invalid transport mode");
      checkTime(item.startTime());
      checkTime(item.endTime());
      require(
          item.startTime() == null || !item.startTime().equals(item.endTime()), "Equal item times");
      Money cost = item.estCost();
      if (cost != null) {
        require(cost.amount() != null && cost.amount().signum() >= 0, "Invalid total cost");
        require(currency.equals(cost.currency()), "Wrong trip currency");
      }
    }
  }

  private static void checkTime(String time) {
    require(time == null || time.matches("([01][0-9]|2[0-3]):[0-5][0-9]"), "Invalid time");
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalArgumentException(message);
  }
}
