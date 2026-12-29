import TimePicker24 from "./TimePicker24";
import { Controller, useForm } from "react-hook-form";
import Button from "@/components/ui/Button";
import type { Item, ItemPatch, MoveTarget } from "@/lib/types/itinerary";
import { formatTimeRange } from "./date";
import { useEffect, useState } from "react";
import ActivityDialog from "./ActivityDialog";
import type { Destination } from "./ItemList";
import Select from "@/components/ui/Select";
import Modal from "@/components/ui/Modal";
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
  dayId,
  warnings,
  destinations,
  currency,
  onMove,
  onRemove,
  label,
  isSelected,
  isHovered,
  isChanged,
  change,
  onHover,
  onViewMap,
  error,
  readOnly,
  onSelect,
  onEdit,
  onTimePending,
}: {
  item: Item;
  dayId: string;
  warnings?: string[];
  destinations: Destination[];
  currency: string;
  onMove: (target: MoveTarget) => void;
  onRemove: () => void;
  label?: string;
  isSelected: boolean;
  isHovered: boolean;
  isChanged: boolean;
  change?: ItemChange;
  onHover: (active: boolean) => void;
  onViewMap: () => void;
  error?: string;
  readOnly: boolean;
  onSelect: () => void;
  onEdit: (patch: ItemPatch) => void;
  onTimePending: (pending: boolean) => void;
}) {
  const [dialog, show] = useState<"edit" | "remove" | null>(null);
  const close = () => show(null);
  return (
    <article
      id={cardId(itemKey(item.item_id))}
      className="mb-3 rounded-xl border p-4 data-[selected=true]:border-brand data-[selected=true]:bg-muted data-[hovered=true]:ring-2 data-[hovered=true]:ring-brand"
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
        <span className="min-w-0">
          <span className="font-mono text-xs text-muted-foreground">
            {formatTimeRange(item.start_time, item.end_time)}
          </span>
          <strong className="block break-words">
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
          {item.notes && (
            <span className="block break-words text-sm text-muted-foreground">
              {item.notes}
            </span>
          )}
        </span>
        <span
          className={
            item.est_cost
              ? "ml-auto font-mono"
              : "ml-auto font-mono text-muted-foreground"
          }
        >
          {item.est_cost?.amount ?? 0}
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
      {warnings && (
        <div
          role="status"
          className="mt-3 rounded-md border-l-4 border-warning bg-warning-soft p-3 text-sm text-warning-ink"
        >
          {warnings.map((message, i) => (
            <p key={i}>{message}</p>
          ))}
        </div>
      )}
      {isSelected && !readOnly && (
        <div className="mt-3 space-y-3 text-sm">
          {dayId !== "unscheduled" && (
            <TimeEditor
              key={JSON.stringify([item.start_time, item.end_time])}
              item={item}
              onEdit={onEdit}
              onTimePending={onTimePending}
            />
          )}
          <div className="flex flex-wrap justify-between gap-2 border-t pt-3 font-medium">
            <button onClick={() => show("edit")}>Edit details</button>
            <button className="text-destructive" onClick={() => show("remove")}>
              Remove
            </button>
          </div>
          <Select
            aria-label="Move to"
            value=""
            onChange={(e) => {
              const dest = destinations.find((d) => d.dayId === e.target.value);
              if (dest) onMove({ dayId: dest.dayId, index: dest.size });
            }}
          >
            <option disabled value="">
              Move to…
            </option>
            {destinations
              .filter((d) => d.dayId !== dayId)
              .map((d) => (
                <option key={d.dayId} value={d.dayId}>
                  {d.label}
                </option>
              ))}
          </Select>
          {dialog === "edit" && (
            <ActivityDialog
              item={item}
              currency={currency}
              onClose={close}
              onSubmit={onEdit}
            />
          )}
          {dialog === "remove" && (
            <Modal title="Remove activity?" onClose={close}>
              <p>{item.title ?? item.place?.name}</p>
              <div className="mt-4 flex justify-between">
                <button onClick={close}>Cancel</button>
                <button className="text-destructive" onClick={onRemove}>
                  Remove
                </button>
              </div>
            </Modal>
          )}
        </div>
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

function TimeEditor({
  item,
  onEdit,
  onTimePending,
}: {
  item: Item;
  onEdit: (patch: ItemPatch) => void;
  onTimePending: (pending: boolean) => void;
}) {
  const {
    control,
    handleSubmit,
    setError,
    formState: { errors, isDirty },
  } = useForm<{ start: string; end: string }>({
    defaultValues: { start: item.start_time ?? "", end: item.end_time ?? "" },
  });
  useEffect(() => {
    onTimePending(isDirty);
    return () => onTimePending(false);
  }, [isDirty, onTimePending]);
  return (
    <form
      className="grid grid-cols-2 gap-2 border-t pt-3"
      onSubmit={handleSubmit(({ start, end }) => {
        if (start && start === end) {
          setError("root", { message: "Start and end times must differ." });
          return;
        }
        onEdit({ start_time: start || null, end_time: end || null });
      })}
    >
      <Controller
        control={control}
        name="start"
        render={({ field }) => (
          <TimePicker24
            label="Start time"
            value={field.value}
            onChange={field.onChange}
          />
        )}
      />
      <Controller
        control={control}
        name="end"
        render={({ field }) => (
          <TimePicker24
            label="End time"
            value={field.value}
            onChange={field.onChange}
          />
        )}
      />
      {errors.root && (
        <p role="alert" className="col-span-2 text-destructive">
          {errors.root.message}
        </p>
      )}
      <div className="col-span-2 flex items-center justify-between gap-2">
        <span className="text-xs text-muted-foreground">
          {isDirty
            ? "Apply time changes before saving."
            : "Sorted by start time"}
        </span>
        <Button type="submit">Apply</Button>
      </div>
    </form>
  );
}
