import type { Day } from "@/lib/types/itinerary";

import ItemList, { type ItemActions } from "./ItemList";

import { cardId, getPosition, hotelKey } from "../../map/model/markers";

export default function DayCard({
  day,
  ...actions
}: ItemActions & { day: Day }) {
  const key = hotelKey(day.day_id);

  const hotel = day.hotel;
  const hasHotelPosition = !!getPosition(hotel);

  const hotelSelected = actions.selectedKey === key;

  return (
    <>
      <h2 className="my-3">
        Day {day.day_index}{" "}
        <span className="ml-2 text-sm font-normal text-muted-foreground">
          {day.items.length} stops
        </span>
      </h2>

      {/* Hotel card */}
      {hotel && (
        <article
          id={cardId(key)}
          className="mb-3 rounded-xl border p-4 data-[selected=true]:border-brand data-[hovered=true]:ring-2 data-[hovered=true]:ring-brand"
          data-selected={hotelSelected}
          data-hovered={actions.hoveredKey === key}
        >
          <button
            className="flex w-full items-start gap-3 text-left disabled:cursor-default"
            disabled={!hasHotelPosition}
            aria-pressed={hotelSelected}

            onClick={() => actions.onSelectExtra(key)}

            onMouseEnter={() => actions.onHoverKey(key)}

            onMouseLeave={() => actions.onHoverKey(null)}

            onFocus={() => actions.onHoverKey(key)}

            onBlur={() => actions.onHoverKey(null)}
          >
            <span className="rounded-full bg-hotel px-2 text-card">🛏</span>

            <span>{hotel.name}</span>
          </button>

          {day.hotel_notes && <p className="text-sm">{day.hotel_notes}</p>}

          {!hasHotelPosition && <p>Location unavailable on map</p>}

          {hotelSelected && (
            <button
              className="mt-2 text-sm underline lg:hidden"
              onClick={actions.onViewMap}
            >
              View on map
            </button>
          )}
        </article>
      )}

      {/* Ordinary activities */}
      <ItemList items={day.items} dayId={day.day_id} {...actions} />

      {/* AI preview ghost cards */}
      {actions.ghosts
        .filter((g) => g.dayId === day.day_id)
        .map((ghost) => (
          <article
            id={cardId(ghost.key)}
            key={ghost.key}

            data-selected={actions.selectedKey === ghost.key}

            data-hovered={actions.hoveredKey === ghost.key}

            className="mb-3 rounded-xl border p-4 data-[selected=true]:border-brand data-[hovered=true]:ring-2 data-[hovered=true]:ring-brand"
          >
            <button
              className="w-full text-left"

              onClick={() => actions.onSelectExtra(ghost.key)}

              onMouseEnter={() => actions.onHoverKey(ghost.key)}

              onMouseLeave={() => actions.onHoverKey(null)}

              onFocus={() => actions.onHoverKey(ghost.key)}

              onBlur={() => actions.onHoverKey(null)}
            >
              <span
                className={
                  ghost.diff === "removed"
                    ? "text-diff-removed-ink"
                    : "text-diff-changed-ink"
                }
              >
                {ghost.diff === "removed" ? "− " : "~ "}

                <s>{ghost.item.title ?? ghost.item.place?.name}</s>

                {" — "}
                {ghost.message}
              </span>
            </button>

            {actions.selectedKey === ghost.key &&
              getPosition(ghost.item.place) && (
                <button
                  className="mt-2 text-sm underline lg:hidden"
                  onClick={actions.onViewMap}
                >
                  View on map
                </button>
              )}
          </article>
        ))}

      {/* Preserve the teammate's add-activity feature. */}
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
