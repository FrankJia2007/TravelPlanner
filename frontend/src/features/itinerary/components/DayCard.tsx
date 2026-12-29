import type { Day } from "@/lib/types/itinerary";
import ItemList, { type ItemActions } from "./ItemList";
export default function DayCard({
  day,
  ...actions
}: ItemActions & { day: Day }) {
  return (
    <>
      <h2 className="my-3">
        Day {day.day_index}{" "}
        <span className="ml-2 text-sm font-normal text-muted-foreground">
          {day.items.length} stops
        </span>
      </h2>
      <ItemList items={day.items} dayId={day.day_id} {...actions} />
      {!actions.readOnly && (
        <button
          className="w-full rounded-lg border border-dashed py-3 text-sm font-semibold text-primary hover:bg-muted"
          onClick={() => actions.onAddItem(day.day_id)}
        >
          + Add activity
        </button>
      )}
    </>
  );
}
