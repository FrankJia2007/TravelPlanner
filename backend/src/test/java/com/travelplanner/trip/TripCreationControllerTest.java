package com.travelplanner.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.travelplanner.trip.client.GooglePlacesCityClient;
import com.travelplanner.trip.controller.TripCreationController;
import com.travelplanner.trip.controller.TripExceptionHandler;
import com.travelplanner.trip.model.NewTrip;
import com.travelplanner.trip.model.TripCity;
import com.travelplanner.trip.service.CreateTripService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TripCreationControllerTest {
  private static final UUID OWNER = UUID.fromString("10000000-0000-4000-8000-000000000001");
  private static final TripCity TOKYO = new TripCity("Tokyo", "Asia/Tokyo", 35.6762, 139.6503);
  private static final String REQUEST =
      """
      {
        "city_place_id": "example-city",
        "start_date": "2027-03-10",
        "end_date": "2027-03-12",
        "traveler_count": 2,
        "budget": { "amount": 1200, "currency": "USD" }
      }
      """;
  private static final ObjectMapper MAPPER =
      JsonMapper.builder().addModule(new JavaTimeModule()).build();

  private final AtomicInteger lookupCount = new AtomicInteger();
  private final AtomicReference<NewTrip> written = new AtomicReference<>();
  private final MockMvc mvc =
      mvc(
          id -> {
            lookupCount.incrementAndGet();
            return Optional.of(TOKYO);
          });

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void returnsThePersistedTripWithThreeEmptyDays() throws Exception {
    signInForTest();

    mvc.perform(post("/api/v1/trips").contentType(MediaType.APPLICATION_JSON).content(REQUEST))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.trip_id").isString())
        .andExpect(jsonPath("$.owner_id").doesNotHaveJsonPath())
        .andExpect(jsonPath("$.title").value("Tokyo trip"))
        .andExpect(jsonPath("$.city").value("Tokyo"))
        .andExpect(jsonPath("$.timezone").value("Asia/Tokyo"))
        .andExpect(jsonPath("$.start_date").value("2027-03-10"))
        .andExpect(jsonPath("$.preferences").isEmpty())
        .andExpect(jsonPath("$.version").value(1))
        .andExpect(jsonPath("$.generation").value(org.hamcrest.Matchers.nullValue()))
        .andExpect(jsonPath("$.days.length()").value(3))
        .andExpect(jsonPath("$.days[0].day_index").value(1))
        .andExpect(jsonPath("$.days[0].items").isEmpty())
        .andExpect(jsonPath("$.days[2].date").value("2027-03-12"))
        .andExpect(jsonPath("$.unscheduled").isEmpty());

    assertEquals(OWNER, written.get().ownerId());
    assertEquals(LocalDate.parse("2027-03-12"), written.get().days().getLast().date());
  }

  @Test
  void invalidDatesAndFractionalCountsNeverCallGoogleOrSave() throws Exception {
    signInForTest();

    mvc.perform(
            post("/api/v1/trips")
                .contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("2027-03-12", "2027-03-09")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.error.details.end_date").isString());
    mvc.perform(
            post("/api/v1/trips")
                .contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("traveler_count\": 2", "traveler_count\": 2.5")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details.traveler_count").isString());

    assertEquals(0, lookupCount.get());
    assertNull(written.get());
  }

  @Test
  void requiresAnAuthenticatedOwner() throws Exception {
    mvc.perform(post("/api/v1/trips").contentType(MediaType.APPLICATION_JSON).content(REQUEST))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    assertEquals(0, lookupCount.get());
  }

  @Test
  void distinguishesAnUnknownCityFromAGoogleFailure() throws Exception {
    signInForTest();

    mvc(id -> Optional.empty())
        .perform(post("/api/v1/trips").contentType(MediaType.APPLICATION_JSON).content(REQUEST))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details.city_place_id").isString());
    mvc(id -> {
          throw new GooglePlacesCityClient.LookupFailed("Google timeout");
        })
        .perform(post("/api/v1/trips").contentType(MediaType.APPLICATION_JSON).content(REQUEST))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.error.code").value("UPSTREAM_ERROR"));

    assertNull(written.get());
  }

  @Test
  void readsThePlaceDetailsShapeAndRejectsIncompleteCityDetails() throws Exception {
    var result =
        MAPPER.readTree(
            """
        {
          "types": ["locality", "political"],
          "displayName": {"text": "Tokyo"},
          "location": {"latitude": 35.6762, "longitude": 139.6503},
          "timeZone": {"id": "Asia/Tokyo"}
        }
        """);

    assertEquals(TOKYO, GooglePlacesCityClient.parseCity(result).orElseThrow());
    assertFalse(
        GooglePlacesCityClient.parseCity(MAPPER.readTree("{\"types\":[\"museum\"]}")).isPresent());
    assertThrows(
        GooglePlacesCityClient.LookupFailed.class,
        () -> GooglePlacesCityClient.parseCity(MAPPER.readTree("{\"types\":[\"locality\"]}")));
  }

  private static void signInForTest() {
    // Inject the trusted principal; sign-in and CSRF are tested by the auth module.
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(OWNER, null, List.of()));
  }

  private MockMvc mvc(CreateTripService.CityLookup lookup) {
    return MockMvcBuilders.standaloneSetup(
            new TripCreationController(new CreateTripService(lookup, written::set)))
        .setControllerAdvice(new TripExceptionHandler())
        .setMessageConverters(new MappingJackson2HttpMessageConverter(MAPPER))
        .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
        .build();
  }
}
