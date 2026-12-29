package com.travelplanner.trip;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class TripJpaWriter implements CreateTripService.TripWriter {
  private final EntityManager entityManager;
  private final ObjectMapper mapper;

  public TripJpaWriter(EntityManager entityManager, ObjectMapper mapper) {
    this.entityManager = entityManager;
    this.mapper = mapper;
  }

  @Override
  @Transactional
  public void save(NewTrip trip) {
    Map<String, Object> preferences =
        mapper.convertValue(trip.preferences(), new TypeReference<>() {});
    TripEntity travel = new TripEntity(trip, preferences);
    entityManager.persist(travel);
    for (NewTrip.Day day : trip.days()) {
      entityManager.persist(new TripDayEntity(travel, day));
    }
  }
}
