# Travel Planner frontend

Read [the root rules](../AGENTS.md) and the relevant operations in
[OpenAPI](../openapi.yaml) before editing. The contract currently lives at
the repository root. Follow it wherever the design document differs.
Keep frontend changes under `frontend/`. Use pnpm and the locked stack in
root section 5. Preserve the existing `src/app/globals.css` during setup.

## Routes and component ownership

Use Next.js 16 App Router and strict TypeScript. Paths below are relative to
`frontend/src/`. See [the three design decisions](DESIGN.md) for the current flow.

| Location | Responsibility |
| --- | --- |
| `app/(auth)/login/page.tsx` | Switch between sign-in and sign-up on /login |
| `app/(app)/layout.tsx` | Session guard and shared header |
| `app/(app)/trips/new/page.tsx` | TripForm at /trips/new |
| `app/(app)/trips/[tripId]/page.tsx` | TripPage at /trips/[tripId] |
| `components/ui/` | Reusable shadcn/ui primitives without trip logic |
| `features/` | auth, trip-form, itinerary, map, ai-chat |
| `lib/api/` | Shared client and resource functions for auth, trips, places and AI jobs |
| `mocks/` | MSW handlers and typed fixtures |

- Place feature components under `features/<domain>/components/`. Use PascalCase
  for components and filenames, `useXxx` for hooks and `onXxx` for callbacks.
- In the trip flows, only TripForm, TripPage, PlaceSearch and AiChatPanel
  initiate backend requests through resource hooks. Keep session requests
  in the auth flow and guard. Presentational children receive props and emit
  callbacks. They never fetch or mutate global state directly.
- Use React Hook Form and Zod for forms. Generate API types with
  openapi-typescript. Keep snake_case, avoid `any` and derive UI types from
  generated types. Never edit generated files or duplicate wire schemas.

### Component contracts (Design Doc 4.3.2–4.3.6)

```text
Login → LoginForm
TripForm
├── CityAutocomplete, DateRangePicker, TravelerCountInput, BudgetInput
└── PreferencesSection → StyleChips, PaceSelect, TransportModeChips
TripPage → Workspace
├── TripHeader
├── ItineraryPanel → DayList
│   ├── GenerationStatus (empty trip)
│   └── DayCard → ItemList → ItineraryItemCard
├── ItineraryMap
├── AiChatPanel
└── AiPreviewBar (proposal only)
```

- Shared UI lives in `components/ui`. Reuse Button, Input, Select, Modal,
  Toast and Spinner. Form controls receive values and emit `onChange`.
- Import domain aliases from `lib/types/itinerary.ts`. Use the generated
  Budget type for nullable amounts. Money requires a numeric amount.
- TripPage delegates server queries to `hooks/useTrip` and editor effects
  to `hooks/useTripEditor`. Each trip has its own Zustand store. Loading
  precedes store creation. Keep layout tabs and modal visibility local.
- DayList and ItineraryMap share `days`, `selectedDayIndex` (zero-based,
  null for all days), `selectedItemId`, `changedItemIds` (ReadonlySet of
  UUIDs) and `onSelectItem`. Day selection clears the selected item.
  Forward `readOnly`, item errors and edit callbacks through DayCard and
  ItemList. Use item_id for keys and updates.
- AiChatPanel accepts messages, status, disabled and onSend. AiPreviewBar
  emits onApply/onDiscard. Derive change counts from the draft and proposal.
  Never issue requests from the preview bar or change the draft on discard.
- Real Places search, map SDK, unscheduled editing, hotel selection,
  must-do/must-visit controls and budget summaries are follow-up features.

## Requests and sessions

- Route backend requests through `lib/api/client.ts`, a fetch wrapper for
  same-origin `/api/v1/*`. Next.js rewrites handle the backend origin.
  Handle 204 without parsing JSON. Preserve HTTP status, error code, message
  and details. Map validation paths to the submitted fields or item IDs.
- Initialize with `GET /auth/csrf` before writes. Read the current `XSRF-TOKEN`
  cookie for every POST, PUT, PATCH and DELETE and send `X-XSRF-TOKEN`.
  Use the HttpOnly session cookie. Never store credentials or add a Bearer token.
- Use `GET /auth/me` for the guard. Handle expired sessions separately from
  invalid sign-in credentials. Mark draft auth operations with `TODO(contract)`.

## Trip editor

TanStack Query owns server data, caching and polling. Zustand owns the
editing session for one trip. Change editor state through store actions.

| State | Meaning |
| --- | --- |
| `baseline` + `version` | Last confirmed itinerary and its matching server version |
| `draft` | Editable copy, including unsaved changes |
| `preview` | Optional AI chat proposal, separate from the draft |

- Derive the list and map from `preview ?? draft`. Share day and item selection.
  Determine dirty state from draft changes against baseline. Background
  refetches must preserve unsaved edits and their original version.
- Derive `readOnly` from `mode !== "editing"`. Guard all edit paths, including
  reorder, while AI is running, a preview is open or a save is pending.
- On Save or before leaving through in-app navigation with a dirty draft,
  await `PUT /trips/{tripId}/itinerary`. Send the complete ordered `days`
  and `unscheduled` with the baseline version. Omitted items are deleted.
  Generate UUID v4 item IDs once and preserve them across moves.
- On success, promote the submitted draft to baseline, adopt the returned
  version and update the query cache. On failure, keep the draft and stay
  on the page. Browser close or refresh cannot guarantee an async save.
- On `409 VERSION_CONFLICT`, preserve edits and offer Reload. Explain the
  loss of unsaved changes before replacing the draft. Never silently reload,
  bump the version or retry with a newer version. On `409 JOB_IN_PROGRESS`,
  block writes and check job status.

## AI generation and chat

- Show the empty trip after `POST /trips`. Only start generation on explicit
  user action with an empty itinerary. Block in-app navigation back or away
  during generation. There is no cancellation endpoint.
- Poll `GET /ai-jobs/{jobId}` every 2 seconds until success or failure.
  The server job limit is 120 seconds. On reconnect or reload, inspect the
  trip's `generation` before starting another job. A polling error alone
  does not mean the job failed.
- Generation success persists a new version. Reload the trip. On confirmed
  generation failure, show the empty trip with Retry.
- Chat sends up to 10 recent messages and the displayed itinerary. A reply
  with no proposal leaves the itinerary unchanged. Apply copies a proposal
  into the draft. Discard clears the preview and preserves the draft.
  Never autosave an unaccepted proposal. No separate diff screen this release.
- TODO(trip): Confirm how “exit without keeping” should work after first
  generation. The server has already saved it. Do not simulate rollback,
  clear the itinerary or delete the trip on exit.

## UI conventions

- Import `globals.css` in the root layout and load Geist and Geist Mono via
  next/font using `--font-geist-sans` and `--font-geist-mono`. Use Tailwind
  tokens such as `bg-primary`, `h-header`, `w-panel` and `w-chat`.
  Follow the desktop-first layout and breakpoints documented in the CSS.
- Use destination-local dates and times. Show overnight activities on their
  start day, with a next-day end indicator. Reject equal start and end times.
- New trips use USD. Put (USD) in the heading and show numbers only below.
  Render a missing amount as a muted 0 without changing the stored value.
  Sum group costs directly. Never multiply by traveler count.
- Preselect the first option for each enumerated preference. With current
  contract ordering these are `styles: ["shopping"]`, `pace: "relaxed"` and
  `transport_modes: ["WALK"]`. Leave `must_do` and `must_visit_place_ids`
  empty until supplied. Use registered place UUIDs for must-visit entries.
- The map owner defines map interactions. Show a Reload action on map failure.
  TODO(fe): Confirm duplicate and custom place behavior before implementing it.

## Mock development and handoff

Enable MSW explicitly in development with `NEXT_PUBLIC_USE_MOCK=true`.
Use the same client, URLs and generated types in both modes. Keep fixtures
in `mocks/` and production free of mock handlers. Model version changes and
job transitions so a refetch returns the correct trip.

Cover sign-in, empty creation, generation, edit, save and reload first.
Include validation errors, expired sessions, generation failure and retry,
job locks, version conflicts and chat preview discard. Use Vitest and
Testing Library for components and Playwright for the main flow.

Follow root section 8 from the repository root. Regenerate
types after contract changes with `pnpm -C frontend gen:api`. Before committing
run `pnpm -C frontend lint`, `pnpm -C frontend typecheck` and
`pnpm -C frontend test`. Report any unavailable checks in the PR.
