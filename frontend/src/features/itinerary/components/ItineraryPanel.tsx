import DayList, { type DayListProps } from "./DayList";
import GenerationStatus from "./GenerationStatus";
import type { Generation } from "@/lib/types/itinerary";
export default function ItineraryPanel({
  empty,
  generation,
  generating,
  onRetry,
  ...list
}: DayListProps & {
  empty: boolean;
  generation: Generation | null;
  generating: boolean;
  onRetry: () => void;
}) {
  return (
    <DayList {...list}>
      {empty ? (
        <GenerationStatus
          generation={generation}
          generating={generating}
          onRetry={onRetry}
        />
      ) : null}
    </DayList>
  );
}
