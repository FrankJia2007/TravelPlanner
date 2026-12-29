package com.travelplanner.trip.repository;

import com.travelplanner.trip.model.NewTrip;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "trip_days")
public class TripDayEntity {
  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "trip_id", nullable = false)
  private TripEntity trip;

  @Column(name = "day_index", nullable = false)
  private short dayIndex;

  @Column(nullable = false)
  private LocalDate date;

  protected TripDayEntity() {}

  TripDayEntity(TripEntity trip, NewTrip.Day day) {
    this.id = day.id();
    this.trip = trip;
    this.dayIndex = (short) day.index();
    this.date = day.date();
  }
}
