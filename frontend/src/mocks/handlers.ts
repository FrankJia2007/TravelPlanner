import { http, HttpResponse } from "msw";
import type { Schema } from "@/lib/api/client";

import { mockRoutes, extraStop } from "./mapFixtures";

import { restore, UnknownMockPlace } from "./restoreItinerary";

const root = "/api/v1";
const token = "mock-token";
const user: Schema["User"] = {
  user_id: "d4f51abd-e700-442b-acc3-57d2006771a4",
  email: "traveler@example.com",
};
const error = (status: number, code: Schema["ErrorCode"], message: string) =>
  HttpResponse.json({ error: { code, message, details: null } }, { status });
const missing = () => error(404, "TRIP_NOT_FOUND", "Trip not found");
function read(): Schema["Trip"][] {
  return JSON.parse(sessionStorage.getItem("mock-trips") ?? "[]");
}
function store(trip: Schema["Trip"]) {
  sessionStorage.setItem(
    "mock-trips",
    JSON.stringify([...read().filter((t) => t.trip_id !== trip.trip_id), trip]),
  );
}

const chats = new Map<string, Schema["AiJob"]>();

export const handlers = [
  http.all(root + "/*", ({ request }) => {
    if (
      request.method !== "GET" &&
      request.headers.get("X-XSRF-TOKEN") !== token
    )
      return error(403, "FORBIDDEN", "Reload to refresh your session.");
  }),
  // TODO(contract): Confirm draft auth responses. No credentials are persisted.
  http.get(root + "/auth/csrf", () => {
    document.cookie = "XSRF-TOKEN=" + token + "; Path=/; SameSite=Lax";
    return new HttpResponse(null, { status: 204 });
  }),
  http.get(root + "/auth/me", () => HttpResponse.json(user)),
  http.post(root + "/auth/signin", () => HttpResponse.json(user)),
  http.post(root + "/auth/signup", () =>
    HttpResponse.json(user, { status: 201 }),
  ),
  http.post(root + "/trips", async ({ request }) => {
    const data = (await request.json()) as Schema["CreateTripRequest"];
    const count =
      1 + (Date.parse(data.end_date) - Date.parse(data.start_date)) / 86400000;
    if (!(count >= 1 && count <= 30))
      return error(400, "VALIDATION_ERROR", "Choose between 1 and 30 days.");
    const trip: Schema["Trip"] = {
      ...data,
      trip_id: crypto.randomUUID(),
      city: "Tokyo",
      title: data.title ?? "Tokyo trip",
      city_lat: 35.68,
      city_lng: 139.69,
      timezone: "Asia/Tokyo",
      preferences: data.preferences ?? {},
      version: 1,
      generation: null,
      unscheduled: [],
      days: Array.from({ length: count }, (_, i) => ({
        day_id: crypto.randomUUID(),
        day_index: i + 1,
        date: new Date(Date.parse(data.start_date) + i * 86400000)
          .toISOString()
          .slice(0, 10),
        theme: null,
        hotel: null,
        hotel_notes: null,
        items: [],
      })),
    };
    store(trip);
    return HttpResponse.json(trip, { status: 201 });
  }),
  http.get(root + "/trips/:id", ({ params }) => {
    const trip = read().find((t) => t.trip_id === params.id);
    return trip ? HttpResponse.json(trip) : missing();
  }),
  http.post(root + "/trips/:id/ai/generate", ({ params }) => {
    const trip = read().find((t) => t.trip_id === params.id);
    if (!trip) return missing();
    if (
      trip.generation &&
      ["running", "pending"].includes(trip.generation.status)
    )
      return error(409, "JOB_IN_PROGRESS", "Already generating");
    if (trip.days.some((d) => d.items.length) || trip.unscheduled.length)
      return error(409, "TRIP_NOT_EMPTY", "Start with an empty trip");
    const job_id = crypto.randomUUID();
    trip.generation = { job_id, status: "pending", error_code: null };
    store(trip);
    return HttpResponse.json({ job_id, status: "pending" }, { status: 202 });
  }),
  http.put(root + "/trips/:id/itinerary", async ({ params, request }) => {
    const trip = read().find((t) => t.trip_id === params.id);
    if (!trip) return missing();
    const body = (await request.json()) as Schema["SaveItineraryRequest"];
    if (body.version !== trip.version)
      return error(
        409,
        "VERSION_CONFLICT",
        "The saved trip has changed. Reload to see it.",
      );
    if (["pending", "running"].includes(trip.generation?.status ?? ""))
      return error(409, "JOB_IN_PROGRESS", "Generation in progress");
    try {
      Object.assign(trip, restore(trip, body));
    } catch (e) {
      if (e instanceof UnknownMockPlace) {
        return error(400, "VALIDATION_ERROR", e.message);
      }
      throw e;
    }
    trip.version++;
    store(trip);
    return HttpResponse.json({
      trip_id: trip.trip_id,
      version: trip.version,
      saved_at: new Date().toISOString(),
    });
  }),
  http.post(root + "/trips/:id/ai/chat", async ({ params, request }) => {
    const trip = read().find((t) => t.trip_id === params.id);
    if (!trip) return missing();
    const body = (await request.json()) as Schema["ChatRequest"];
    const prompt = body.messages.at(-1)?.content.toLowerCase() ?? "";
    let proposal: Schema["Itinerary"];

    try {
      proposal = restore(trip, body.itinerary);
    } catch (e) {
      if (e instanceof UnknownMockPlace) {
        return error(400, "VALIDATION_ERROR", e.message);
      }
      throw e;
    }
    const job_id = crypto.randomUUID();
    let reply = "Try “Start an hour later” or “Make each day lighter”.";
    let changed = false;
    if (/add tokyo tower/.test(prompt)) {
      const day = proposal.days[0];

      if (day) {
        day.items.push({
          item_id: crypto.randomUUID(),
          type: extraStop.type,
          place: extraStop.place,
          title: extraStop.title,
          start_time: null,
          end_time: null,
          est_cost: null,
          notes: null,
          transport_mode: null,
        });

        changed = true;
      }

      reply = "Added Tokyo Tower to Day 1.";
    } else if (/move first stop/.test(prompt)) {
      const first = proposal.days[0];
      const second = proposal.days[1];

      if (first && second && first.items.length) {
        const moved = first.items.shift()!;
        second.items.unshift(moved);
        changed = true;
      }

      reply = changed ? "Moved the first stop to Day 2." : "Need two days.";
    } else if (/later|推迟|晚一点/.test(prompt)) {
      const later = (v: string | null) =>
        v
          ? String((Number(v.slice(0, 2)) + 1) % 24).padStart(2, "0") +
            v.slice(2)
          : null;
      for (const day of proposal.days)
        for (const stop of day.items) {
          stop.start_time = later(stop.start_time);
          stop.end_time = later(stop.end_time);
        }
      reply =
        "I moved each activity one hour later. Review the new times before applying.";
      changed = true;
    } else if (/light|relax|fewer|轻松/.test(prompt)) {
      for (const day of proposal.days)
        if (day.items.length > 1) {
          day.items.pop();
          changed = true;
        }
      reply = changed
        ? "I removed the final stop on each full day to leave more free time."
        : "Each day already has at most one stop.";
    }
    chats.set(job_id, {
      job_id,
      trip_id: trip.trip_id,
      type: "chat",
      status: "succeeded",
      error_code: null,
      result: { reply, proposed_itinerary: changed ? proposal : null },
    });
    return HttpResponse.json({ job_id, status: "pending" }, { status: 202 });
  }),
  http.get(root + "/ai-jobs/:id", ({ params }) => {
    const chat = chats.get(String(params.id));
    if (chat) return HttpResponse.json(chat);
    const trip = read().find((t) => t.generation?.job_id === params.id);
    if (!trip?.generation) return error(404, "JOB_NOT_FOUND", "Job not found");
    const job = trip.generation;
    if (job.status === "pending") job.status = "running";
    else if (job.status === "running") {
      job.status = "succeeded";
      trip.version++;
      trip.days.forEach((day, i) =>
        mockRoutes[i % mockRoutes.length].forEach((stop, j) =>
          day.items.push({
            item_id: crypto.randomUUID(),
            type: stop.type,
            place: stop.place,
            title: stop.title,

            start_time: ["09:00", "11:00", "13:30", "16:00"][j],
            end_time: ["10:30", "12:00", "15:00", "17:30"][j],

            est_cost: {
              currency: "USD",
              amount: [0, 18, 0, 25][j] * trip.traveler_count,
            },

            transport_mode: null,
            notes: null,
          }),
        ),
      );
    }
    store(trip);
    return HttpResponse.json<Schema["AiJob"]>({
      ...job,
      type: "generate",
      trip_id: trip.trip_id,
      result:
        job.status === "succeeded"
          ? {
              version: trip.version,
              unresolved_places: trip.days.flatMap((day) =>
                day.items
                  .filter((item) => item.place?.resolved === false)
                  .map((item) => item.place!.name),
              ),
            }
          : null,
    });
  }),
];
