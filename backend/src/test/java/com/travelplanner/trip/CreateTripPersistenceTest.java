package com.travelplanner.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travelplanner.trip.model.CreateTripRequest;
import com.travelplanner.trip.model.NewTrip;
import com.travelplanner.trip.model.TripCity;
import com.travelplanner.trip.repository.TripCreationRepository;
import com.travelplanner.trip.repository.TripEntity;
import com.travelplanner.trip.service.CreateTripService;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DataJpaTest(
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.show-sql=false"
    })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = CreateTripPersistenceTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CreateTripPersistenceTest {
  @Container
  private static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine");

  private static final UUID OWNER = UUID.fromString("10000000-0000-4000-8000-000000000001");
  private static final LocalDate START = LocalDate.of(2027, 3, 10);
  private static final CreateTripRequest.Budget BUDGET =
      new CreateTripRequest.Budget(new BigDecimal("1200.125"), "USD");
  private static final TripCity CITY = new TripCity("Tokyo", "Asia/Tokyo", 35.6762, 139.6503);

  @Autowired private TripCreationRepository writer;
  @Autowired private JdbcTemplate jdbc;

  @DynamicPropertySource
  static void connection(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  @BeforeAll
  static void applyTripMigration(@Autowired DataSource dataSource) throws Exception {
    JdbcTemplate jdbc = new JdbcTemplate(dataSource);
    // This disposable database supplies only the part of Group 1's schema that trips references.
    jdbc.execute("CREATE TABLE users (id UUID PRIMARY KEY)");
    jdbc.update("INSERT INTO users (id) VALUES (?)", OWNER);
    try (Connection connection = dataSource.getConnection()) {
      ScriptUtils.executeSqlScript(
          connection, new ClassPathResource("db/migration/V002__create_trips_and_trip_days.sql"));
    }
  }

  @Test
  void savesAnOwnedTripAndEachDateInPostgres() {
    var service = new CreateTripService(ignored -> Optional.of(CITY), writer);
    var trip =
        service.create(
            OWNER,
            new CreateTripRequest(
                "example-city",
                null,
                START,
                START.plusDays(2),
                2,
                BUDGET,
                new CreateTripRequest.Preferences(
                    null, null, List.of("culture"), "relaxed", null)));

    assertEquals(
        OWNER,
        jdbc.queryForObject("SELECT owner_id FROM trips WHERE id = ?", UUID.class, trip.id()));
    assertEquals(
        BUDGET.amount(),
        jdbc.queryForObject(
            "SELECT budget_amount FROM trips WHERE id = ?", BigDecimal.class, trip.id()));
    assertEquals(
        "culture",
        jdbc.queryForObject(
            "SELECT preferences->'styles'->>0 FROM trips WHERE id = ?", String.class, trip.id()));
    assertEquals(
        List.of(
            Date.valueOf(START), Date.valueOf(START.plusDays(1)), Date.valueOf(START.plusDays(2))),
        jdbc.queryForList(
            "SELECT date FROM trip_days WHERE trip_id = ? ORDER BY day_index",
            Date.class,
            trip.id()));
  }

  @Test
  void rollsBackTheTripIfAnyDayFailsToSave() {
    UUID tripId = UUID.randomUUID();
    var trip =
        new NewTrip(
            tripId,
            OWNER,
            "Tokyo trip",
            "example-city",
            CITY,
            START,
            START.plusDays(1),
            2,
            BUDGET,
            CreateTripRequest.Preferences.copyOf(null),
            1,
            List.of(
                new NewTrip.Day(UUID.randomUUID(), 1, START),
                new NewTrip.Day(UUID.randomUUID(), 1, START.plusDays(1))));

    assertThrows(DataIntegrityViolationException.class, () -> writer.save(trip));
    assertEquals(
        0L, jdbc.queryForObject("SELECT count(*) FROM trips WHERE id = ?", Long.class, tripId));
    assertEquals(
        0L,
        jdbc.queryForObject(
            "SELECT count(*) FROM trip_days WHERE trip_id = ?", Long.class, tripId));
  }

  @Configuration(proxyBeanMethods = false)
  @AutoConfigurationPackage
  @EntityScan(basePackageClasses = TripEntity.class)
  @Import(TripCreationRepository.class)
  static class Config {
    @Bean
    ObjectMapper objectMapper() {
      return new ObjectMapper();
    }
  }
}
