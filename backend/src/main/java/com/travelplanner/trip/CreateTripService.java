package com.travelplanner.trip;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;

@Service
public final class CreateTripService {
  private static final int MAX_TRIP_DAYS = 30;
  private static final Set<String> STYLES = Set.of("shopping", "food", "culture", "nature");
  private static final Set<String> PACES = Set.of("relaxed", "moderate", "packed");
  private static final Set<String> TRANSPORT_MODES = Set.of("WALK", "DRIVE", "TRANSIT", "BICYCLE");

  private final CityLookup cityLookup;
  private final TripWriter tripWriter;

  public CreateTripService(CityLookup cityLookup, TripWriter tripWriter) {
    this.cityLookup = Objects.requireNonNull(cityLookup);
    this.tripWriter = Objects.requireNonNull(tripWriter);
  }

  public NewTrip create(UUID ownerId, CreateTripRequest request) {
    Objects.requireNonNull(ownerId, "A signed-in owner is required");
    validate(request);

    City city =
        cityLookup
            .findCity(request.city_place_id())
            .orElseThrow(
                () -> new ValidationException(Map.of("city_place_id", "Choose a valid city.")));
    int dayCount = (int) ChronoUnit.DAYS.between(request.start_date(), request.end_date()) + 1;
    List<NewTrip.Day> days = new ArrayList<>(dayCount);
    for (int offset = 0; offset < dayCount; offset++) {
      days.add(
          new NewTrip.Day(UUID.randomUUID(), offset + 1, request.start_date().plusDays(offset)));
    }

    String title = request.title() == null ? city.name() + " trip" : request.title();
    NewTrip trip =
        new NewTrip(
            UUID.randomUUID(),
            ownerId,
            title,
            request.city_place_id(),
            city,
            request.start_date(),
            request.end_date(),
            request.traveler_count(),
            request.budget(),
            CreateTripRequest.Preferences.copyOf(request.preferences()),
            1,
            days);
    tripWriter.save(trip);
    return trip;
  }

  private static void validate(CreateTripRequest request) {
    if (request == null) {
      throw new ValidationException(Map.of("body", "A request body is required."));
    }
    Map<String, String> errors = new LinkedHashMap<>();
    if (request.city_place_id() == null || request.city_place_id().isBlank()) {
      errors.put("city_place_id", "A city is required.");
    }
    if (request.title() != null && length(request.title()) > 100) {
      errors.put("title", "Use at most 100 characters.");
    }
    validateDates(request.start_date(), request.end_date(), errors);
    if (request.traveler_count() == null
        || request.traveler_count() < 1
        || request.traveler_count() > 20) {
      errors.put("traveler_count", "Enter a whole number from 1 to 20.");
    }
    validateBudget(request.budget(), errors);
    validatePreferences(request.preferences(), errors);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
  }

  private static void validateDates(LocalDate start, LocalDate end, Map<String, String> errors) {
    if (start == null) {
      errors.put("start_date", "A start date is required.");
    }
    if (end == null) {
      errors.put("end_date", "An end date is required.");
    } else if (start != null) {
      long daysBetween = ChronoUnit.DAYS.between(start, end);
      if (daysBetween < 0) {
        errors.put("end_date", "The end date must be on or after the start date.");
      } else if (daysBetween >= MAX_TRIP_DAYS) {
        errors.put("end_date", "Choose a trip of at most 30 days.");
      }
    }
  }

  private static void validateBudget(CreateTripRequest.Budget budget, Map<String, String> errors) {
    if (budget == null) {
      errors.put("budget", "A budget with a currency is required.");
      return;
    }
    if (budget.amount() != null && budget.amount().signum() < 0) {
      errors.put("budget.amount", "The budget cannot be negative.");
    }
    try {
      if (budget.currency() == null) {
        errors.put("budget.currency", "A currency is required.");
      } else if (!Currency.getInstance(budget.currency())
          .getCurrencyCode()
          .equals(budget.currency())) {
        errors.put("budget.currency", "Use an uppercase ISO 4217 currency code.");
      }
    } catch (IllegalArgumentException e) {
      errors.put("budget.currency", "Use an uppercase ISO 4217 currency code.");
    }
  }

  private static void validatePreferences(
      CreateTripRequest.Preferences preferences, Map<String, String> errors) {
    if (preferences == null) {
      return;
    }
    validateList(
        preferences.must_visit_place_ids(), "must_visit_place_ids", Objects::nonNull, errors);
    if (preferences.must_do() != null && preferences.must_do().size() > 10) {
      errors.put("preferences.must_do", "Enter at most 10 activities.");
    } else {
      validateList(
          preferences.must_do(), "must_do", value -> value != null && length(value) <= 200, errors);
    }
    validateList(
        preferences.styles(), "styles", value -> value != null && STYLES.contains(value), errors);
    if (preferences.pace() != null && !PACES.contains(preferences.pace())) {
      errors.put("preferences.pace", "Choose relaxed, moderate, or packed.");
    }
    validateList(
        preferences.transport_modes(),
        "transport_modes",
        value -> value != null && TRANSPORT_MODES.contains(value),
        errors);
  }

  private static <T> void validateList(
      List<T> values, String field, Predicate<T> valid, Map<String, String> errors) {
    if (values == null) {
      return;
    }
    for (int index = 0; index < values.size(); index++) {
      if (!valid.test(values.get(index))) {
        errors.put("preferences." + field + "[" + index + "]", "Invalid value.");
      }
    }
  }

  private static int length(String value) {
    return value.codePointCount(0, value.length());
  }

  @FunctionalInterface
  public interface CityLookup {
    /** Empty means the ID does not identify a city. Provider failures are reported separately. */
    Optional<City> findCity(String cityPlaceId);
  }

  @FunctionalInterface
  public interface TripWriter {
    /** Save the trip and its days together in one transaction. */
    void save(NewTrip trip);
  }

  public record City(String name, String timezone, double latitude, double longitude) {
    public City {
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

  public static final class ValidationException extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;
    private final LinkedHashMap<String, String> details;

    private ValidationException(Map<String, String> details) {
      super("Invalid trip details.");
      this.details = new LinkedHashMap<>(details);
    }

    public Map<String, String> details() {
      return Map.copyOf(details);
    }
  }
}
