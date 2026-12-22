import { api, type Schema } from "./client";
// TODO(contract): Group 1 to confirm session endpoints.
export const currentUser = () => api<Schema["User"]>("/auth/me");
export const authenticate = (data: Schema["SignInRequest"], signup: boolean) =>
  api<Schema["User"]>(signup ? "/auth/signup" : "/auth/signin", "POST", data);
