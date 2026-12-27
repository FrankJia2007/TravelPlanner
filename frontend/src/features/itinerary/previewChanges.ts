import type { Itinerary, Item } from "@/lib/types/itinerary";

export function snapshot(value: unknown) {
  return JSON.stringify(value, (_, v: unknown) =>
    v && typeof v === "object" && !Array.isArray(v)
      ? Object.fromEntries(
          Object.entries(v).sort(([a], [b]) => a.localeCompare(b)),
        )
      : v,
  );
}

export type LocatedItem = {
  item: Item;
  dayId: string | null;
  dayNumber: number | null;
  index: number;
};

export type ItemChange = {
  kind: "added" | "changed" | "removed";
  before?: LocatedItem;
  after?: LocatedItem;
};

function indexItems(data: Itinerary) {
  const result = new Map<string, LocatedItem>();

  for (const day of data.days) {
    day.items.forEach((item, index) => {
      result.set(item.item_id, {
        item,
        dayId: day.day_id,
        dayNumber: day.day_index,
        index,
      });
    });
  }

  data.unscheduled.forEach((item, index) => {
    result.set(item.item_id, {
      item,
      dayId: null,
      dayNumber: null,
      index,
    });
  });

  return result;
}

export function previewChanges(draft: Itinerary, preview: Itinerary | null) {
  const diffById = new Map<string, ItemChange>();

  if (preview) {
    const before = indexItems(draft);
    const after = indexItems(preview);

    for (const [id, current] of after) {
      const previous = before.get(id);

      if (!previous) {
        diffById.set(id, {
          kind: "added",
          after: current,
        });
      } else if (snapshot(previous) !== snapshot(current)) {
        diffById.set(id, {
          kind: "changed",
          before: previous,
          after: current,
        });
      }
    }

    for (const [id, previous] of before) {
      if (!after.has(id)) {
        diffById.set(id, {
          kind: "removed",
          before: previous,
        });
      }
    }
  }

  const changes = Array.from(diffById.values());

  return {
    added: changes.filter((v) => v.kind === "added").length,
    removed: changes.filter((v) => v.kind === "removed").length,
    changed: changes.filter((v) => v.kind === "changed").length,
    changedItemIds: new Set(diffById.keys()),
    diffById,
  };
}
