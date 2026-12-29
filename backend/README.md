# Travel Planner backend

This README covers Group 2's P0 trip, place, and AI job endpoints. See
[OpenAPI](../openapi.yaml) for request fields, response schemas, and error codes.

## Run the tests

Run from `backend/` with Java 21 and Docker running.

```sh
./mvnw verify
```

The full backend suite passed 62 tests. Group 2's tests use a PostgreSQL
container, test user IDs, and mocked Google responses. The
[AI integration test](src/test/java/com/travelplanner/trip/TripP0ApiTest.java#L253)
loads Group 3's `AiWorkflowService` with `FakeLlmClient`. It checks that generation
saves activities and that a chat preview leaves the saved itinerary intact.

## Implemented endpoints

All paths below use the `/api/v1` prefix.

| Method and path | Behavior |
| --- | --- |
| `POST /trips` | Resolve the city from `city_place_id` and create an empty trip with one day per date, inclusive. |
| `GET /trips` | List the signed-in user's trips with pagination. |
| `GET /trips/{tripId}` | Return the trip, version, days, activities, unscheduled items, and latest generation status. |
| `PATCH /trips/{tripId}` | Update trip details. Move activities from removed dates to the unscheduled list. |
| `DELETE /trips/{tripId}` | Cancel active AI jobs and soft-delete the trip. |
| `PUT /trips/{tripId}/itinerary` | Save the edited itinerary and unscheduled items, increment the version, and store a snapshot. |
| `GET /places/search` | Return Google Places Text Search results. |
| `POST /places` | Register a Google or custom place. Reuse an existing Google place record when its ID matches. |
| `POST /trips/{tripId}/ai/generate` | Queue initial generation for an empty trip and save the generated itinerary on success. |
| `POST /trips/{tripId}/ai/chat` | Queue an AI reply with an optional itinerary preview. Save accepted edits through the itinerary endpoint. |
| `GET /ai-jobs/{jobId}` | Return the signed-in user's job status, result, or error code. |

`PATCH` and `PUT` require the current version. They return `VERSION_CONFLICT`
for stale versions and `JOB_IN_PROGRESS` while an AI job is active. The
generation and chat endpoints return a job ID for the frontend to poll.

## Code layout

The [trip package](src/main/java/com/travelplanner/trip/) contains the HTTP
controllers, services for business rules, and repositories for PostgreSQL.
The `client/` package calls Google Places, and `model/` and `error/` contain data
types and business errors.

Google Place Details resolves the city during creation. Text Search finds
candidate places and checks new place names returned by AI. Group 2 calls
Group 3's [AiWorkflowService](src/main/java/com/travelplanner/ai/AiWorkflowService.java)
directly within the Spring application. Group 2 then resolves place references
and saves the generated itinerary or returns a chat preview.

The [Flyway migrations](src/main/resources/db/migration/) create trip and day
tables in `V002`, and place, activity, version, and AI job tables in `V003`.
The `users` table must exist before those migrations run.

## Integration status

- **Auth and startup pending.** Group 1's `/auth/csrf`, `/auth/signup`,
  `/auth/signin`, `/auth/signout`, and `/auth/me` endpoints and the `users`
  migration are still needed. The shared Spring Boot entry point also needs to
  be added. The controllers expect a user UUID from the authenticated session.
- **Live Google Places pending.** The clients are implemented. Set
  `GOOGLE_PLACES_API_KEY` in the backend environment to verify live city
  lookup, place search, and AI place matching.
- **Live model verification pending.** The Group 3 Java integration passes with
  the fake model. The live model and Google Places have yet to be tested together.
- **Browser integration pending.** The city picker needs Places Autocomplete in
  live mode. Once the backend is available, follow the
  [frontend README](../frontend/README.md) to disable mocks and set `BACKEND_URL`.
