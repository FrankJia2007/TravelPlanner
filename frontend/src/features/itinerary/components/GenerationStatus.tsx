import Tokyo from "@/components/ui/Tokyo";
import Button from "@/components/ui/Button";
import type { Generation } from "@/lib/types/itinerary";
export default function GenerationStatus({
  generation,
  generating,
  onRetry,
}: {
  generation: Generation | null;
  generating: boolean;
  onRetry: () => void;
}) {
  return (
    <div className="overflow-hidden rounded-xl border">
      <div className="relative h-48">
        <Tokyo />
      </div>
      <div className="p-6">
        <h2>
          {generating ? "Planning your days…" : "Your itinerary starts here"}
        </h2>
        <p className="mb-5 mt-2 text-sm text-muted-foreground">
          {generating
            ? "Finding activities for your trip."
            : "Build a day-by-day plan for Tokyo, then adjust the stops to suit your pace."}
        </p>
        <Button disabled={generating} onClick={onRetry}>
          {generating
            ? "Generating…"
            : generation?.status === "failed"
              ? "Retry"
              : "✦ Generate with AI"}
        </Button>
      </div>
    </div>
  );
}
