package com.travelplanner.trip.repository;

import com.travelplanner.trip.model.TripModels;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PlaceRepository {
  private final JdbcClient jdbc;

  PlaceRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  Optional<TripModels.Place> google(String id) {
    return jdbc.sql("SELECT * FROM places WHERE google_place_id = :id")
        .param("id", id)
        .query(PlaceRepository::map)
        .optional();
  }

  public Map<UUID, TripModels.Place> visible(UUID owner, Set<UUID> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    return jdbc
        .sql(
            """
        SELECT * FROM places WHERE id IN (:ids) AND (google_place_id IS NOT NULL OR created_by = :owner)
        """)
        .param("ids", ids)
        .param("owner", owner)
        .query(PlaceRepository::map)
        .list()
        .stream()
        .collect(Collectors.toMap(TripModels.Place::place_id, Function.identity()));
  }

  public TripModels.PlaceRegistration register(
      UUID owner, TripModels.AddPlace input, String category, boolean resolved) {
    boolean google = "google".equals(input.source());
    Optional<TripModels.Place> place =
        jdbc.sql(
                """
        INSERT INTO places (id,google_place_id,name,category,address,city,lat,lng,resolved,created_by)
        VALUES (:id,:google,:name,:category,:address,:city,:lat,:lng,:resolved,:owner)
        ON CONFLICT (google_place_id) DO NOTHING RETURNING *
        """)
            .param("id", UUID.randomUUID())
            .param("google", google ? input.google_place_id() : null)
            .param("name", input.name())
            .param("category", category)
            .param("address", input.address())
            .param("city", input.city())
            .param("lat", input.lat())
            .param("lng", input.lng())
            .param("resolved", resolved)
            .param("owner", google ? null : owner)
            .query(PlaceRepository::map)
            .optional();
    if (place.isPresent()) {
      return new TripModels.PlaceRegistration(place.get(), true);
    }
    return new TripModels.PlaceRegistration(google(input.google_place_id()).orElseThrow(), false);
  }

  private static TripModels.Place map(ResultSet rs, int row) throws SQLException {
    return new TripModels.Place(
        TripRepository.uuid(rs, "id"),
        rs.getString("google_place_id"),
        rs.getString("name"),
        rs.getString("category"),
        rs.getString("address"),
        rs.getObject("lat", Double.class),
        rs.getObject("lng", Double.class),
        List.of((String[]) rs.getArray("tags").getArray()),
        rs.getBoolean("resolved"));
  }
}
