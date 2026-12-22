import { api, type Schema } from "./client";
export const createTrip = (data: Schema["CreateTripRequest"]) =>
  api<Schema["Trip"]>("/trips", "POST", data);
export const getTrip = (id: string) => api<Schema["Trip"]>("/trips/" + id);
export const generate = (id: string) =>
  api<Schema["AiJobAccepted"]>("/trips/" + id + "/ai/generate", "POST");
export const getJob = (id: string) => api<Schema["AiJob"]>("/ai-jobs/" + id);
