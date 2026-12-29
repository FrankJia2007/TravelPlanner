package com.travelplanner.trip.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplanner.trip.model.CreateTripRequest;
import com.travelplanner.trip.model.TripModels;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class TripRepository {
  private final JdbcClient jdbc;
  private final ObjectMapper json;

  TripRepository(JdbcClient jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  public record Row(
      UUID id,
      UUID owner,
      String title,
      String city,
      String cityPlaceId,
      String timezone,
      double lat,
      double lng,
      LocalDate start,
      LocalDate end,
      int travelers,
      CreateTripRequest.Budget budget,
      CreateTripRequest.Preferences preferences,
      int version) {}

  public record DayRow(
      UUID id, int index, LocalDate date, String theme, UUID hotel, String hotelNotes) {}

  public record ItemRow(UUID dayId, TripModels.ItemInput item) {}

  public TripModels.TripList list(UUID owner, int page, int size) {
    List<TripModels.Summary> trips =
        jdbc.sql(
                """
        SELECT id, title, city, start_date, end_date, updated_at FROM trips
        WHERE owner_id = :owner AND deleted_at IS NULL
        ORDER BY updated_at DESC, id LIMIT :size OFFSET :offset
        """)
            .param("owner", owner)
            .param("size", size)
            .param("offset", (long) (page - 1) * size)
            .query(
                (rs, n) ->
                    new TripModels.Summary(
                        uuid(rs, "id"),
                        rs.getString("title"),
                        rs.getString("city"),
                        date(rs, "start_date"),
                        date(rs, "end_date"),
                        instant(rs, "updated_at")))
            .list();
    long total =
        jdbc.sql("SELECT count(*) FROM trips WHERE owner_id = :owner AND deleted_at IS NULL")
            .param("owner", owner)
            .query(Long.class)
            .single();
    return new TripModels.TripList(trips, total);
  }

  public Optional<Row> find(UUID owner, UUID trip, boolean lock) {
    return jdbc.sql(
            """
        SELECT * FROM trips WHERE owner_id = :owner AND id = :trip AND deleted_at IS NULL
        """
                + (lock ? " FOR UPDATE" : ""))
        .param("owner", owner)
        .param("trip", trip)
        .query(this::readTrip)
        .optional();
  }

  public List<DayRow> days(UUID trip) {
    return jdbc.sql(
            """
        SELECT * FROM trip_days WHERE trip_id = :trip ORDER BY day_index
        """)
        .param("trip", trip)
        .query(
            (rs, n) ->
                new DayRow(
                    uuid(rs, "id"),
                    rs.getInt("day_index"),
                    date(rs, "date"),
                    rs.getString("theme"),
                    uuid(rs, "hotel_place_id"),
                    rs.getString("hotel_notes")))
        .list();
  }

  public List<ItemRow> items(UUID trip, String currency) {
    return jdbc.sql(
            """
        SELECT * FROM itinerary_items WHERE trip_id = :trip ORDER BY sort_order, id
        """)
        .param("trip", trip)
        .query(
            (rs, n) -> {
              var amount = rs.getBigDecimal("est_cost");
              var item =
                  new TripModels.ItemInput(
                      uuid(rs, "id"),
                      rs.getString("type"),
                      uuid(rs, "place_id"),
                      rs.getString("title"),
                      time(rs, "start_time"),
                      time(rs, "end_time"),
                      amount == null ? null : new TripModels.Money(amount, currency),
                      rs.getString("transport_mode"),
                      rs.getString("notes"));
              return new ItemRow(uuid(rs, "day_id"), item);
            })
        .list();
  }

  public void updateBasics(UUID trip, CreateTripRequest data) {
    jdbc.sql(
            """
        UPDATE trips SET title = :title, start_date = :start, end_date = :end,
          traveler_count = :travelers, budget_amount = :amount, currency = :currency,
          preferences = CAST(:preferences AS jsonb), version = version + 1, updated_at = now()
        WHERE id = :trip
        """)
        .param("trip", trip)
        .param("title", data.title())
        .param("start", data.start_date())
        .param("end", data.end_date())
        .param("travelers", data.traveler_count())
        .param("amount", data.budget().amount())
        .param("currency", data.budget().currency())
        .param("preferences", json(CreateTripRequest.Preferences.copyOf(data.preferences())))
        .update();
  }

  public void resize(UUID trip, List<DayRow> previous, LocalDate start, int count) {
    if (count < previous.size()) {
      moveRemovedDaysToUnscheduled(trip, count);
      jdbc.sql("DELETE FROM trip_days WHERE trip_id = :trip AND day_index > :count")
          .param("trip", trip)
          .param("count", count)
          .update();
    }
    for (int offset = 0; offset < count; offset++) {
      LocalDate date = start.plusDays(offset);
      if (offset < previous.size()) {
        jdbc.sql("UPDATE trip_days SET date = :date, updated_at = now() WHERE id = :id")
            .param("date", date)
            .param("id", previous.get(offset).id())
            .update();
      } else {
        jdbc.sql(
                "INSERT INTO trip_days (id, trip_id, day_index, date) VALUES (:id,:trip,:index,:date)")
            .param("id", UUID.randomUUID())
            .param("trip", trip)
            .param("index", offset + 1)
            .param("date", date)
            .update();
      }
    }
  }

  private void moveRemovedDaysToUnscheduled(UUID trip, int count) {
    jdbc.sql(
            """
        WITH moved AS (
          SELECT i.id, row_number() OVER (ORDER BY d.day_index, i.sort_order, i.id)
            + (SELECT COALESCE(max(sort_order),0) FROM itinerary_items
               WHERE trip_id = :trip AND day_id IS NULL) AS position
          FROM itinerary_items i JOIN trip_days d ON i.day_id = d.id
          WHERE i.trip_id = :trip AND d.day_index > :count
        )
        UPDATE itinerary_items i SET day_id = NULL, start_time = NULL, end_time = NULL,
          sort_order = moved.position, updated_at = now()
        FROM moved WHERE i.id = moved.id
        """)
        .param("trip", trip)
        .param("count", count)
        .update();
  }

  public void delete(UUID trip) {
    jdbc.sql("UPDATE trips SET deleted_at = now(), updated_at = now() WHERE id = :trip")
        .param("trip", trip)
        .update();
  }

  public void updateDay(TripModels.DayInput day) {
    jdbc.sql(
            """
        UPDATE trip_days SET theme = :theme, hotel_place_id = :hotel, hotel_notes = :notes,
          updated_at = now() WHERE id = :id
        """)
        .param("id", day.day_id())
        .param("theme", day.theme())
        .param("hotel", day.hotel_place_id())
        .param("notes", day.hotel_notes())
        .update();
  }

  public boolean upsertItem(UUID trip, UUID day, TripModels.ItemInput item, int position) {
    return jdbc.sql(
                """
        INSERT INTO itinerary_items (id,trip_id,day_id,place_id,type,title,start_time,end_time,
          est_cost,transport_mode,notes,sort_order)
        VALUES (:id,:trip,:day,:place,:type,:title,:start,:end,:cost,:mode,:notes,:position)
        ON CONFLICT (id) DO UPDATE SET day_id = EXCLUDED.day_id, place_id = EXCLUDED.place_id,
          type = EXCLUDED.type, title = EXCLUDED.title, start_time = EXCLUDED.start_time,
          end_time = EXCLUDED.end_time, est_cost = EXCLUDED.est_cost,
          transport_mode = EXCLUDED.transport_mode, notes = EXCLUDED.notes,
          sort_order = EXCLUDED.sort_order, updated_at = now()
        WHERE itinerary_items.trip_id = EXCLUDED.trip_id
        """)
            .param("id", item.item_id())
            .param("trip", trip)
            .param("day", day)
            .param("place", item.place_id())
            .param("type", item.type())
            .param("title", item.title())
            .param("start", localTime(item.start_time()))
            .param("end", localTime(item.end_time()))
            .param("cost", item.est_cost() == null ? null : item.est_cost().amount())
            .param("mode", item.transport_mode())
            .param("notes", item.notes())
            .param("position", position)
            .update()
        == 1;
  }

  public void removeOmittedItems(UUID trip, Set<UUID> retained) {
    var sql =
        jdbc.sql(
                "DELETE FROM itinerary_items WHERE trip_id = :trip"
                    + (retained.isEmpty() ? "" : " AND id NOT IN (:retained)"))
            .param("trip", trip);
    if (!retained.isEmpty()) {
      sql.param("retained", retained);
    }
    sql.update();
  }

  public TripModels.SaveResponse incrementVersion(UUID trip) {
    return jdbc.sql(
            """
        UPDATE trips SET version = version + 1, updated_at = now()
        WHERE id = :trip RETURNING version, updated_at
        """)
        .param("trip", trip)
        .query(
            (rs, n) ->
                new TripModels.SaveResponse(trip, rs.getInt("version"), instant(rs, "updated_at")))
        .single();
  }

  public void snapshot(UUID trip, int version, UUID owner, String source, JsonNode snapshot) {
    jdbc.sql(
            """
        INSERT INTO trip_versions (trip_id,version_no,source,snapshot,created_by)
        VALUES (:trip,:version,:source,CAST(:snapshot AS jsonb),:owner)
        """)
        .param("trip", trip)
        .param("version", version)
        .param("source", source)
        .param("snapshot", json(snapshot))
        .param("owner", owner)
        .update();
  }

  String json(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException error) {
      throw new DataRetrievalFailureException("Unable to encode itinerary data.", error);
    }
  }

  <T> T fromJson(String value, Class<T> type) {
    try {
      return json.readValue(value, type);
    } catch (JsonProcessingException error) {
      throw new DataRetrievalFailureException("Unable to decode itinerary data.", error);
    }
  }

  private Row readTrip(ResultSet rs, int n) throws SQLException {
    return new Row(
        uuid(rs, "id"),
        uuid(rs, "owner_id"),
        rs.getString("title"),
        rs.getString("city"),
        rs.getString("city_place_id"),
        rs.getString("timezone"),
        rs.getDouble("city_lat"),
        rs.getDouble("city_lng"),
        date(rs, "start_date"),
        date(rs, "end_date"),
        rs.getInt("traveler_count"),
        new CreateTripRequest.Budget(rs.getBigDecimal("budget_amount"), rs.getString("currency")),
        fromJson(rs.getString("preferences"), CreateTripRequest.Preferences.class),
        rs.getInt("version"));
  }

  static UUID uuid(ResultSet rs, String field) throws SQLException {
    return rs.getObject(field, UUID.class);
  }

  private static LocalDate date(ResultSet rs, String field) throws SQLException {
    return rs.getObject(field, LocalDate.class);
  }

  static Instant instant(ResultSet rs, String field) throws SQLException {
    OffsetDateTime value = rs.getObject(field, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }

  private static String time(ResultSet rs, String field) throws SQLException {
    LocalTime value = rs.getObject(field, LocalTime.class);
    return value == null ? null : value.toString();
  }

  private static LocalTime localTime(String value) {
    return value == null ? null : LocalTime.parse(value);
  }
}
