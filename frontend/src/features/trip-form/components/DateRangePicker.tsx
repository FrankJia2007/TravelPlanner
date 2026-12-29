import Input from "@/components/ui/Input";
type Range = { startDate: string; endDate: string };
export default function DateRangePicker({
  startDate,
  endDate,
  onChange,
  maxDays = 30,
  error,
}: Range & {
  onChange: (range: Range) => void;
  maxDays?: number;
  error?: string;
}) {
  const last = startDate
    ? new Date(Date.parse(startDate) + (maxDays - 1) * 86400000)
        .toISOString()
        .slice(0, 10)
    : undefined;
  return (
    <>
      <label>
        Arrival
        <Input
          type="date"
          required
          value={startDate}
          onChange={(e) => onChange({ startDate: e.target.value, endDate })}
        />
      </label>
      <label>
        Departure
        <Input
          type="date"
          required
          min={startDate}
          max={last}
          value={endDate}
          onChange={(e) => onChange({ startDate, endDate: e.target.value })}
        />
        {error}
      </label>
    </>
  );
}
