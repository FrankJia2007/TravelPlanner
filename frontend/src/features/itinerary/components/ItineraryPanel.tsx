import UnscheduledPanel from "./UnscheduledPanel";
import DayList, { type DayListProps } from "./DayList";
import GenerationStatus from "./GenerationStatus";
import type { Generation, Item } from "@/lib/types/itinerary";
export default function ItineraryPanel({
  empty,
  unscheduled,
  generation,
  generating,
  onRetry,
  ...list
}: DayListProps & {
  empty: boolean;
  unscheduled: Item[];
  generation: Generation | null;
  generating: boolean;
  onRetry: () => void;
}) {
  return (
    <>
      <DayList {...list}>
        {empty ? (
          <GenerationStatus
            generation={generation}
            generating={generating}
            onRetry={onRetry}
          />
        ) : null}
      </DayList>
      <UnscheduledPanel {...list} items={unscheduled} />
    </>
  );
}
