import { isApiError } from "@/lib/api/errors";

export interface AnalysisFailure {
  title: string;
  /** For the user. Server messages for analysis errors are written for users already. */
  message: string;
  /** Sending the same frame again may work. */
  canRetry: boolean;
  /** Seconds to wait before retrying, when the server said. */
  retryAfterSeconds: number | null;
}

/** What to tell the user, and which actions to offer, when an analysis fails. */
export function describeAnalysisFailure(error: unknown): AnalysisFailure {
  if (!isApiError(error)) {
    return {
      title: "Analysis failed",
      message: "Something went wrong. Please try again.",
      canRetry: true,
      retryAfterSeconds: null,
    };
  }
  const base = { message: error.message, retryAfterSeconds: error.retryAfterSeconds };
  switch (error.code) {
    case "ANALYSIS_REFUSED":
      // The same frame will be refused again: offer only a retake.
      return { ...base, title: "This frame couldn't be analysed", canRetry: false };
    case "ANALYSIS_FAILED":
      return { ...base, title: "Analysis didn't finish", canRetry: true };
    case "ANALYSIS_TIMEOUT":
      return { ...base, title: "Analysis took too long", canRetry: true };
    case "ANALYSIS_UNAVAILABLE":
      return { ...base, title: "Analysis unavailable", canRetry: true };
    case "RATE_LIMITED":
      return {
        ...base,
        title: "Analysis limit reached",
        message: "You've used your scene analyses for now.",
        canRetry: true,
      };
    case "PAYLOAD_TOO_LARGE":
    case "UNSUPPORTED_MEDIA_TYPE":
    case "VALIDATION_FAILED":
      return {
        ...base,
        title: "This frame can't be sent",
        message: error.fieldErrors[0]?.message ?? error.message,
        canRetry: false,
      };
    case "NETWORK_ERROR":
      return { ...base, title: "No connection", canRetry: true };
    default:
      return { ...base, title: "Analysis failed", canRetry: error.isUnavailable };
  }
}

/** "30 seconds", "2 minutes", "1 hour". */
export function formatWait(seconds: number): string {
  if (seconds < 90) {
    return `${Math.max(1, Math.round(seconds))} seconds`;
  }
  if (seconds < 59.5 * 60) {
    return `${Math.round(seconds / 60)} minutes`;
  }
  const hours = Math.round(seconds / 3600);
  return hours === 1 ? "1 hour" : `${hours} hours`;
}
