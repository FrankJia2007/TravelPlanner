import type { Field } from "@/lib/types/itinerary";
import StyleChips from "./StyleChips";
import PaceSelect from "./PaceSelect";
import TransportModeChips from "./TransportModeChips";
import type { Preferences } from "@/lib/types/itinerary";
export default function PreferencesSection({
  value,
  onChange,
}: Field<Preferences>) {
  return (
    <details open className="border-y py-4 sm:col-span-2">
      <summary className="cursor-pointer">Travel preferences</summary>
      <StyleChips
        value={value.styles ?? []}
        onChange={(styles) => onChange({ ...value, styles })}
      />
      <PaceSelect
        value={value.pace ?? "relaxed"}
        onChange={(pace) => onChange({ ...value, pace })}
      />
      <TransportModeChips
        value={value.transport_modes ?? []}
        onChange={(transport_modes) => onChange({ ...value, transport_modes })}
      />
    </details>
  );
}
