import { api, type Schema } from "./client";
function input(data: Schema["Itinerary"]): Schema["ItineraryInput"] {
  const item = ({ place, ...fields }: Schema["Item"]): Schema["ItemInput"] => ({
    item_id: fields.item_id,
    type: fields.type,
    place_id: place?.place_id,
    ...Object.fromEntries(
      Object.entries(fields).filter(([, value]) => value !== null),
    ),
  });
  return {
    days: data.days.map((d) => ({
      day_id: d.day_id,
      theme: d.theme ?? undefined,
      hotel_place_id: d.hotel?.place_id,
      hotel_notes: d.hotel_notes ?? undefined,
      items: d.items.map(item),
    })),
    unscheduled: data.unscheduled.map(item),
  };
}
export const saveTrip = (
  id: string,
  version: number,
  data: Schema["Itinerary"],
) =>
  api<Schema["SaveItineraryResponse"]>("/trips/" + id + "/itinerary", "PUT", {
    ...input(data),
    version,
  });
export const ask = (
  id: string,
  messages: Schema["ChatMessage"][],
  data: Schema["Itinerary"],
) =>
  api<Schema["AiJobAccepted"]>("/trips/" + id + "/ai/chat", "POST", {
    messages: messages.slice(-10),
    itinerary: input(data),
  });
