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
      <ItemList items={day.items} {...actions} />
    </>
  );
}
