package com.travelplanner.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Contracts {
  private Contracts() {}

  // TODO(ai): Reconcile these Java DTOs with Group 2 when docs/contracts/ai-workflow.md lands.
  // Both amounts cover the whole party. A null budget amount means no spending limit.
  public record Budget(BigDecimal amount, String currency) {}

  public record Money(BigDecimal amount, String currency) {}

  public record Trip(
      String city, LocalDate startDate, LocalDate endDate, int travelerCount, Budget budget) {}

  public record Place(UUID placeId, String name, double lat, double lng) {}

  public record Hotel(String name, double lat, double lng) {}

  public record Preferences(
      List<Place> mustVisit,
      List<String> mustDo,
      List<String> styles,
      String pace,
      List<String> transportModes) {}

  public record Message(String role, String content) {}

  public record GenerateInput(Trip trip, Preferences preferences) {}

  public record GenerateOutput(List<Day> days) {}

  public record ChatInput(
      Trip trip, Preferences preferences, List<Message> messages, ExistingItinerary itinerary) {}

  public record ExistingItinerary(List<ExistingDay> days, List<ExistingItem> unscheduled) {}

  public record ExistingDay(int dayIndex, String theme, List<ExistingItem> items, Hotel hotel) {}

  public record ExistingItem(
      UUID itemId,
      String type,
      Place place,
      String title,
      String startTime,
      String endTime,
      Money estCost,
      String transportMode,
      String notes) {}

  public record ChatOutput(String reply, Itinerary itinerary) {}

  public record Itinerary(List<Day> days, List<Item> unscheduled) {}

  public record Day(int dayIndex, String theme, List<Item> items) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Item(
      UUID itemId,
      String type,
      UUID placeId,
      String placeName,
      String title,
      String startTime,
      String endTime,
      Money estCost,
      String transportMode,
      String notes) {}
}
