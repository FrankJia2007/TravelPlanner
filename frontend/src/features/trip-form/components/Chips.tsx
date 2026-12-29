import type { Field } from "@/lib/types/itinerary";
export default function Chips<T extends string>({
  label,
  options,
  value,
  onChange,
}: { label: string; options: T[] } & Field<T[]>) {
  return (
    <fieldset className="mt-4">
      <legend className="mb-2 text-muted-foreground">{label}</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => {
          const selected = value.includes(option);
          return (
            <button
              type="button"
              key={option}
              aria-pressed={selected}
              onClick={() =>
                onChange(
                  selected
                    ? value.filter((v) => v !== option)
                    : [...value, option],
                )
              }
              className="cursor-pointer rounded-full border px-3 py-2 text-xs capitalize aria-pressed:bg-primary aria-pressed:text-card"
            >
              {option.toLowerCase()}
            </button>
          );
        })}
      </div>
    </fieldset>
  );
}
