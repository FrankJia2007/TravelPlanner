import { expect, it } from "vitest";
import type { Trip } from "@/lib/types/itinerary";
import { editor, isDirty, displayItinerary } from "./store";
import { customActivity, overlapWarnings } from "./activities";

const first = customActivity({
  title: "Park",
  start_time: null,
  end_time: null,
  notes: null,
  est_cost: null,
});
const second = { ...first, item_id: crypto.randomUUID(), title: "Lunch" };
const trip: Trip = {
  trip_id: crypto.randomUUID(),
  title: "Tokyo",
  city: "Tokyo",
  timezone: "Asia/Tokyo",
  city_place_id: "tokyo",
  city_lat: 35,
  city_lng: 139,
  start_date: "2027-03-10",
  end_date: "2027-03-11",
  traveler_count: 2,
  budget: { currency: "USD" },
  preferences: {},
  version: 2,
  generation: null,
  days: ["a", "b"].map((day_id, i) => ({
    day_id,
    day_index: i + 1,
    date: "2027-03-" + (10 + i),
    theme: null,
    hotel: null,
    hotel_notes: null,
    items: i ? [] : [first, second],
  })),
  unscheduled: [],
};
it("moves by stable ID and final index without changing the baseline", () => {
  const get = editor(trip).getState;
  get().moveItem(first.item_id, { dayId: "a", index: 1 });
  expect(get().draft.days[0].items).toEqual([second, first]);
  get().moveItem(first.item_id, { dayId: "b", index: 0 });
  expect(get().selectedDayIndex).toBe(1);
  get().moveItem(first.item_id, { dayId: "unscheduled", index: 0 });
  expect(get().draft.unscheduled).toEqual([first]);
  get().moveItem(first.item_id, { dayId: "a", index: 0 });
  expect(get().baseline.days[0].items).toEqual([first, second]);
  expect(isDirty(get())).toBe(false);
});
it("does not lose or duplicate an item for invalid destinations", () => {
  const get = editor(trip).getState;
  get().addItem("b", first);
  for (const index of [-1, 1, 0.5])
    get().moveItem(first.item_id, { dayId: "b", index });
  get().moveItem(first.item_id, { dayId: "missing", index: 0 });
  expect(get().draft).toBe(get().baseline);
});
it("edits unscheduled activities, saves totals and clears selection on removal", () => {
  const get = editor(trip).getState;
  const item = { ...first, item_id: crypto.randomUUID() };
  get().addItem("unscheduled", item);
  get().updateItem(item.item_id, {
    start_time: "23:00",
    end_time: "01:00",
    notes: "Late",
    est_cost: { amount: 12, currency: "USD" },
  });
  expect(get().draft.unscheduled[0]).toMatchObject({
    item_id: item.item_id,
    notes: "Late",
    est_cost: { amount: 12 },
  });
  get().beginSave();
  get().saveSucceeded(3);
  expect(get().version).toBe(3);
  expect(isDirty(get())).toBe(false);
  get().removeItem(item.item_id);
  expect(get().selectedItemId).toBeNull();
  expect(get().draft.unscheduled).toEqual([]);
  expect(isDirty(get())).toBe(true);
});
it("rejects equal times, invalid amounts, foreign currency and empty titles", () => {
  const get = editor(trip).getState;
  for (const patch of [
    { title: " " },
    { start_time: "08:00", end_time: "08:00" },
    { est_cost: { currency: "USD", amount: -1 } },
    { est_cost: { currency: "EUR", amount: 1 } },
  ])
    get().updateItem(first.item_id, patch);
  expect(isDirty(get())).toBe(false);
});
it.each([
  "generating",
  "saving",
  "aiPending",
  "previewing",
  "conflict",
  "checkingJob",
] as const)("locks all edits in %s", (mode) => {
  const store = editor(trip);
  store.setState({ mode });
  const s = store.getState();
  s.addItem("b", { ...first, item_id: crypto.randomUUID() });
  s.updateItem(first.item_id, { title: "New" });
  s.moveItem(first.item_id, { dayId: "b", index: 0 });
  s.removeItem(second.item_id);
  s.setHotel("a", null, "test");
  expect(store.getState().draft).toBe(s.baseline);
});
it("keeps local edits on discard and on version conflict", () => {
  const get = editor(trip).getState;
  get().removeItem(first.item_id);
  const draft = get().draft;
  get().sendChat("Restore");
  get().chatSucceeded({ reply: "OK", proposed_itinerary: get().baseline });
  expect(displayItinerary(get())).toBe(get().baseline);
  get().discardPreview();
  get().beginSave();
  get().saveFailed(true, {});
  expect(get().draft).toBe(draft);
  expect(get().version).toBe(2);
  expect(get().mode).toBe("conflict");
});
it("preserves a dirty draft across job checks and a newer server result", () => {
  const get = editor(trip).getState;
  get().removeItem(first.item_id);
  const draft = get().draft;
  get().beginSave();
  get().checkJob();
  get().receiveTrip({
    ...trip,
    generation: { job_id: "job", status: "running", error_code: null },
  });
  expect(get().mode).toBe("generating");
  get().removeItem(second.item_id);
  get().receiveTrip({ ...trip, version: 3 });
  expect(get().draft).toBe(draft);
  expect(get().version).toBe(2);
  expect(get().mode).toBe("conflict");
  get().reloadFromServer({ ...trip, version: 3 });
  expect(get().version).toBe(3);
});
it("unlocks a draft when the server reports no generation and the same version", () => {
  const get = editor(trip).getState;
  get().removeItem(first.item_id);
  get().checkJob();
  get().receiveTrip(trip);
  expect(get().mode).toBe("editing");
  expect(isDirty(get())).toBe(true);
});
it("sorts on add, time edits and day moves; ties remain stable and flexible stops come last", () => {
  const get = editor(trip).getState;
  const early = {
    ...first,
    item_id: crypto.randomUUID(),
    start_time: "07:00",
    end_time: "08:30",
  };
  get().addItem("a", early);
  get().updateItem(second.item_id, { start_time: "06:00" });
  get().updateItem(first.item_id, { start_time: "07:00" });
  expect(get().draft.days[0].items.map((i) => i.item_id)).toEqual([
    second.item_id,
    early.item_id,
    first.item_id,
  ]);
  get().moveItem(early.item_id, { dayId: "unscheduled", index: 0 });
  expect(get().draft.unscheduled[0]).toEqual({
    ...early,
    start_time: null,
    end_time: null,
  });
  get().moveItem(early.item_id, { dayId: "a", index: 0 });
  expect(get().draft.days[0].items.at(-1)?.item_id).toBe(early.item_id);
  get().moveItem(second.item_id, { dayId: "b", index: 0 });
  get().moveItem(second.item_id, { dayId: "a", index: 2 });
  expect(get().draft.days[0].items[0].item_id).toBe(second.item_id);
});
it("warns both sides of overnight overlaps but ignores adjacent and incomplete times", () => {
  const night = { ...first, start_time: "23:30", end_time: "01:00" };
  const morning = { ...second, start_time: "00:30", end_time: "01:30" };
  const days = [
    { ...trip.days[0], items: [night] },
    {
      ...trip.days[1],
      items: [
        morning,
        {
          ...first,
          item_id: "adjacent",
          start_time: "01:30",
          end_time: "02:00",
        },
        { ...first, item_id: "flex" },
      ],
    },
  ];
  const warnings = overlapWarnings(days);
  expect(warnings.size).toBe(2);
  expect(warnings.get(first.item_id)).toEqual([
    "Overlaps with Lunch by 30 min.",
  ]);
  expect(warnings.get(second.item_id)).toEqual([
    "Overlaps with Park by 30 min.",
  ]);
});
it("shares chronological order with AI previews without mutating the proposal", () => {
  const get = editor(trip).getState;
  const proposal = {
    days: [
      { ...trip.days[0], items: [first, { ...second, start_time: "10:00" }] },
    ],
    unscheduled: [],
  };
  get().sendChat("Schedule lunch");
  get().chatSucceeded({ reply: "OK", proposed_itinerary: proposal });
  expect(displayItinerary(get()).days[0].items[0].item_id).toBe(second.item_id);
  expect(proposal.days[0].items[0]).toBe(first);
  get().applyPreview();
  expect(get().draft.days[0].items[0].item_id).toBe(second.item_id);
});

it("allows manual planning after a failed generation on load and after polling", () => {
  const empty = {
    ...trip,
    days: trip.days.map((day) => ({ ...day, items: [] })),
  };
  const failed: Trip = {
    ...empty,
    generation: {
      job_id: crypto.randomUUID(),
      status: "failed",
      error_code: "AI_FAILED",
    },
  };
  const polling = editor({
    ...empty,
    generation: {
      job_id: failed.generation!.job_id,
      status: "running",
      error_code: null,
    },
  });
  expect(polling.getState().mode).toBe("generating");
  polling.getState().receiveTrip(failed);
  for (const store of [polling, editor(failed)]) {
    expect(store.getState().mode).toBe("editing");
    store.getState().addItem("a", first);
    store.getState().receiveTrip(failed);
    expect(store.getState().draft.days[0].items).toEqual([first]);
    expect(isDirty(store.getState())).toBe(true);
  }
});
