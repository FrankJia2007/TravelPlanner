package com.travelplanner.trip.repository;

import com.travelplanner.trip.model.NewTrip;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trips")
public class TripEntity {
  @Id private UUID id;

  @Column(name = "owner_id", nullable = false)
  private UUID ownerId;

  @Column(nullable = false, length = 100)
  private String title;

  @Column(nullable = false)
  private String city;

  @Column(name = "city_place_id", nullable = false)
  private String cityPlaceId;

  @Column(name = "city_lat", nullable = false)
  private double cityLat;

  @Column(name = "city_lng", nullable = false)
  private double cityLng;

  @Column(nullable = false)
  private String timezone;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "end_date", nullable = false)
  private LocalDate endDate;

  @Column(name = "traveler_count", nullable = false)
  private short travelerCount;

  @Column(name = "budget_amount")
  private BigDecimal budgetAmount;

  @Column(nullable = false, columnDefinition = "char(3)")
  private String currency;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private Map<String, Object> preferences;

  @Column(nullable = false)
  private int version;

  protected TripEntity() {}

  TripEntity(NewTrip trip, Map<String, Object> preferences) {
    this.id = trip.id();
    this.ownerId = trip.ownerId();
    this.title = trip.title();
    this.city = trip.city().name();
    this.cityPlaceId = trip.cityPlaceId();
    this.cityLat = trip.city().latitude();
    this.cityLng = trip.city().longitude();
    this.timezone = trip.city().timezone();
    this.startDate = trip.startDate();
    this.endDate = trip.endDate();
    this.travelerCount = (short) trip.travelerCount();
    this.budgetAmount = trip.budget().amount();
    this.currency = trip.budget().currency();
    this.preferences = preferences;
    this.version = trip.version();
  }
}
