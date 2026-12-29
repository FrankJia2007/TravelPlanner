package com.travelplanner.trip;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.travelplanner.ai.AiWorkflowService;
import com.travelplanner.trip.client.GooglePlacesSearchClient;
import com.travelplanner.trip.controller.PlaceController;
import com.travelplanner.trip.controller.TripAiController;
import com.travelplanner.trip.controller.TripCreationController;
import com.travelplanner.trip.controller.TripExceptionHandler;
import com.travelplanner.trip.controller.TripManagementController;
import com.travelplanner.trip.model.TripCity;
import com.travelplanner.trip.model.TripModels;
import com.travelplanner.trip.repository.AiJobRepository;
import com.travelplanner.trip.repository.PlaceRepository;
import com.travelplanner.trip.repository.TripCreationRepository;
import com.travelplanner.trip.repository.TripEntity;
import com.travelplanner.trip.repository.TripRepository;
import com.travelplanner.trip.service.AiTripPlanningService;
import com.travelplanner.trip.service.CreateTripService;
import com.travelplanner.trip.service.PlaceService;
import com.travelplanner.trip.service.TripAiService;
import com.travelplanner.trip.service.TripManagementService;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(
    classes = TripP0ApiTest.TestBackend.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.open-in-view=false"
    })
@AutoConfigureMockMvc(addFilters = false)
class TripP0ApiTest {
  @Container
  private static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:16-alpine");

  private static final String TRIPS = "/api/v1/trips";
  private static final String CREATE =
      """
      {"city_place_id":"sample","start_date":"2027-03-10","end_date":"2027-03-11",
       "traveler_count":2,"budget":{"amount":1200,"currency":"USD"}}
      """;

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate jdbc;
  @MockitoBean private GooglePlacesSearchClient google;
  private UUID owner;

  @DynamicPropertySource
  static void db(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
  }

  @BeforeAll
  static void migrate(@Autowired DataSource dataSource) {
    new JdbcTemplate(dataSource).execute("CREATE TABLE users (id UUID PRIMARY KEY)");
    Flyway.configure()
        .dataSource(dataSource)
        .baselineOnMigrate(true)
        .baselineVersion("1")
        .load()
        .migrate();
  }

  @BeforeEach
  void signIn() {
    owner = createUser();
    signedInAs(owner);
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void createsReadsListsAndSoftDeletesAnOwnedTrip() throws Exception {
    var trip = createTrip();
    String path = TRIPS + "/" + trip.path("trip_id").asText();
    mvc.perform(get(TRIPS).param("page", "1").param("size", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.trips[0].trip_id").value(trip.path("trip_id").asText()));
    mvc.perform(get(path))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.days.length()").value(2));
    signedInAs(createUser());
    mvc.perform(get(path))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error.code").value("TRIP_NOT_FOUND"));
    mvc.perform(delete(path)).andExpect(status().isNotFound());
    signedInAs(owner);
    mvc.perform(delete(path)).andExpect(status().isNoContent());
    mvc.perform(get(path)).andExpect(status().isNotFound());
    mvc.perform(get(TRIPS)).andExpect(jsonPath("$.total").value(0));
    assertEquals(
        1L,
        jdbc.queryForObject(
            "SELECT count(*) FROM trips WHERE owner_id = ? AND deleted_at IS NOT NULL",
            Long.class,
            owner));
  }

  @Test
  void savesActivitiesRejectsStaleVersionAndMovesItemsWhenShortened() throws Exception {
    var trip = createTrip();
    String path = TRIPS + "/" + trip.path("trip_id").asText();
    UUID item = UUID.randomUUID();
    ObjectNode itinerary = emptyItinerary(trip);
    addActivity(itinerary, 1, item);
    itinerary.put("version", 1);
    send(put(path + "/itinerary"), itinerary.toString())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(2));
    send(put(path + "/itinerary"), itinerary.toString())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"))
        .andExpect(jsonPath("$.error.details.current_version").value(2));
    send(
            patch(path),
            """
        {"version":2,"end_date":"2027-03-10","budget":{"amount":100,"currency":"JPY"}}
        """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    send(
            patch(path),
            """
        {"version":2,"end_date":"2027-03-10"}
        """)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(3))
        .andExpect(jsonPath("$.days.length()").value(1))
        .andExpect(jsonPath("$.unscheduled[0].item_id").value(item.toString()))
        .andExpect(
            jsonPath("$.unscheduled[0].start_time").value(org.hamcrest.Matchers.nullValue()));
    assertEquals(
        List.of("manual_save", "edit_basics"),
        jdbc.queryForList(
            "SELECT source FROM trip_versions WHERE trip_id = ? ORDER BY version_no",
            String.class,
            UUID.fromString(trip.path("trip_id").asText())));
  }

  @Test
  void searchesAndRegistersPlacesAndRejectsOtherUsersCustomPlaces() throws Exception {
    when(google.search(eq("Senso-ji"), eq("Tokyo"), eq(5), any(Duration.class)))
        .thenReturn(
            List.of(
                new TripModels.PlaceSearchResult(
                    "google",
                    "temple",
                    "Senso-ji",
                    null,
                    "Tokyo",
                    35.71,
                    139.79,
                    List.of("tourist_attraction"),
                    "attraction")));
    mvc.perform(
            get("/api/v1/places/search")
                .param("query", "Senso-ji")
                .param("city", "Tokyo")
                .param("limit", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.places[0].google_place_id").value("temple"))
        .andExpect(jsonPath("$.places[0].place_id").doesNotHaveJsonPath());
    assertEquals(
        0L,
        jdbc.queryForObject(
            "SELECT count(*) FROM places WHERE google_place_id = 'temple'", Long.class));
    String googlePlace =
        """
        {"source":"google","google_place_id":"temple","name":"Senso-ji","lat":35.71,"lng":139.79,
         "types":["tourist_attraction"]}
        """;
    JsonNode registered =
        read(send(post("/api/v1/places"), googlePlace).andExpect(status().isCreated()));
    send(post("/api/v1/places"), googlePlace)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.place_id").value(registered.path("place_id").asText()));
    var custom =
        read(
            send(
                    post("/api/v1/places"),
                    """
        {"source":"custom","name":"Meeting point","lat":35.71,"lng":139.79,"city":"Tokyo"}
        """)
                .andExpect(status().isCreated()));
    signedInAs(createUser());
    var trip = createTrip();
    var itinerary = emptyItinerary(trip).put("version", 1);
    var item = ((ObjectNode) itinerary.path("days").get(0)).withArray("items").addObject();
    item.put("item_id", UUID.randomUUID().toString())
        .put("type", "attraction")
        .put("place_id", custom.path("place_id").asText());
    send(put(TRIPS + "/" + trip.path("trip_id").asText() + "/itinerary"), itinerary.toString())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
  }

  @Test
  void generatesAndPollsThenReturnsAChatPreviewWithoutSavingIt() throws Exception {
    var trip = createTrip();
    String path = TRIPS + "/" + trip.path("trip_id").asText();
    var accepted = read(mvc.perform(post(path + "/ai/generate")).andExpect(status().isAccepted()));
    String job = accepted.path("job_id").asText();
    awaitJob(job).andExpect(jsonPath("$.result.version").value(2));
    var saved = read(mvc.perform(get(path)).andExpect(status().isOk()));
    assertEquals(1, saved.path("days").get(0).path("items").size());
    mvc.perform(post(path + "/ai/generate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("TRIP_NOT_EMPTY"));
    var input = emptyItinerary(saved);
    for (int i = 0; i < saved.path("days").size(); i++) {
      var target = ((ObjectNode) input.path("days").get(i)).withArray("items");
      for (JsonNode activity : saved.path("days").get(i).path("items")) {
        target
            .addObject()
            .put("item_id", activity.path("item_id").asText())
            .put("type", activity.path("type").asText())
            .put("title", activity.path("title").asText());
      }
    }
    ObjectNode chat = json.createObjectNode();
    chat.putArray("messages").addObject().put("role", "user").put("content", "把第一项移到第二天");
    chat.set("itinerary", input);
    var chatJob =
        read(send(post(path + "/ai/chat"), chat.toString()).andExpect(status().isAccepted()));
    String chatId = chatJob.path("job_id").asText();
    awaitJob(chatId)
        .andExpect(jsonPath("$.result.proposed_itinerary.days[0].items.length()").value(0))
        .andExpect(jsonPath("$.result.proposed_itinerary.days[1].items.length()").value(2));
    mvc.perform(get(path))
        .andExpect(jsonPath("$.version").value(2))
        .andExpect(jsonPath("$.days[0].items.length()").value(1));
    signedInAs(createUser());
    mvc.perform(get("/api/v1/ai-jobs/" + chatId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error.code").value("JOB_NOT_FOUND"));
  }

  @Test
  void rejectsWritesDuringAnActiveJobAndExpiresStaleJobs() throws Exception {
    var trip = createTrip();
    UUID id = UUID.fromString(trip.path("trip_id").asText());
    UUID job = UUID.randomUUID();
    String path = TRIPS + "/" + id;
    String update = json.createObjectNode().put("version", 1).put("title", "Changed").toString();
    jdbc.update(
        "INSERT INTO ai_jobs (id,trip_id,type,status) VALUES (?,?,'generate','pending')", job, id);
    send(patch(path), update)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("JOB_IN_PROGRESS"));
    jdbc.update("UPDATE ai_jobs SET created_at = now()-interval '121 seconds' WHERE id = ?", job);
    mvc.perform(get("/api/v1/ai-jobs/" + job))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("failed"))
        .andExpect(jsonPath("$.error_code").value("AI_TIMEOUT"));
    send(patch(path), update)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Changed"));
  }

  private ResultActions awaitJob(String id) throws Exception {
    String path = "/api/v1/ai-jobs/" + id;
    // MockMvc uses the authentication from the polling thread.
    await()
        .pollInSameThread()
        .atMost(Duration.ofSeconds(12))
        .until(
            () -> {
              String state =
                  read(mvc.perform(get(path)).andExpect(status().isOk())).path("status").asText();
              return "succeeded".equals(state) || "failed".equals(state);
            });
    return mvc.perform(get(path))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("succeeded"));
  }

  private void addActivity(ObjectNode itinerary, int day, UUID id) {
    ((ObjectNode) itinerary.path("days").get(day))
        .withArray("items")
        .addObject()
        .put("item_id", id.toString())
        .put("type", "custom")
        .put("title", "Walk")
        .put("start_time", "09:00")
        .put("end_time", "09:30")
        .putObject("est_cost")
        .put("amount", 10)
        .put("currency", "USD");
  }

  private ObjectNode emptyItinerary(JsonNode trip) {
    ObjectNode input = json.createObjectNode();
    var days = input.putArray("days");
    trip.path("days")
        .forEach(
            day -> days.addObject().put("day_id", day.path("day_id").asText()).putArray("items"));
    input.putArray("unscheduled");
    return input;
  }

  private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
    return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private JsonNode createTrip() throws Exception {
    return read(send(post(TRIPS), CREATE).andExpect(status().isCreated()));
  }

  private JsonNode read(ResultActions response) throws Exception {
    return json.readTree(response.andReturn().getResponse().getContentAsByteArray());
  }

  private UUID createUser() {
    UUID id = UUID.randomUUID();
    jdbc.update("INSERT INTO users (id) VALUES (?)", id);
    return id;
  }

  private static void signedInAs(UUID id) {
    SecurityContextHolder.getContext()
        .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(id, null, List.of()));
  }

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  @EntityScan(basePackageClasses = TripEntity.class)
  @ComponentScan(basePackageClasses = AiWorkflowService.class)
  @Import({
    TripCreationController.class,
    TripManagementController.class,
    PlaceController.class,
    TripAiController.class,
    TripExceptionHandler.class,
    CreateTripService.class,
    TripCreationRepository.class,
    TripRepository.class,
    PlaceRepository.class,
    PlaceService.class,
    GooglePlacesSearchClient.class,
    TripManagementService.class,
    AiJobRepository.class,
    TripAiService.class,
    AiTripPlanningService.class
  })
  static class TestBackend {
    @Bean
    CreateTripService.CityLookup cityLookup() {
      return id -> Optional.of(new TripCity("Tokyo", "Asia/Tokyo", 35.6762, 139.6503));
    }
  }
}
