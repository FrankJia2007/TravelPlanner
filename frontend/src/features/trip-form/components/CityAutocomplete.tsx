import type { Field } from "@/lib/types/itinerary";
import Select from "@/components/ui/Select";
import type { City } from "@/lib/types/itinerary";
export default function CityAutocomplete({
  value,
  onChange,
  error,
  options,
}: { options: City[] } & Field<City | null>) {
  return (
    <label className="sm:col-span-2">
      Destination
      <Select
        disabled={!options.length}
        value={value?.place_id ?? ""}
        onChange={(e) =>
          onChange(options.find((c) => c.place_id === e.target.value) ?? null)
        }
      >
        {!options.length && <option>City search unavailable</option>}
        {options.map((c) => (
          <option key={c.place_id} value={c.place_id}>
            {c.name}
          </option>
        ))}
      </Select>
      {error}
    </label>
  );
}
