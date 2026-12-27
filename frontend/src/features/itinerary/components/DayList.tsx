import DayCard from "./DayCard";
import { date } from "./date";

import type { ItemActions } from "./ItemList";
import type { Day } from "@/lib/types/itinerary";

export type DayListProps = ItemActions & {
  days: Day[];
  selectedDayIndex: number | null;

  onSelectDay: (index: number | null) => void;

  children?: React.ReactNode;
};

export default function DayList({
  days,
  selectedDayIndex,
  onSelectDay,
  children,
  ...actions
}: DayListProps) {
  return (
    <>
      <div className="flex gap-2 overflow-x-auto pb-4">
        {/* All days option */}
        <button
          aria-pressed={selectedDayIndex === null}

          onClick={() => onSelectDay(null)}

          className="shrink-0 cursor-pointer rounded-lg border px-4 py-2 text-sm font-semibold aria-pressed:bg-primary aria-pressed:text-card"
        >
          All days
        </button>

        {/* Individual day options */}
        {days.map((day, i) => (
          <button
            key={day.day_id}

            aria-pressed={selectedDayIndex === i}

            onClick={() => onSelectDay(i)}

            className="shrink-0 cursor-pointer rounded-lg border px-4 py-2 text-left text-sm font-semibold aria-pressed:bg-primary aria-pressed:text-card"
          >
            Day {day.day_index}
            <span className="block text-xs font-normal opacity-80">
              {date(day.date)}
            </span>
          </button>
        ))}
      </div>

      {children ??
        days.map((day, i) =>
          selectedDayIndex === null || selectedDayIndex === i ? (
            <DayCard key={day.day_id} day={day} {...actions} />
          ) : null,
        )}
    </>
  );
}
