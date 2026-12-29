package com.travelplanner.trip.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.travelplanner.trip.error.TripProblem;
import com.travelplanner.trip.model.CreateTripRequest;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.repository.AiJobRepository;
import com.travelplanner.trip.repository.PlaceRepository;
import com.travelplanner.trip.repository.TripRepository;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TripManagementService {
  private final TripRepository trips;
  private final PlaceRepository places;
  private final AiJobRepository jobs;
  private final ObjectMapper json;

  TripManagementService(
      TripRepository trips, PlaceRepository places, AiJobRepository jobs, ObjectMapper json) {
    this.trips = trips;
    this.places = places;
    this.jobs = jobs;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public TripModels.TripList list(UUID owner, int page, int size) {
    if (page < 1) throw TripProblem.invalid("page", "Page must be at least 1.");
    if (size < 1 || size > 50) throw TripProblem.invalid("size", "Choose 1 to 50 results.");
    return trips.list(owner, page, size);
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public TripModels.Trip get(UUID owner, UUID trip) {
    return view(owned(owner, trip, false));
  }

  @Transactional
  public TripModels.Trip patch(UUID owner, UUID trip, TripModels.Patch patch) {
    TripRepository.Row row = owned(owner, trip, true);
    requireWritable(row, patch.version());
    var updated =
        new CreateTripRequest(
            row.cityPlaceId(),
            otherwise(patch.title(), row.title()),
            otherwise(patch.start_date(), row.start()),
            otherwise(patch.end_date(), row.end()),
            otherwise(patch.traveler_count(), row.travelers()),
            otherwise(patch.budget(), row.budget()),
            otherwise(patch.preferences(), row.preferences()));
    CreateTripService.validate(updated);
    if (!row.budget().currency().equals(updated.budget().currency())
        && trips.items(trip, row.budget().currency()).stream()
            .anyMatch(item -> item.item().est_cost() != null)) {
      throw TripProblem.invalid(
          "budget.currency", "The currency cannot change after an activity has a cost.");
    }
    requireMustVisit(owner, updated.preferences());
    boolean datesChanged =
        !row.start().equals(updated.start_date()) || !row.end().equals(updated.end_date());
    if (datesChanged) {
      int days = (int) ChronoUnit.DAYS.between(updated.start_date(), updated.end_date()) + 1;
      trips.resize(trip, trips.days(trip), updated.start_date(), days);
    }
    trips.updateBasics(trip, updated);
    TripRepository.Row saved = owned(owner, trip, false);
    if (datesChanged) {
      snapshot(saved, storedItinerary(saved), "edit_basics", saved.version());
    }
    return view(saved);
  }

  @Transactional
  public void delete(UUID owner, UUID trip) {
    owned(owner, trip, true);
    jobs.cancel(trip);
    trips.delete(trip);
  }

  @Transactional
  public TripModels.SaveResponse save(UUID owner, UUID trip, TripModels.SaveRequest request) {
    TripRepository.Row row = owned(owner, trip, true);
    requireWritable(row, request.version());
    return persist(row, request.itinerary(), "manual_save");
  }

  // The caller holds the owning trip row lock inside the transaction.
  TripModels.SaveResponse persist(
      TripRepository.Row row, TripModels.ItineraryInput itinerary, String source) {
    Set<UUID> retained = validate(row, itinerary, "");
    for (int index = 0; index < itinerary.days().size(); index++) {
      TripModels.DayInput day = itinerary.days().get(index);
      trips.updateDay(day);
      writeItems(row.id(), day.day_id(), day.items(), "days[" + index + "].items");
    }
    writeItems(row.id(), null, itinerary.unscheduled(), "unscheduled");
    trips.removeOmittedItems(row.id(), retained);
    TripModels.SaveResponse saved = trips.incrementVersion(row.id());
    snapshot(row, itinerary, source, saved.version());
    return saved;
  }

  private void writeItems(UUID trip, UUID day, List<TripModels.ItemInput> items, String path) {
    for (int index = 0; index < items.size(); index++) {
      if (!trips.upsertItem(trip, day, items.get(index), index + 1)) {
        throw TripProblem.invalid(
            path + "[" + index + "].item_id", "This activity ID is unavailable.");
      }
    }
  }

  TripRepository.Row owned(UUID owner, UUID trip, boolean lock) {
    return trips.find(owner, trip, lock).orElseThrow(TripProblem::notFound);
  }

  TripModels.ItineraryInput storedItinerary(TripRepository.Row row) {
    Map<UUID, List<TripModels.ItemInput>> byDay = new HashMap<>();
    List<TripModels.ItemInput> unscheduled = new ArrayList<>();
    for (TripRepository.ItemRow item : trips.items(row.id(), row.budget().currency())) {
      if (item.dayId() == null) {
        unscheduled.add(item.item());
      } else {
        byDay.computeIfAbsent(item.dayId(), ignored -> new ArrayList<>()).add(item.item());
      }
    }
    return new TripModels.ItineraryInput(
        trips.days(row.id()).stream()
            .map(
                day ->
                    new TripModels.DayInput(
                        day.id(),
                        byDay.getOrDefault(day.id(), List.of()),
                        day.theme(),
                        day.hotel(),
                        day.hotelNotes()))
            .toList(),
        unscheduled);
  }

  Set<UUID> validate(TripRepository.Row row, TripModels.ItineraryInput itinerary, String prefix) {
    return ItineraryValidator.validate(
        itinerary, trips.days(row.id()), visible(row, itinerary), row.budget().currency(), prefix);
  }

  Map<UUID, TripModels.Place> visible(TripRepository.Row row, TripModels.ItineraryInput itinerary) {
    return places.visible(row.owner(), ItineraryValidator.placeIds(itinerary));
  }

  TripModels.Itinerary render(TripRepository.Row row, TripModels.ItineraryInput input) {
    var placeData = visible(row, input);
    Map<UUID, TripModels.DayInput> byId = new HashMap<>();
    for (TripModels.DayInput day : input.days()) byId.put(day.day_id(), day);
    List<TripModels.Day> days =
        trips.days(row.id()).stream()
            .map(
                date -> {
                  var day = byId.get(date.id());
                  return new TripModels.Day(
                      date.id(),
                      date.index(),
                      date.date(),
                      day.theme(),
                      findPlace(placeData, day.hotel_place_id()),
                      day.hotel_notes(),
                      items(day.items(), placeData));
                })
            .toList();
    return new TripModels.Itinerary(days, items(input.unscheduled(), placeData));
  }

  private static List<TripModels.Item> items(
      List<TripModels.ItemInput> items, Map<UUID, TripModels.Place> placeData) {
    return items.stream()
        .map(
            item ->
                new TripModels.Item(
                    item.item_id(),
                    item.type(),
                    findPlace(placeData, item.place_id()),
                    item.title(),
                    item.start_time(),
                    item.end_time(),
                    item.est_cost(),
                    item.transport_mode(),
                    item.notes()))
        .toList();
  }

  private static TripModels.Place findPlace(Map<UUID, TripModels.Place> places, UUID id) {
    return id == null ? null : places.get(id);
  }

  private TripModels.Trip view(TripRepository.Row row) {
    var itinerary = render(row, storedItinerary(row));
    return new TripModels.Trip(
        row.id(),
        row.title(),
        row.city(),
        row.timezone(),
        row.cityPlaceId(),
        row.lat(),
        row.lng(),
        row.start(),
        row.end(),
        row.travelers(),
        row.budget(),
        row.preferences(),
        row.version(),
        jobs.latestGeneration(row.id()),
        itinerary.days(),
        itinerary.unscheduled());
  }

  private void requireWritable(TripRepository.Row trip, Integer version) {
    if (version == null) throw TripProblem.invalid("version", "The current version is required.");
    jobs.requireIdle(trip.id());
    if (version != trip.version()) throw TripProblem.versionConflict(trip.version());
  }

  private void requireMustVisit(UUID owner, CreateTripRequest.Preferences preferences) {
    if (preferences == null || preferences.must_visit_place_ids() == null) return;
    Set<UUID> ids = Set.copyOf(preferences.must_visit_place_ids());
    if (places.visible(owner, ids).size() != ids.size()) {
      throw TripProblem.invalid("preferences.must_visit_place_ids", "Choose available places.");
    }
  }

  private void snapshot(
      TripRepository.Row row, TripModels.ItineraryInput input, String source, int version) {
    ObjectNode snapshot = json.valueToTree(input);
    Map<UUID, Integer> indexes = new HashMap<>();
    for (TripRepository.DayRow day : trips.days(row.id())) indexes.put(day.id(), day.index());
    for (int index = 0; index < input.days().size(); index++) {
      ((ObjectNode) snapshot.path("days").get(index))
          .put("day_index", indexes.get(input.days().get(index).day_id()));
    }
    snapshot.put("start_date", row.start().toString());
    snapshot.put("end_date", row.end().toString());
    trips.snapshot(row.id(), version, row.owner(), source, snapshot);
  }

  private static <T> T otherwise(T supplied, T previous) {
    return supplied == null ? Objects.requireNonNull(previous) : supplied;
  }
}
