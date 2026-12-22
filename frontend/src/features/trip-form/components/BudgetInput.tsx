import type { Field } from "@/lib/types/itinerary";
import Input from "@/components/ui/Input";
import type { Budget } from "@/lib/types/itinerary";
export default function BudgetInput({ value, onChange, error }: Field<Budget>) {
  return (
    <label>
      Budget ({value.currency})
      <Input
        type="number"
        min={0}
        step="0.01"
        placeholder="0"
        value={value.amount ?? ""}
        onChange={(e) =>
          onChange({
            ...value,
            amount: e.target.value === "" ? null : e.target.valueAsNumber,
          })
        }
      />
      {error}
    </label>
  );
}
