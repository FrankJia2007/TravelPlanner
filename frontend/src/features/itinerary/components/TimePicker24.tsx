import { useId, useRef, useState } from "react";
import Input from "@/components/ui/Input";

const parts = [
  { name: "hour", max: 23, placeholder: "HH" },
  { name: "minute", max: 59, placeholder: "MM" },
] as const;

export default function TimePicker24({
  label,
  value,
  onChange,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
}) {
  const [hour, minute = ""] = value.split(":");
  const [digits, setDigits] = useState([hour, minute]);
  const [errors, setErrors] = useState(["", ""]);
  const inputs = useRef<(HTMLInputElement | null)[]>([]);
  const errorId = useId();

  function update(next: string[]) {
    setDigits(next);
    //单独保留输入中的数字，提交时统一为 HH:mm
    onChange(
      next.every(Boolean)
        ? next.map((v) => v.padStart(2, "0")).join(":")
        : next.some(Boolean)
          ? next.join(":")
          : "",
    );
  }

  function validate(index: number, text: string) {
    const { name, max } = parts[index];
    const message =
      /^\d{0,2}$/.test(text) && Number(text) <= max
        ? ""
        : "Enter " + name + "s from 00 to " + max + ".";
    inputs.current[index]?.setCustomValidity(message);
    setErrors((previous) =>
      previous.map((error, i) => (i === index ? message : error)),
    );
    return !message;
  }

  return (
    <fieldset className="min-w-0">
      <legend>{label}</legend>
      <div className="mt-2 flex items-center rounded-md border bg-card px-1 font-mono focus-within:border-brand">
        {parts.map(({ name, placeholder }, index) => (
          <div key={name} className="flex min-w-0 flex-1 items-center">
            {index === 1 && <span aria-hidden="true">:</span>}
            <Input
              ref={(node) => {
                inputs.current[index] = node;
              }}
              aria-label={label + " " + name}
              aria-invalid={!!errors[index]}
              aria-describedby={errors[index] ? errorId : undefined}
              className="min-w-0 flex-1 rounded-md py-2 text-center text-sm"
              inputMode="numeric"
              autoComplete="off"
              placeholder={placeholder}
              maxLength={2}
              required={!!digits[1 - index]}
              value={digits[index]}
              onFocus={(e) => e.currentTarget.select()}
              onChange={(e) => {
                const text = e.target.value;
                if (!validate(index, text)) return;
                update(digits.map((v, i) => (i === index ? text : v)));
                if (index === 0 && text.length === 2)
                  inputs.current[1]?.focus();
              }}
              onBlur={() => {
                if (digits[index].length === 1 && !errors[index])
                  setDigits((prev) =>
                    prev.map((v, i) => (i === index ? v.padStart(2, "0") : v)),
                  );
              }}
              onKeyDown={(e) => {
                if (index === 1 && e.key === "Backspace" && !digits[1]) {
                  e.preventDefault();
                  inputs.current[0]?.focus();
                }
              }}
              onPaste={(e) => {
                const text = e.clipboardData.getData("text").trim();
                if (/^\d{1,2}$/.test(text)) return;
                e.preventDefault();
                const match = /^(\d{1,2}):?(\d{2})$/.exec(text);
                if (!match) {
                  validate(index, text);
                  return;
                }
                const validHour = validate(0, match[1]);
                const validMinute = validate(1, match[2]);
                if (validHour && validMinute)
                  update([match[1].padStart(2, "0"), match[2]]);
              }}
            />
          </div>
        ))}
      </div>
      {errors.some(Boolean) && (
        <p id={errorId} role="alert" className="mt-1 text-xs text-destructive">
          {errors.join(" ")}
        </p>
      )}
    </fieldset>
  );
}
