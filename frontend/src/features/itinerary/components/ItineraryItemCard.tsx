import type { Item } from "@/lib/types/itinerary";
import Input from "@/components/ui/Input";
export default function ItineraryItemCard({
  item,
  index,
  isSelected,
  isChanged,
  error,
  readOnly,
  onSelect,
  onEdit,
}: {
  item: Item;
  index: number;
  isSelected: boolean;
  isChanged: boolean;
  error?: string;
  readOnly: boolean;
  onSelect: () => void;
  onEdit: (patch: Pick<Item, "title">) => void;
}) {
  return (
    <article
      className="mb-3 rounded-xl border p-4 data-[selected=true]:border-brand data-[selected=true]:bg-warning-soft"
      data-selected={isSelected}
    >
      <button
        className="flex w-full cursor-pointer items-start gap-3 text-left"
        aria-pressed={isSelected}
        onClick={onSelect}
      >
        <span className="grid size-7 shrink-0 place-items-center rounded-full bg-primary text-sm text-card">
          {index + 1}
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
              <span className="ml-2 text-xs text-warning-ink">Updated</span>
            )}
          </strong>
        </span>
      </button>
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
      {item.place?.resolved === false && <p>Location unavailable on map</p>}
    </article>
  );
}
