import { it, expect } from "vitest";
import { formatTimeRange } from "./date";

it.each([
  ["09:00", null, "09:00 –"],
  [null, "17:00", "– 17:00"],
  ["09:00", "17:00", "09:00 – 17:00"],
  ["23:00", "01:00", "23:00 – 01:00 (+1 day)"],
  [null, null, "Time flexible"],
])("formats %s to %s", (start, end, expected) => {
  expect(formatTimeRange(start, end)).toBe(expected);
});
