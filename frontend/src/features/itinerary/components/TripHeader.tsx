import Button from "@/components/ui/Button";
import type { Trip } from "@/lib/types/itinerary";
import { date } from "./date";
export default function TripHeader({
  trip,
  readOnly,
  isDirty,
  isSaving,
  timePending,
  onSave,
  onLeave,
  empty,
}: {
  trip: Trip;
  readOnly: boolean;
  isDirty: boolean;
  isSaving: boolean;
  timePending: boolean;
  onSave: () => void;
  onLeave: () => void;
  empty: boolean;
}) {
  return (
    <header className="flex flex-wrap items-center justify-between gap-3 border-b px-6 py-4">
      <div>
        <h1 className="text-2xl tracking-tight">{trip.title}</h1>
        <div className="mt-1 text-sm text-muted-foreground">
          {date(trip.start_date)} – {date(trip.end_date)},{" "}
          {trip.end_date.slice(0, 4)} · {trip.traveler_count} travelers · Budget
          ({trip.budget.currency}){" "}
          <span
            className={
              trip.budget.amount == null
                ? "text-muted-foreground"
                : "text-primary"
            }
          >
            {trip.budget.amount ?? 0}
          </span>
        </div>
      </div>
      <div className="flex items-center gap-4 text-sm">
        <button
          disabled={readOnly}
          onClick={onLeave}
          className="cursor-pointer font-medium disabled:opacity-40"
        >
          + New trip
        </button>
        {!empty && (
          <Button disabled={readOnly || !isDirty} onClick={onSave}>
            {timePending
              ? "Unapplied time changes"
              : isSaving
                ? "Saving…"
                : isDirty
                  ? "Save changes"
                  : "✓ Saved"}
          </Button>
        )}
      </div>
    </header>
  );
}
