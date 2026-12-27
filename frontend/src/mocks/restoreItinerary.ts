import type { Schema } from "@/lib/api/client";
import { fixturePlaces } from "./mapFixtures";

export class UnknownMockPlace extends Error {}

export function restore(
  trip: Schema["Trip"],
  input: Schema["ItineraryInput"],
): Schema["Itinerary"] {
  const known = new Map(fixturePlaces.map((p) => [p.place_id, p]));

  for (const day of trip.days) {
    if (day.hotel) {
      known.set(day.hotel.place_id, day.hotel);
    }

    for (const item of day.items) {
      if (item.place) {
        known.set(item.place.place_id, item.place);
      }
    }
  }

  for (const item of trip.unscheduled) {
    if (item.place) {
      known.set(item.place.place_id, item.place);
    }
  }

  function lookup(id?: string | null) {
    if (!id) return null;

    const place = known.get(id);

    if (!place) {
      throw new UnknownMockPlace("Unknown mock place: " + id);
    }

    return place;
  }

  const item = (v: Schema["ItemInput"]): Schema["Item"] => {
    const { place_id, ...fields } = v;

    return {
      ...fields,
      place: lookup(place_id),
      title: v.title ?? null,
      notes: v.notes ?? null,
      est_cost: v.est_cost ?? null,
      start_time: v.start_time ?? null,
      end_time: v.end_time ?? null,
      transport_mode: v.transport_mode ?? null,
    };
  };

  return {
    days: trip.days.map((day) => {
      const next = input.days.find((d) => d.day_id === day.day_id)!;

      return {
        ...day,
        theme: next.theme ?? null,
        hotel: lookup(next.hotel_place_id),
        hotel_notes: next.hotel_notes ?? null,
        items: next.items.map(item),
      };
    }),
    unscheduled: input.unscheduled.map(item),
  };
}
