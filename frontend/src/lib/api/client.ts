import type { z } from "zod";
import { ApiError, networkError, parseErrorResponse } from "./errors";
import { getAccessToken } from "./token-store";

export const API_BASE = "/api/v1";

export interface RequestOptions<T> {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  /** JSON-serialised, except FormData, which is sent as multipart/form-data. */
  body?: unknown;
  /** Validates the response body. Omit for responses without a body. */
  schema?: z.ZodType<T>;
  /** Return the body as a Blob (images) instead of parsing JSON. */
  blob?: boolean;
  /** Attach the access token and refresh it once if it has expired. Default true. */
  auth?: boolean;
  signal?: AbortSignal;
}

/**
 * Refreshes the access token. Provided by the auth feature (features/auth/session.ts) to keep
 * this module free of auth endpoint details. Resolves true when a new token is available.
 */
type Refresher = () => Promise<boolean>;
let refresher: Refresher | null = null;

export function registerTokenRefresher(fn: Refresher): void {
  refresher = fn;
}

export async function apiRequest<T = void>(
  path: string,
  options: RequestOptions<T> = {},
): Promise<T> {
  const auth = options.auth ?? true;
  try {
    return await send(path, options, auth);
  } catch (error) {
    if (auth && error instanceof ApiError && error.code === "TOKEN_EXPIRED" && refresher) {
      const refreshed = await refresher();
      if (refreshed) {
        return send(path, options, auth);
      }
    }
    throw error;
  }
}

async function send<T>(path: string, options: RequestOptions<T>, auth: boolean): Promise<T> {
  const headers = new Headers({
    Accept: options.blob ? "*/*" : "application/json, application/problem+json",
  });
  const multipart = options.body instanceof FormData;
  // For FormData the browser sets multipart/form-data with its boundary; setting it here would
  // drop the boundary.
  if (options.body !== undefined && !multipart) {
    headers.set("Content-Type", "application/json");
  }
  const token = getAccessToken();
  if (auth && token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      method: options.method ?? "GET",
      headers,
      body:
        options.body === undefined
          ? undefined
          : multipart
            ? (options.body as FormData)
            : JSON.stringify(options.body),
      credentials: "same-origin",
      cache: "no-store",
      signal: options.signal,
    });
  } catch (error) {
    // Checked on the signal: an AbortError can come from another realm (a worker, a polyfill or
    // the test environment), where instanceof DOMException is false.
    if (options.signal?.aborted || (error instanceof Error && error.name === "AbortError")) {
      throw error;
    }
    throw networkError();
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }
  if (options.blob) {
    return (await response.blob()) as T;
  }
  if (!options.schema) {
    return undefined as T;
  }
  const json: unknown = await response.json().catch(() => null);
  const parsed = options.schema.safeParse(json);
  if (!parsed.success) {
    throw new ApiError({
      status: response.status,
      code: "UNEXPECTED_RESPONSE",
      message: "SceneSense returned a response this app does not understand. Try reloading.",
      traceId: response.headers.get("X-Request-Id"),
    });
  }
  return parsed.data;
}
