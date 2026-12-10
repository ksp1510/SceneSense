import { registerTokenRefresher } from "@/lib/api/client";
import { isApiError } from "@/lib/api/errors";
import { endSession, getAccessToken, setAccessToken } from "@/lib/api/token-store";
import * as authApi from "./api";
import type { User } from "./types";

const LOCK_NAME = "scenesense-session-refresh";

let inFlight: Promise<User | null> | null = null;

/**
 * Restores or extends the session from the refresh cookie. Returns the user, or null when there
 * is no valid session.
 *
 * Single-flight: concurrent callers in this tab share one request. Across tabs, the Web Locks API
 * serialises refreshes, because the server revokes every session in a family when a rotated
 * refresh token is presented twice (ADR-0002); two tabs refreshing at the same moment would
 * otherwise sign the user out.
 */
export function refreshSession(): Promise<User | null> {
  if (!inFlight) {
    inFlight = withCrossTabLock(doRefresh).finally(() => {
      inFlight = null;
    });
  }
  return inFlight;
}

async function doRefresh(): Promise<User | null> {
  try {
    const response = await authApi.refresh();
    setAccessToken(response.accessToken);
    return response.user;
  } catch (error) {
    if (isApiError(error) && (error.code === "TOKEN_INVALID" || error.status === 401)) {
      setAccessToken(null);
      return null;
    }
    throw error;
  }
}

function withCrossTabLock<T>(fn: () => Promise<T>): Promise<T> {
  if (typeof navigator !== "undefined" && navigator.locks?.request) {
    return navigator.locks.request(LOCK_NAME, fn) as Promise<T>;
  }
  return fn();
}

/** The current user, restoring the session first when this tab has no access token. */
export async function loadSession(): Promise<User | null> {
  if (!getAccessToken()) {
    return refreshSession();
  }
  try {
    return await authApi.getMe();
  } catch (error) {
    if (isApiError(error) && (error.code === "TOKEN_INVALID" || error.status === 401)) {
      setAccessToken(null);
      return null;
    }
    throw error;
  }
}

/** Lets the API client refresh an expired access token transparently. */
registerTokenRefresher(async () => {
  const user = await refreshSession();
  if (!user) {
    endSession();
    return false;
  }
  return true;
});
