import type { components } from "./generated";
export type Schema = components["schemas"];
export const mockEnabled =
  process.env.NODE_ENV === "development" &&
  process.env.NEXT_PUBLIC_USE_MOCK === "true";
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public details?: unknown,
  ) {
    super(message);
  }
}
async function request(
  path: string,
  method = "GET",
  body?: unknown,
): Promise<Response> {
  const headers = new Headers();
  if (method !== "GET") {
    const token = document.cookie
      .split("; ")
      .find((c) => c.startsWith("XSRF-TOKEN="))
      ?.slice("XSRF-TOKEN=".length);
    if (!token) throw new Error("Session expired. Reload this page.");
    headers.set("X-XSRF-TOKEN", decodeURIComponent(token));
  }
  if (body !== undefined) headers.set("Content-Type", "application/json");
  const response = await fetch("/api/v1" + path, {
    method,
    headers,
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    const data = (await response.json().catch(() => null)) as
      Schema["ErrorResponse"] | null;
    throw new ApiError(
      response.status,
      data?.error?.code ?? "HTTP_ERROR",
      data?.error?.message ?? "Unable to reach the travel service.",
      data?.error?.details,
    );
  }
  return response;
}

export async function initializeCsrf() {
  await request("/auth/csrf");
}

export async function api<T>(
  path: string,
  method = "GET",
  body?: unknown,
): Promise<T> {
  const response = await request(path, method, body);
  return response.json();
}
