import type { Field } from "@/lib/types/itinerary";
import Select from "@/components/ui/Select";
import type { Pace } from "@/lib/types/itinerary";
export default function PaceSelect({ value, onChange }: Field<Pace>) {
  return (
    <label className="mt-4 block text-muted-foreground">
      Pace
      <Select value={value} onChange={(e) => onChange(e.target.value as Pace)}>
        {["relaxed", "moderate", "packed"].map((v) => (
          <option key={v} value={v}>
            {v}
          </option>
        ))}
      </Select>
    </label>
  );
}
