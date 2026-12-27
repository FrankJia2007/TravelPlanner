export const date = (value: string) =>
  new Date(value + "T12:00:00Z").toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    timeZone: "UTC",
  });

export function formatTimeRange(start: string | null, end: string | null) {
  if (!start && !end) return "Time flexible";
  const range = `${start ?? ""} – ${end ?? ""}`.trim();
  return start && end && end < start ? range + " (+1 day)" : range;
}
