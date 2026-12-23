import type { Field } from "@/lib/types/itinerary";
import Chips from "./Chips";
import type { TravelStyle } from "@/lib/types/itinerary";
export default function StyleChips(props: Field<TravelStyle[]>) {
  return (
    <Chips<TravelStyle>
      label="Interests"
      options={["shopping", "food", "culture", "nature"]}
      {...props}
    />
  );
}
