package com.travelplanner.trip.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplanner.trip.model.NewTrip;
import com.travelplanner.trip.service.CreateTripService;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class TripCreationRepository implements CreateTripService.TripWriter {
  private final EntityManager entityManager;
  private final ObjectMapper mapper;

  public TripCreationRepository(EntityManager entityManager, ObjectMapper mapper) {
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
