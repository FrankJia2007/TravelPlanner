import { describe, expect, it } from "vitest";

import type { Schema } from "@/lib/api/client";

import { extraStop, temple } from "./mapFixtures";

import { restore, UnknownMockPlace } from "./restoreItinerary";

// ============================================================
// 1. Mock hotel
// ============================================================

const hotel: Schema["Place"] = {
  place_id: "hotel-1",
  name: "Test hotel",
  category: "hotel",
  lat: 35.7,
  lng: 139.8,
  tags: [],
  resolved: true,
};

// ============================================================
// 2. Original trip
// ============================================================

const trip: Schema["Trip"] = {
  trip_id: "trip-1",
  title: "Tokyo trip",

  city: "Tokyo",
  city_place_id: "tokyo",
  city_lat: 35.68,
  city_lng: 139.69,

  timezone: "Asia/Tokyo",
  start_date: "2027-01-01",
  end_date: "2027-01-01",

  traveler_count: 1,

  budget: {
    currency: "USD",
  },

  preferences: {},
  version: 1,
  generation: null,
  unscheduled: [],

  days: [
    {
      day_id: "day-1",
      date: "2027-01-01",
      day_index: 1,
      theme: null,

      hotel,
      hotel_notes: "Test note",

      items: [],
    },
  ],
};

// ============================================================
// 3. Simulated itinerary update request
// ============================================================

const input: Schema["ItineraryInput"] = {
  days: [
    {
      day_id: "day-1",

      hotel_place_id: hotel.place_id,
      hotel_notes: "Test note",

      items: [
        {
          item_id: "a",
          type: "attraction",
          title: "Edited title",
          place_id: temple.place!.place_id,
        },
        {
          item_id: "b",
          type: "attraction",
          place_id: extraStop.place!.place_id,
        },
        {
          item_id: "c",
          type: "custom",
          title: "Free time",
        },
      ],
    },
  ],

  unscheduled: [],
};

// ============================================================
// 4. Unit tests
// ============================================================

describe("mock itinerary restore", () => {
  it("preserves coordinates, titles, null places and hotel through round-trip", () => {
    const result = restore(trip, input);

    expect(result.days[0].hotel).toEqual(hotel);

    expect(result.days[0].hotel_notes).toBe("Test note");

    expect(result.days[0].items[0].place).toEqual(temple.place);

    expect(result.days[0].items[0].title).toBe("Edited title");

    expect(result.days[0].items[1].place).toEqual(extraStop.place);

    expect(result.days[0].items[2].place).toBeNull();

    expect(trip.days[0].items).toHaveLength(0);
  });

  it("fails explicitly for an unknown mock place ID", () => {
    expect(() =>
      restore(trip, {
        ...input,

        days: [
          {
            ...input.days[0],

            items: [
              {
                item_id: "x",
                type: "attraction",
                place_id: "unknown",
              },
            ],
          },
        ],
      }),
    ).toThrow(UnknownMockPlace);
  });
});
