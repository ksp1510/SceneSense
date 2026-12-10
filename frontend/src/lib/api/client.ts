import type { z } from "zod";
import { ApiError, networkError, parseErrorResponse } from "./errors";
import { getAccessToken } from "./token-store";

export const API_BASE = "/api/v1";

export interface RequestOptions<T> {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  /** Validates the response body. Omit for responses without a body. */
  schema?: z.ZodType<T>;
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
  const headers = new Headers({ Accept: "application/json, application/problem+json" });
  if (options.body !== undefined) {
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
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: "same-origin",
      cache: "no-store",
      signal: options.signal,
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === "AbortError") {
      throw error;
    }
    throw networkError();
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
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
