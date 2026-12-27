import { describe, expect, it } from "vitest";

import type { Day, Item, Place } from "@/lib/types/itinerary";

import { previewChanges } from "../../itinerary/previewChanges";

import {
  buildGhosts,
  buildPins,
  firstMappableDay,
  getPosition,
  groupPins,
} from "./markers";

const place: Place = {
  place_id: "place-1",
  name: "Test place",
  category: "attraction",
  lat: 35.7,
  lng: 139.8,
  tags: [],
  resolved: true,
};

const item = (id: string, location: Place | null = place): Item => ({
  item_id: id,
  type: "attraction",
  title: id,
  place: location,
  start_time: null,
  end_time: null,
  notes: null,
  est_cost: null,
  transport_mode: null,
});

const day = (n: number, items: Item[], hotel: Place | null = null): Day => ({
  day_id: "day-" + n,
  day_index: n,
  date: "2027-01-0" + n,
  theme: null,
  hotel,
  hotel_notes: null,
  items,
});

describe("P0 marker model", () => {
  it("accepts zero and rejects missing, unresolved or invalid coordinates", () => {
    expect(getPosition(null)).toBeNull();

    expect(getPosition({ ...place, resolved: false })).toBeNull();

    expect(getPosition({ ...place, lat: null })).toBeNull();

    expect(getPosition({ ...place, lat: NaN })).toBeNull();

    expect(getPosition({ ...place, lng: 181 })).toBeNull();

    expect(getPosition({ ...place, lat: 0, lng: 0 })).toEqual({
      lat: 0,
      lng: 0,
    });
  });

  it("numbers only mappable stops and excludes the hotel from numbering", () => {
    const days = [
      day(1, [item("free", null)]),

      day(2, [item("a"), item("b", null), item("c")], {
        ...place,
        category: "hotel",
      }),
    ];

    expect(firstMappableDay(days)).toBe(1);
    expect(firstMappableDay([])).toBeNull();

    expect(buildPins(days, 1, new Map()).map((p) => p.label)).toEqual([
      "1",
      "2",
      "H",
    ]);

    const all = buildPins(days, null, new Map());

    expect(all.map((p) => p.label)).toEqual(["D2-1", "D2-2", "H"]);

    expect(groupPins(all)[0].entries).toHaveLength(3);
  });

  it("keeps added, removed and moved items separate without changing draft", () => {
    const draft = {
      days: [day(1, [item("move"), item("remove")]), day(2, [])],
      unscheduled: [],
    };

    const preview = {
      days: [day(1, [item("add")]), day(2, [item("move")])],
      unscheduled: [],
    };

    const changes = previewChanges(draft, preview);

    expect([changes.added, changes.removed, changes.changed]).toEqual([
      1, 1, 1,
    ]);

    expect(
      buildGhosts(changes.diffById)
        .map((g) => g.message)
        .sort(),
    ).toEqual(["Moved to Day 2", "Removed"]);

    const pins = buildPins(preview.days, 0, changes.diffById);

    expect(pins.map((p) => p.label)).toEqual(["1", "~", "−"]);

    expect(draft.days[0].items.map((i) => i.item_id)).toEqual([
      "move",
      "remove",
    ]);

    expect(previewChanges(draft, null).diffById.size).toBe(0);
  });

  it("keeps the old location when a stop changes coordinates", () => {
    const draft = {
      days: [day(1, [item("a")])],
      unscheduled: [],
    };

    const proposal = {
      days: [day(1, [item("a", { ...place, lat: 36 })])],
      unscheduled: [],
    };

    const diff = previewChanges(draft, proposal).diffById;

    expect(buildGhosts(diff)[0].message).toBe("Previous location");

    const pins = buildPins(proposal.days, 0, diff);

    expect(pins.map((p) => p.position.lat)).toEqual([36, 35.7]);
  });
});
