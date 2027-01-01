package com.travelplanner.trip.service;

import com.travelplanner.ai.AiWorkflowService;
import com.travelplanner.ai.Contracts;
import com.travelplanner.ai.WorkflowException;
import com.travelplanner.trip.client.GooglePlacesSearchClient;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.repository.PlaceRepository;
import com.travelplanner.trip.repository.TripRepository;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AiTripPlanningService {
  private final AiWorkflowService workflow;
  private final GooglePlacesSearchClient google;
  private final PlaceRepository places;

  AiTripPlanningService(
      AiWorkflowService workflow, GooglePlacesSearchClient google, PlaceRepository places) {
    this.workflow = workflow;
    this.google = google;
    this.places = places;
  }

  record Context(
      TripRepository.Row trip,
      List<TripRepository.DayRow> dates,
      TripModels.ItineraryInput current,
      Map<UUID, TripModels.Place> knownPlaces,
      Contracts.Preferences preferences) {}

  record Draft(
      String reply,
      List<Contracts.Day> days,
      List<Contracts.Item> unscheduled,
      Map<String, TripModels.PlaceSearchResult> matches) {}

  record Plan(TripModels.ItineraryInput itinerary, List<String> unresolved) {}

  Context context(
      TripRepository.Row trip,
      List<TripRepository.DayRow> dates,
      TripModels.ItineraryInput itinerary) {
    var preferences = trip.preferences();
    Set<UUID> ids = ItineraryValidator.placeIds(itinerary);
    List<UUID> mustVisit = orEmpty(preferences.must_visit_place_ids()).stream().distinct().toList();
    ids.addAll(mustVisit);
    var known = places.visible(trip.owner(), ids);
    List<Contracts.Place> required = new ArrayList<>();
    for (UUID id : mustVisit) {
      var place = known.get(id);
      if (place == null || !place.resolved()) throw invalid();
      required.add(aiPlace(place));
    }
    return new Context(
        trip,
        dates,
        itinerary,
        known,
        new Contracts.Preferences(
            required,
            orEmpty(preferences.must_do()),
            orEmpty(preferences.styles()),
            preferences.pace(),
            orEmpty(preferences.transport_modes())));
  }

  Draft draft(Context context, TripModels.ChatRequest chat, Instant deadline) {
    TripRepository.Row row = context.trip();
    var trip =
        new Contracts.Trip(
            row.city(),
            row.start(),
            row.end(),
            row.travelers(),
            new Contracts.Budget(row.budget().amount(), row.budget().currency()));
    if (chat == null) {
      var output = workflow.generate(new Contracts.GenerateInput(trip, context.preferences()));
      if (output == null) throw invalid();
      return withMatches(null, output.days(), List.of(), context, deadline);
    }
    var messages =
        chat.messages().stream()
            .map(message -> new Contracts.Message(message.role(), message.content()))
            .toList();
    var output =
        workflow.chat(
            new Contracts.ChatInput(trip, context.preferences(), messages, existing(context)));
    if (output == null
        || PlaceService.blank(output.reply())
        || PlaceService.length(output.reply()) > 2000) {
      throw invalid();
    }
    if (output.itinerary() == null) return new Draft(output.reply(), null, List.of(), Map.of());
    return withMatches(
        output.reply(),
        output.itinerary().days(),
        output.itinerary().unscheduled(),
        context,
        deadline);
  }

  private Draft withMatches(
      String reply,
      List<Contracts.Day> days,
      List<Contracts.Item> unscheduled,
      Context context,
      Instant deadline) {
    if (days == null || days.size() != context.dates().size() || unscheduled == null)
      throw invalid();
    Set<String> names = new HashSet<>();
    for (int index = 0; index < days.size(); index++) {
      Contracts.Day day = days.get(index);
      if (day == null || day.dayIndex() != index + 1) throw invalid();
      collect(day.items(), names);
    }
    collect(unscheduled, names);
    Map<String, TripModels.PlaceSearchResult> matches = new HashMap<>();
    for (String name : names) {
      Duration time = Duration.between(Instant.now(), deadline);
      if (time.isNegative() || time.isZero())
        throw new WorkflowException(WorkflowException.Code.AI_TIMEOUT, null);
      var results = google.search(name, context.trip().city(), 5, time);
      List<TripModels.PlaceSearchResult> exact =
          results.stream()
              .filter(result -> normalized(result.name()).equals(normalized(name)))
              .filter(result -> result.lat() != null && result.lng() != null)
              .toList();
      if (exact.size() == 1) matches.put(name, exact.getFirst());
    }
    return new Draft(reply, days, unscheduled, matches);
  }

  private static void collect(List<Contracts.Item> items, Set<String> names) {
    if (items == null) throw invalid();
    for (Contracts.Item item : items) {
      if (item == null) throw invalid();
      if (item.placeName() != null) {
        if (PlaceService.blank(item.placeName()) || PlaceService.length(item.placeName()) > 200) {
          throw invalid();
        }
        names.add(item.placeName());
      }
    }
  }

  // Runs in the job completion transaction. A failed proposal leaves no partial place rows.
  Plan resolve(Context context, Draft draft) {
    Map<UUID, TripModels.DayInput> currentDays = new HashMap<>();
    Map<UUID, TripModels.ItemInput> currentItems = new HashMap<>();
    for (TripModels.DayInput day : context.current().days()) {
      currentDays.put(day.day_id(), day);
      for (TripModels.ItemInput item : day.items()) currentItems.put(item.item_id(), item);
    }
    for (TripModels.ItemInput item : context.current().unscheduled())
      currentItems.put(item.item_id(), item);
    var resolution = new Resolution(context, draft, currentItems);
    List<TripModels.DayInput> days = new ArrayList<>();
    for (int index = 0; index < draft.days().size(); index++) {
      var day = draft.days().get(index);
      UUID id = context.dates().get(index).id();
      var current = currentDays.get(id);
      days.add(
          new TripModels.DayInput(
              id,
              resolution.items(day.items()),
              day.theme(),
              current.hotel_place_id(),
              current.hotel_notes()));
    }
    var itinerary = new TripModels.ItineraryInput(days, resolution.items(draft.unscheduled()));
    if (draft.reply() == null
        && !ItineraryValidator.placeIds(itinerary)
            .containsAll(
                context.preferences().mustVisit().stream()
                    .map(Contracts.Place::placeId)
                    .toList())) {
      throw invalid();
    }
    return new Plan(itinerary, List.copyOf(resolution.unresolved.values()));
  }

  private final class Resolution {
    private final Context context;
    private final Draft draft;
    private final Map<UUID, TripModels.ItemInput> currentItems;
    private final Map<String, TripModels.Place> registered = new HashMap<>();
    private final Map<String, String> unresolved = new LinkedHashMap<>();

    private Resolution(Context context, Draft draft, Map<UUID, TripModels.ItemInput> currentItems) {
      this.context = context;
      this.draft = draft;
      this.currentItems = currentItems;
    }

    private List<TripModels.ItemInput> items(List<Contracts.Item> source) {
      return source.stream().map(this::item).toList();
    }

    private TripModels.ItemInput item(Contracts.Item raw) {
      UUID id = raw.itemId();
      var current = id == null ? null : currentItems.get(id);
      if (id != null && current == null) throw invalid();
      UUID placeId = raw.placeId();
      String title = raw.title();
      if (placeId != null) {
        var known = context.knownPlaces().get(placeId);
        if (known == null || "hotel".equals(known.category())) throw invalid();
      }
      if (raw.placeName() != null) {
        var place = registered.computeIfAbsent(raw.placeName(), this::register);
        placeId = place.place_id();
      }
      if (current != null && placeId == null && current.place_id() != null) {
        var previous = context.knownPlaces().get(current.place_id());
        if (previous != null && !previous.resolved() && previous.name().equals(title)) {
          placeId = previous.place_id();
          title = current.title();
        }
      } else if (current != null && placeId != null && placeId.equals(current.place_id())) {
        title = current.title();
      }
      var amount = raw.estCost();
      return new TripModels.ItemInput(
          id == null ? UUID.randomUUID() : id,
          raw.type(),
          placeId,
          title,
          raw.startTime(),
          raw.endTime(),
          amount == null ? null : new TripModels.Money(amount.amount(), amount.currency()),
          raw.transportMode(),
          raw.notes());
    }

    private TripModels.Place register(String name) {
      var match = draft.matches().get(name);
      if (match != null) {
        if ("hotel".equals(match.category())) throw invalid();
        return places
            .register(context.trip().owner(), match.register(), match.category(), true)
            .place();
      }
      unresolved.putIfAbsent(normalized(name), name);
      String city = context.trip().city();
      var custom =
          new TripModels.AddPlace(
              "custom",
              null,
              name,
              null,
              null,
              null,
              null,
              PlaceService.length(city) <= 100 ? city : null);
      return places.register(context.trip().owner(), custom, "other", false).place();
    }
  }

  private static Contracts.ExistingItinerary existing(Context context) {
    Map<UUID, TripRepository.DayRow> dates = new HashMap<>();
    for (TripRepository.DayRow date : context.dates()) dates.put(date.id(), date);
    List<Contracts.ExistingDay> days =
        context.current().days().stream()
            .map(
                day ->
                    new Contracts.ExistingDay(
                        dates.get(day.day_id()).index(),
                        day.theme(),
                        existingItems(day.items(), context),
                        hotel(day.hotel_place_id(), context)))
            .sorted(java.util.Comparator.comparingInt(Contracts.ExistingDay::dayIndex))
            .toList();
    return new Contracts.ExistingItinerary(
        days, existingItems(context.current().unscheduled(), context));
  }

  private static List<Contracts.ExistingItem> existingItems(
      List<TripModels.ItemInput> input, Context context) {
    return input.stream()
        .map(
            item -> {
              var place =
                  item.place_id() == null ? null : context.knownPlaces().get(item.place_id());
              var cost = item.est_cost();
              String title = item.title();
              String type = item.type();
              if (place != null) {
                if (place.resolved()) {
                  title = null;
                } else {
                  title = place.name();
                  type = "custom";
                }
              }
              return new Contracts.ExistingItem(
                  item.item_id(),
                  type,
                  place == null || !place.resolved() ? null : aiPlace(place),
                  title,
                  item.start_time(),
                  item.end_time(),
                  cost == null ? null : new Contracts.Money(cost.amount(), cost.currency()),
                  item.transport_mode(),
                  item.notes());
            })
        .toList();
  }

  private static Contracts.Hotel hotel(UUID id, Context context) {
    if (id == null) return null;
    var place = context.knownPlaces().get(id);
    return place == null || !place.resolved()
        ? null
        : new Contracts.Hotel(place.name(), place.lat(), place.lng());
  }

  private static Contracts.Place aiPlace(TripModels.Place place) {
    return new Contracts.Place(place.place_id(), place.name(), place.lat(), place.lng());
  }

  private static String normalized(String value) {
    return Normalizer.normalize(value, Normalizer.Form.NFKD)
        .toLowerCase(Locale.ROOT)
        .replaceAll("[^\\p{L}\\p{N}]", "");
  }

  private static <T> List<T> orEmpty(List<T> values) {
    return Optional.ofNullable(values).orElse(List.of());
  }

  static WorkflowException invalid() {
    return new WorkflowException(WorkflowException.Code.AI_INVALID_OUTPUT, null);
  }
}
