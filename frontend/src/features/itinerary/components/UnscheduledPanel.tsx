import type { Item } from "@/lib/types/itinerary";
import ItemList, { type ItemActions } from "./ItemList";
export default function UnscheduledPanel({
  items,
  ...actions
}: ItemActions & { items: Item[] }) {
  return (
    <section className="mt-5 border-t pt-4">
      <h2 className="mb-3">Unscheduled ({items.length})</h2>
      {!items.length && (
        <p className="text-sm text-muted-foreground">
          Move activities here to plan them later.
        </p>
      )}
      <ItemList {...actions} items={items} dayId="unscheduled" />
    </section>
  );
}
