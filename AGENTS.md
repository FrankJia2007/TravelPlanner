# AGENTS.md — Travel Planner (202609 Team 1)

This file is for every team member's coding agent (Codex, Claude Code, etc.). Read all of it before starting any task. When you work inside `frontend/` or `backend/`, also read the `AGENTS.md` in that directory. If they conflict, the deeper file wins, but **it may never break the global rules in section 4**.

> Claude Code users: the root `CLAUDE.md` contains a single line, `@AGENTS.md`. This file is the source of truth; do not add separate rules to `CLAUDE.md`.

---

## 1. What we are building

A user enters a city, dates, number of travelers, budget and preferences. The system generates a day-by-day itinerary with AI and shows it on a map. The user can edit it by hand or adjust it by chatting with the AI, then save it.

- **Scope**: P0 and P1 from the Nov. 29 feature plan.
- **Out of scope**: Social (P2: reviews, sharing, posts), multi-user collaboration (P3), hotel recommendations, version-history UI (P2). Do not implement or scaffold code for these.
- **Final Review**: Monday, 2027-01-11.

## 2. Repository layout and ownership

```
/
├── AGENTS.md / CLAUDE.md
├── docker-compose.yml          Local dev: PostgreSQL 16 + backend
├── docs/
│   └── contracts/
│       └── openapi.yaml        Frontend <-> backend HTTP contract (single source of truth)
├── frontend/                   Next.js — frontend team (Yuan Jianqing, Ruchen Ye, Qianjia Liu, Xiaoyu Jia)
│   └── src/features/{auth,trip-form,itinerary,map,ai-chat}/
└── backend/                    Spring Boot
    └── src/main/java/com/travelplanner/
        ├── TravelPlannerApplication.java   Shared
        ├── auth/      Group 1 — user management (Frank Zhao)
        ├── trip/      Group 2 — trips, places, AI jobs (Kelly Han, Yun Zeng, Karoline, Yuyang Lu)
        ├── ai/        Group 3 — AI planning (Devin Chen, Ziting Xiong, Tianhao Zhang, Xiyan Hou)
        └── common/    Shared: error format, global config, security config
```

**Ownership rules**
- Only change directories owned by your user's group. If you need to change another group's directory, `common/`, root-level config or `docs/contracts/`, **stop and tell your user** what you want to change and why, so they can confirm with the owner.
- If you don't know which group your user belongs to, ask.

## 3. Contracts: the single source of truth

| Content | Location | Owner |
|---|---|---|
| Frontend <-> backend HTTP API | `docs/contracts/openapi.yaml` | Group 2 (`/auth/*`: Group 1) |
| Group 2 <-> Group 3 Java interface `AiWorkflowService` | `docs/contracts/ai-workflow.md` (TODO: move from section 4.5 of the Group 2 design doc) | Group 2 + Group 3 |
| Database schema | `backend/src/main/resources/db/migration/` (Flyway) | Group that owns each table |

- Read the relevant contract before writing code. Copy field names, types, error codes and status codes **exactly** from the contract. Do not rename, add or drop fields.
- **Never change a contract just to make your code work.** If a contract is missing something or contradicts itself, stop, explain the problem to your user, and suggest adding it to the open-questions list.
- Operations marked `x-status: draft` are not yet confirmed. You may implement the draft, but leave a `TODO(contract): ...` in the code.
- The design docs in Google Docs are discussion records. Where they differ from the contracts in this repo, the repo wins.

## 4. Global rules (all code must follow these)

**Data formats**
- JSON fields are always snake_case. There is no camelCase conversion layer on either side (frontend TS types use snake_case too).
- IDs are UUID strings; dates are `YYYY-MM-DD`; timestamps are ISO 8601 UTC.
- Item times are local times in the trip city, `HH:mm`. An `end_time` earlier than `start_time` means the next day; it may not equal `start_time`.
- Money is always `{"amount": number, "currency": "ISO 4217"}`. A trip uses only its own currency.
- **`budget` and `est_cost` are both totals for all travelers**, excluding hotels and round-trip flights. To compute spending, sum `est_cost` directly. **Do not multiply by `traveler_count`.**

**Errors**
- Every error body is `{"error": {"code", "message", "details"}}`. `code` must be one of the values in `ErrorCode` / `AiErrorCode` in `openapi.yaml`. Need a new code? Change the contract first.
- For 400 `VALIDATION_ERROR`, `details` is a flat object of field path -> message, e.g. `{"days[0].items[2].end_time": "..."}`.
- Accessing another user's trip returns **404 `TRIP_NOT_FOUND`**, never 403.

**Concurrency and data**
- Writes that change a trip (PUT itinerary, PATCH trip) carry `version`. On mismatch, return 409 `VERSION_CONFLICT` and write nothing.
- While an AI job is running, PUT itinerary and PATCH trip return 409 `JOB_IN_PROGRESS`.
- Trips are soft-deleted (`deleted_at`). Places are shared data and are never deleted with a trip.
- A trip can be created empty. `/ai/generate` is an optional follow-up and only works on an empty trip.

**AI**
- **Only the backend calls the LLM.** The frontend never calls any LLM and never holds an LLM key.
- The AI never returns, recommends or changes hotels. In chat it may use hotel locations to plan routes.
- Time limits: an AI job has 120 seconds in total. Group 3's `AiWorkflowService` call must return within 90 seconds, leaving 30 seconds for place matching.
- The LLM provider is **not decided yet**. Group 3 wraps model calls behind an `LlmClient` interface in `ai/` and provides a `FakeLlmClient` that returns fixed, valid JSON. Local development and tests use the fake by default. Do not import any LLM SDK outside `LlmClient` implementations.

**Authentication and security**
- Authentication uses a **cookie session** (Spring Session JDBC; cookie is HttpOnly / Secure / SameSite=Lax), **not JWT**. The frontend never stores credentials in localStorage or sessionStorage.
- The frontend only calls same-origin `/api/v1/*`; Next.js rewrites forward these to the backend. The backend does not enable CORS.
- Every POST / PUT / PATCH / DELETE must send the `X-XSRF-TOKEN` header (value from the `XSRF-TOKEN` cookie). Do not disable CSRF for convenience.
- There are two Google keys: the browser key `NEXT_PUBLIC_GOOGLE_MAPS_API_KEY` (HTTP-referrer restricted; Maps JS, Places Autocomplete and Routes only), and the server key `GOOGLE_PLACES_API_KEY` (backend only; Text Search and Place Details).
- All keys, passwords and connection strings go in environment variables. Commit only `.env.example`; **never commit `.env*`**. Never log keys, cookies, passwords or full user input.

## 5. Tech stack (locked)

Do not add frameworks or libraries outside this table. If you really need a new dependency, **stop and ask your user first**, with the reason and alternatives.

| Layer | Choice |
|---|---|
| Frontend framework | Next.js 16 (App Router) + React + TypeScript (strict) |
| Frontend package manager | pnpm (do not install with npm or yarn, and do not commit other lock files) |
| Styling / components | Tailwind CSS + shadcn/ui; use design tokens only for colors, spacing and radii — no hard-coded values |
| Server data | TanStack Query (requests, caching, polling) |
| Editing state | Zustand (trip editor store) |
| Forms | react-hook-form + zod |
| Maps | @vis.gl/react-google-maps; drag-and-drop sorting (P1) with dnd-kit |
| API types | Generated from `openapi.yaml` with openapi-typescript; never edit generated files by hand |
| Mocks / tests | MSW; Vitest + Testing Library; Playwright (main-flow E2E only) |
| Backend | Java 21 + Spring Boot 3.5.x + Maven (use `./mvnw`); version is locked, do not upgrade to 4.x |
| Database | PostgreSQL 16 + Spring Data JPA + Flyway |
| Auth | Spring Security 6 + Spring Session JDBC |
| Backend tests | JUnit 5 + Spring Boot Test + Testcontainers (PostgreSQL) |
| Formatting | Frontend: ESLint + Prettier; backend: Spotless |

**Not allowed**: axios (wrap fetch instead), Redux / MobX, styled-components / CSS-in-JS, Moment.js, Gradle, Lombok, H2 (tests always use Testcontainers), hand-rolled JWT auth, calling an LLM from the frontend.

**Spring Boot version**: this project is locked to Spring Boot 3.5.x (Spring Framework 6.2, Spring Security 6, Jackson 2). Do not bump the parent version and do not copy Boot 4 patterns (e.g. `tools.jackson.*` package names). Configure Spring Security only in the lambda style (`http.authorizeHttpRequests(auth -> ...)`); do not use the deprecated `.and()` chaining or `WebSecurityConfigurerAdapter`. In tests, mock beans with `@MockitoBean`, not the deprecated `@MockBean`.

## 6. How to work

1. **Read before writing**: read this file, the `AGENTS.md` of the subdirectory and the relevant contracts, then look at how existing code does it and follow that.
2. **Small steps**: do one thing per change. Do not refactor unrelated code, rename things in bulk or reformat other people's files.
3. **Don't guess**: if a behavior is not covered by the contracts, the design or existing code, do not invent it. Leave `TODO(<group>): <question>` (group is `fe` / `auth` / `trip` / `ai`) and tell your user in your reply.
4. **Don't fake completion**: do not delete, skip or weaken tests to make them pass; do not catch and silently swallow exceptions; do not replace real calls with hard-coded returns (fakes are fine only in clearly named Fake classes).
5. **Check your work**: run the checks in section 8 and report the results to your user.

## 7. Git and contribution records

This project follows a no-free-riders rule: contributions are judged from Git history, so every commit must be traceable to a person.

- `main` is protected; changes land only through PRs (squash merge).
- Branch name: `<area>/<github-username>/<short-topic>`, where area is `fe` / `auth` / `trip` / `ai` / `docs` / `infra`. Example: `trip/JiaenHan/save-itinerary`.
- Commits follow Conventional Commits with the area as scope: `feat(trip): validate item end_time`, `fix(fe): keep draft on 409`.
- The commit author must be your user's own Git identity. Do not change user.name / user.email in `git config`.
- **Unless your user explicitly asks, do not push, open or merge PRs, force push, or touch `main`.**
- The PR description states: the feature and priority (e.g. "Save itinerary, P0"), what changed, how it was tested, and whether a contract is affected.
- Review: at least one approval from your own group. PRs that change `docs/contracts/` get the `contract` label and also need a review from the other side (frontend <-> Group 2; `/auth` <-> Group 1; AI interface <-> Group 3).

## 8. Checks before committing

If you changed only one side, run that side's checks. If you changed a contract, run both.

```bash
# Frontend
pnpm -C frontend gen:api        # regenerate types after openapi.yaml changes
pnpm -C frontend lint
pnpm -C frontend typecheck
pnpm -C frontend test

# Backend
./backend/mvnw -f backend/pom.xml spotless:apply
./backend/mvnw -f backend/pom.xml verify   # compile + unit tests + Testcontainers integration tests
```

If a check fails, fix the actual problem. Do not get around it by disabling lint rules or adding `@ts-ignore` / `eslint-disable` / `@Disabled`. If one is truly needed, ask your user first.

## 9. Open decisions

When you hit any of these, do not decide on your own: leave a TODO and tell your user.

- [ ] LLM provider and model (Group 3) — use only `FakeLlmClient` until then
- [ ] `/auth/*` details (Group 1 to confirm the draft in `openapi.yaml`)
- [ ] `docs/contracts/ai-workflow.md` (move from section 4.5 of the Group 2 design doc and update it for "est_cost is a total")
- [ ] Deployment platform
- [ ] `frontend/AGENTS.md`, `backend/AGENTS.md`
