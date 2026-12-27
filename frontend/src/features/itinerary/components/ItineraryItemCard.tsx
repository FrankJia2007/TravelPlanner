import type { Item } from "@/lib/types/itinerary";
import Input from "@/components/ui/Input";
import type { ItemChange } from "../previewChanges";

import {
  cardId,
  itemKey,
  pinColors,
  getPosition,
} from "../../map/model/markers";

const icons: Record<Item["type"], string> = {
  attraction: "🏛",
  restaurant: "🍴",
  transport: "↔",
  custom: "•",
  other: "•",
};

export default function ItineraryItemCard({
  item,
  label,
  isSelected,
  isHovered,
  isChanged,
  change,
  error,
  readOnly,
  onSelect,
  onHover,
  onViewMap,
  onEdit,
}: {
  item: Item;
  label?: string;
  isSelected: boolean;
  isHovered: boolean;
  isChanged: boolean;
  change?: ItemChange;
  error?: string;
  readOnly: boolean;
  onSelect: () => void;
  onHover: (active: boolean) => void;
  onViewMap: () => void;
  onEdit: (patch: Pick<Item, "title">) => void;
}) {
  return (
    <article
      id={cardId(itemKey(item.item_id))}
      className="mb-3 rounded-xl border p-4 data-[selected=true]:border-brand data-[selected=true]:bg-warning-soft data-[hovered=true]:ring-2 data-[hovered=true]:ring-brand"
      data-selected={isSelected}
      data-hovered={isHovered}
    >
      <button
        className="flex w-full cursor-pointer items-start gap-3 text-left"
        aria-pressed={isSelected}
        onClick={onSelect}
        onMouseEnter={() => onHover(true)}
        onMouseLeave={() => onHover(false)}
        onFocus={() => onHover(true)}
        onBlur={() => onHover(false)}
      >
        <span
          className={
            "grid min-h-7 min-w-7 shrink-0 place-items-center rounded-full px-1 text-sm text-card " +
            pinColors[item.type]
          }
        >
          {label ?? icons[item.type]}
        </span>

        <span>
          <span className="font-mono text-xs text-muted-foreground">
            {item.start_time} – {item.end_time}{" "}
            {item.start_time && item.end_time && item.end_time < item.start_time
              ? "(+1 day)"
              : ""}
          </span>

          <strong className="block">
            {item.title ?? item.place?.name}

            {isChanged && (
              <span
                className={
                  change?.kind === "added"
                    ? "ml-2 text-xs text-diff-added-ink"
                    : "ml-2 text-xs text-diff-changed-ink"
                }
              >
                {change?.kind === "added" ? "+ Added" : "~ Updated"}
              </span>
            )}
          </strong>
        </span>
      </button>

      {isSelected && label && (
        <button
          className="mt-2 text-sm underline lg:hidden"
          onClick={onViewMap}
        >
          View on map
        </button>
      )}

      {isSelected && !readOnly && (
        <form
          className="mt-3 flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();

            onEdit({
              title: String(new FormData(e.currentTarget).get("title")),
            });
          }}
        >
          <Input
            aria-label="Activity title"
            className="min-w-0 flex-1 rounded-md border bg-card p-2 text-sm"
            name="title"
            maxLength={200}
            required
            defaultValue={item.title ?? item.place?.name}
          />

          <button className="cursor-pointer text-sm font-medium">Update</button>
        </form>
      )}

      {error && (
        <p role="alert" className="text-destructive">
          {error}
        </p>
      )}

      {item.place && !getPosition(item.place) && (
        <p>Location unavailable on map</p>
      )}
    </article>
  );
}
