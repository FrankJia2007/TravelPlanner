package com.travelplanner.trip.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The JSON fields accepted by POST /api/v1/trips. */
public record CreateTripRequest(
    String city_place_id,
    String title,
    LocalDate start_date,
    LocalDate end_date,
    @JsonDeserialize(using = TravelerCountDeserializer.class) Integer traveler_count,
    Budget budget,
    Preferences preferences) {

  public record Budget(BigDecimal amount, String currency) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Preferences(
      List<UUID> must_visit_place_ids,
      List<String> must_do,
      List<String> styles,
      String pace,
      List<String> transport_modes) {

    public static Preferences copyOf(Preferences preferences) {
      if (preferences == null) {
        return new Preferences(null, null, null, null, null);
      }
      return new Preferences(
          copyList(preferences.must_visit_place_ids),
          copyList(preferences.must_do),
          copyList(preferences.styles),
          preferences.pace,
          copyList(preferences.transport_modes));
    }

    private static <T> List<T> copyList(List<T> values) {
      return values == null ? null : List.copyOf(values);
    }
  }

  public static final class TravelerCountDeserializer extends StdDeserializer<Integer> {
    private static final long serialVersionUID = 1L;

    public TravelerCountDeserializer() {
      super(Integer.class);
    }

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context)
        throws IOException {
      if (!parser.isExpectedNumberIntToken()) {
        return (Integer) context.handleUnexpectedToken(Integer.class, parser);
      }
      return parser.getIntValue();
    }
  }
}
