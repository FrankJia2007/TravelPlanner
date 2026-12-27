import type { Schema } from "@/lib/api/client";
export type Trip = Schema["Trip"];
export type Budget = Schema["Budget"];
export type Money = Schema["Money"];
export type Day = Schema["Day"];
export type Item = Schema["Item"];
export type Place = Schema["Place"];
export type Generation = Schema["Generation"];
export type AiJob = Schema["AiJob"];
export type Preferences = Schema["Preferences"];
export type Itinerary = Schema["Itinerary"];
export type ChatMessage = Schema["ChatMessage"];
export type ChatResult = Schema["ChatResult"];
export type Pace = Schema["Pace"];
export type TravelStyle = Schema["TravelStyle"];
export type TransportMode = Schema["TransportMode"];
export type City = { place_id: string; name: string };
export type Field<T> = {
  value: T;
  onChange: (value: T) => void;
  error?: string;
};
export type MoveTarget = {
  dayId: Day["day_id"] | "unscheduled";
  index: number;
};
export type ActivityFields = Pick<
  Item,
  "title" | "start_time" | "end_time" | "est_cost" | "notes"
>;
export type ItemPatch = Partial<ActivityFields>;
