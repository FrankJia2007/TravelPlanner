import type { Field } from "@/lib/types/itinerary";
import Input from "@/components/ui/Input";
export default function TravelerCountInput({
  value,
  onChange,
  error,
  min = 1,
  max = 20,
}: Field<number> & { min?: number; max?: number }) {
  return (
    <label>
      Travelers
      <Input
        type="number"
        min={min}
        max={max}
        required
        value={Number.isFinite(value) ? value : ""}
        onChange={(e) => onChange(e.target.valueAsNumber)}
      />
      {error}
    </label>
  );
}
