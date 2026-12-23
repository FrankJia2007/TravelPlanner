import type { Field } from "@/lib/types/itinerary";
import Chips from "./Chips";
import type { TransportMode } from "@/lib/types/itinerary";
export default function TransportModeChips(props: Field<TransportMode[]>) {
  return (
    <Chips<TransportMode>
      label="Transport"
      options={["WALK", "DRIVE", "TRANSIT", "BICYCLE"]}
      {...props}
    />
  );
}
