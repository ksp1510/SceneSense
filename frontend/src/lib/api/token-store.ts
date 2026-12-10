/**
 * Holds the access token in memory only (never in localStorage or cookies readable by scripts),
 * so an XSS payload cannot read a long-lived credential. A page reload loses the token; the
 * session is restored from the httpOnly refresh cookie (ADR-0002).
 */
let accessToken: string | null = null;
const sessionEndedListeners = new Set<() => void>();

export function getAccessToken(): string | null {
  return accessToken;
}

export function setAccessToken(token: string | null): void {
  accessToken = token;
}

/** Called when the server says the session can no longer be refreshed. */
export function endSession(): void {
  accessToken = null;
  sessionEndedListeners.forEach((listener) => listener());
}

export function onSessionEnded(listener: () => void): () => void {
  sessionEndedListeners.add(listener);
  return () => sessionEndedListeners.delete(listener);
}
