import { z } from "zod";
import type {
  ActivityFields,
  Itinerary,
  Item,
  MoveTarget,
} from "@/lib/types/itinerary";

const time = z
  .string()
  .regex(/^([01]\d|2[0-3]):[0-5]\d$/)
  .nullable();
export function activitySchema(currency: string, hasPlace: boolean) {
  return z
    .object({
      title: z
        .string()
        .trim()
        .max(200)
        .nullable()
        .refine((v) => hasPlace || !!v, "Enter a title."),
      start_time: time,
      end_time: time,
      est_cost: z
        .object({
          amount: z.number().nonnegative(),
          currency: z.literal(currency),
        })
        .nullable(),
      notes: z.string().max(1000).nullable(),
    })
    .refine(
      (v) => !v.start_time || v.start_time !== v.end_time,
      "Start and end times must differ.",
    );
}

export function customActivity(fields: ActivityFields): Item {
  return {
    ...fields,
    item_id: crypto.randomUUID(),
    type: "custom",
    place: null,
    transport_mode: null,
  };
}

export function itemsIn(data: Itinerary, dayId: string) {
  return dayId === "unscheduled"
    ? data.unscheduled
    : data.days.find((day) => day.day_id === dayId)?.items;
}
export function locate(data: Itinerary, id: string) {
  for (const day of [
    ...data.days,
    { day_id: "unscheduled", items: data.unscheduled },
  ]) {
    const index = day.items.findIndex((item) => item.item_id === id);
    if (index >= 0) return { dayId: day.day_id, index, item: day.items[index] };
  }
}

//目标下标按移出后的列表计算
export function spliceItems(
  data: Itinerary,
  target: MoveTarget,
  count: number,
  ...items: Item[]
): Itinerary | undefined {
  const { dayId, index } = target;
  const list = itemsIn(data, dayId);
  if (
    !list ||
    !Number.isInteger(index) ||
    index < 0 ||
    index + count > list.length
  )
    return;
  const next = list.slice();
  next.splice(
    index,
    count,
    ...(dayId === "unscheduled"
      ? items.map((item) => ({ ...item, start_time: null, end_time: null }))
      : items),
  );
  if (dayId !== "unscheduled") next.sort(byStart);
  return dayId === "unscheduled"
    ? { ...data, unscheduled: next }
    : {
        ...data,
        days: data.days.map((day) =>
          day.day_id === dayId ? { ...day, items: next } : day,
        ),
      };
}

//HH:mm 可直接比较，无开始时间的活动排在最后
function byStart(a: Item, b: Item) {
  const left = a.start_time ?? "24:00",
    right = b.start_time ?? "24:00";
  return left < right ? -1 : left > right ? 1 : 0;
}
export function chronological(data: Itinerary): Itinerary {
  const days = data.days.map((day) => {
    const needsSort = day.items.some(
      (item, i) => i > 0 && byStart(day.items[i - 1], item) > 0,
    );
    return needsSort ? { ...day, items: [...day.items].sort(byStart) } : day;
  });
  return days.every((day, i) => day === data.days[i])
    ? data
    : { days, unscheduled: data.unscheduled };
}

function minutes(time: string) {
  const [h, m] = time.split(":").map(Number);
  return h * 60 + m;
}

//按目的地当地时间跨天比较，未排期和缺少起止时间的活动不参与
export function overlapWarnings(days: Itinerary["days"]) {
  const warnings = new Map<string, string[]>();
  const intervals = days
    .flatMap((day) =>
      day.items.flatMap((item) => {
        if (!item.start_time || !item.end_time) return [];
        const base = day.day_index * 1440;
        const start = base + minutes(item.start_time);
        const end =
          base +
          minutes(item.end_time) +
          (item.end_time < item.start_time ? 1440 : 0);
        return [{ item, start, end }];
      }),
    )
    .sort((a, b) => a.start - b.start);
  function warn(item: Item, other: Item, duration: number) {
    const messages = warnings.get(item.item_id) ?? [];
    messages.push(
      `Overlaps with ${other.title ?? other.place?.name ?? "another activity"} by ${duration} min.`,
    );
    warnings.set(item.item_id, messages);
  }
  for (const [i, a] of intervals.entries()) {
    for (
      let j = i + 1;
      j < intervals.length && intervals[j].start < a.end;
      j++
    ) {
      const b = intervals[j];
      const duration = Math.min(a.end, b.end) - b.start;
      if (duration > 0) {
        warn(a.item, b.item, duration);
        warn(b.item, a.item, duration);
      }
    }
  }
  return warnings;
}
