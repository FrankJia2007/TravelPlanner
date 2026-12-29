import type { Day, Item, Place } from "@/lib/types/itinerary";
import type { ItemChange } from "../../itinerary/previewChanges";

export type Position = {
  lat: number;
  lng: number;
};

export type PinKind = Item["type"] | "hotel";

export const pinColors: Record<PinKind, string> = {
  attraction: "bg-attraction",
  restaurant: "bg-restaurant",
  transport: "bg-transport",
  custom: "bg-custom",
  other: "bg-muted-foreground",
  hotel: "bg-hotel",
};

export function getPosition(place: Place | null | undefined): Position | null {
  if (!place || !place.resolved) return null;

  const { lat, lng } = place;

  if (
    typeof lat !== "number" ||
    typeof lng !== "number" ||
    !Number.isFinite(lat) ||
    !Number.isFinite(lng) ||
    lat < -90 ||
    lat > 90 ||
    lng < -180 ||
    lng > 180
  ) {
    return null;
  }

  return { lat, lng };
}

export function firstMappableDay(days: Day[]): number | null {
  const index = days.findIndex(
    (day) =>
      getPosition(day.hotel) ||
      day.items.some((item) => getPosition(item.place)),
  );

  return index >= 0 ? index : days.length ? 0 : null;
}

export type MapPin = {
  key: string;
  dayId: string;
  dayNumber: number;
  dayIndex: number;
  position: Position;
  kind: PinKind;
  label: string;
  title: string;
  details?: string;
  diff?: ItemChange["kind"];
};

export type Ghost = {
  key: string;
  item: Item;
  dayId: string;
  message: string;
  diff: "removed" | "changed";
};

export const itemKey = (id: string) => "item:" + id;

export const hotelKey = (dayId: string) => "hotel:" + dayId;

export const cardId = (key: string) => "itinerary-" + key;

export function buildGhosts(
  diffById: ReadonlyMap<string, ItemChange>,
): Ghost[] {
  const ghosts: Ghost[] = [];

  for (const [id, diff] of diffById) {
    const before = diff.before;

    if (!before?.dayId) continue;

    const oldPosition = getPosition(before.item.place);
    const newPosition = getPosition(diff.after?.item.place);

    const locationChanged =
      oldPosition?.lat !== newPosition?.lat ||
      oldPosition?.lng !== newPosition?.lng;

    const movedDay = before.dayId !== diff.after?.dayId;

    if (diff.kind === "removed" || movedDay || locationChanged) {
      ghosts.push({
        key: "ghost:" + before.dayId + ":" + id,

        item: before.item,
        dayId: before.dayId,

        diff: diff.kind === "removed" ? "removed" : "changed",

        message:
          diff.kind === "removed"
            ? "Removed"
            : movedDay
              ? diff.after?.dayNumber != null
                ? "Moved to Day " + diff.after.dayNumber
                : "Moved to Unscheduled"
              : "Previous location",
      });
    }
  }

  return ghosts;
}

export function buildPins(
  days: Day[],
  selectedDayIndex: number | null,
  diffById: ReadonlyMap<string, ItemChange>,
): MapPin[] {
  const pins: MapPin[] = [];
  const ghosts = buildGhosts(diffById);

  days.forEach((day, dayIndex) => {
    if (selectedDayIndex !== null && selectedDayIndex !== dayIndex) {
      return;
    }

    const base = {
      dayId: day.day_id,
      dayNumber: day.day_index,
      dayIndex,
    };

    let number = 0;

    for (const item of day.items) {
      const position = getPosition(item.place);

      if (!position) continue;

      number++;

      const diff = diffById.get(item.item_id);
      const movedFrom = diff?.before?.dayNumber;

      const moved = diff?.before && diff.before.dayId !== day.day_id;

      const previousPlace = diff?.before?.item.place?.name;

      const details = [
        item.start_time && item.end_time
          ? item.start_time + " – " + item.end_time
          : "",

        moved
          ? "Moved from " +
            (movedFrom == null ? "Unscheduled" : "Day " + movedFrom)
          : "",

        previousPlace && previousPlace !== item.place?.name
          ? "Previous place: " + previousPlace
          : "",
      ]
        .filter(Boolean)
        .join(" · ");

      pins.push({
        ...base,

        key: itemKey(item.item_id),
        position,
        kind: item.type,

        label:
          selectedDayIndex === null
            ? "D" + day.day_index + "-" + number
            : String(number),

        title: item.title ?? item.place?.name ?? "Activity",

        details,
        diff: diff?.kind,
      });
    }

    // Hotel marker: does not participate in item numbering.
    const position = getPosition(day.hotel);

    if (position && day.hotel) {
      pins.push({
        ...base,

        key: hotelKey(day.day_id),
        position,
        kind: "hotel",
        label: "H",
        title: day.hotel.name,
        details: day.hotel_notes ?? undefined,
      });
    }

    // Ghost markers for removed or moved activities.
    for (const ghost of ghosts.filter((g) => g.dayId === day.day_id)) {
      const position = getPosition(ghost.item.place);

      if (!position) continue;

      pins.push({
        ...base,

        key: ghost.key,
        position,
        kind: ghost.item.type,

        label: ghost.diff === "removed" ? "−" : "~",

        title: ghost.item.title ?? ghost.item.place?.name ?? "Activity",

        details: ghost.message,
        diff: ghost.diff,
      });
    }
  });

  return pins;
}

export function groupPins(pins: MapPin[]) {
  const groups = new Map<string, MapPin[]>();

  for (const pin of pins) {
    const key = pin.position.lat + "," + pin.position.lng;

    const group = groups.get(key);

    if (group) {
      group.push(pin);
    } else {
      groups.set(key, [pin]);
    }
  }

  return Array.from(groups, ([key, entries]) => ({
    key,
    entries,
  }));
}
