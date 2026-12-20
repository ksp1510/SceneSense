import { z } from "zod";

/** Codes the API can return (docs/API-SPECIFICATION.md), plus client-side NETWORK_ERROR. */
export type ErrorCode =
  | "VALIDATION_FAILED"
  | "MALFORMED_REQUEST"
  | "AUTHENTICATION_REQUIRED"
  | "INVALID_CREDENTIALS"
  | "TOKEN_EXPIRED"
  | "TOKEN_INVALID"
  | "ACCESS_DENIED"
  | "RESOURCE_NOT_FOUND"
  | "METHOD_NOT_ALLOWED"
  | "CONFLICT"
  | "PAYLOAD_TOO_LARGE"
  | "UNSUPPORTED_MEDIA_TYPE"
  | "RATE_LIMITED"
  | "ANALYSIS_REFUSED"
  | "ANALYSIS_FAILED"
  | "ANALYSIS_UNAVAILABLE"
  | "ANALYSIS_TIMEOUT"
  | "ANSWER_REFUSED"
  | "ANSWER_FAILED"
  | "ANSWER_UNAVAILABLE"
  | "ANSWER_TIMEOUT"
  | "REGISTRATION_DISABLED"
  | "SERVICE_UNAVAILABLE"
  | "INTERNAL_ERROR"
  | "NETWORK_ERROR"
  | "UNEXPECTED_RESPONSE";

export interface FieldError {
  field: string;
  message: string;
}

const problemSchema = z.object({
  status: z.number().int(),
  title: z.string().optional(),
  detail: z.string().nullish(),
  code: z.string(),
  details: z.array(z.object({ field: z.string(), message: z.string() })).default([]),
  traceId: z.string().nullish(),
});

export class ApiError extends Error {
  readonly status: number;
  readonly code: ErrorCode;
  readonly fieldErrors: FieldError[];
  readonly traceId: string | null;
  readonly retryAfterSeconds: number | null;

  constructor(options: {
    status: number;
    code: ErrorCode;
    message: string;
    fieldErrors?: FieldError[];
    traceId?: string | null;
    retryAfterSeconds?: number | null;
  }) {
    super(options.message);
    this.name = "ApiError";
    this.status = options.status;
    this.code = options.code;
    this.fieldErrors = options.fieldErrors ?? [];
    this.traceId = options.traceId ?? null;
    this.retryAfterSeconds = options.retryAfterSeconds ?? null;
  }

  /** True when the server could not be reached or answered with a 5xx. */
  get isUnavailable(): boolean {
    return this.code === "NETWORK_ERROR" || this.status >= 500;
  }
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

/** Turns a failed response into an ApiError, tolerating bodies that are not problem details. */
export async function parseErrorResponse(response: Response): Promise<ApiError> {
  const retryAfter = Number(response.headers.get("Retry-After"));
  const retryAfterSeconds = Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : null;
  let body: unknown = null;
  try {
    body = await response.json();
  } catch {
    // Not JSON: a proxy error page, for example.
  }
  const problem = problemSchema.safeParse(body);
  if (problem.success) {
    return new ApiError({
      status: problem.data.status,
      code: problem.data.code as ErrorCode,
      message: problem.data.detail ?? problem.data.title ?? "Request failed.",
      fieldErrors: problem.data.details,
      traceId: problem.data.traceId ?? response.headers.get("X-Request-Id"),
      retryAfterSeconds,
    });
  }
  return new ApiError({
    status: response.status,
    code: response.status >= 500 ? "SERVICE_UNAVAILABLE" : "UNEXPECTED_RESPONSE",
    message:
      response.status >= 500
        ? "SceneSense is temporarily unavailable. Please try again shortly."
        : `Unexpected response (${response.status}).`,
    traceId: response.headers.get("X-Request-Id"),
    retryAfterSeconds,
  });
}

export function networkError(): ApiError {
  return new ApiError({
    status: 0,
    code: "NETWORK_ERROR",
    message: "Can't reach SceneSense. Check your connection and try again.",
  });
}

/** A message suitable for showing to the user for any thrown value. */
export function userMessage(error: unknown): string {
  if (isApiError(error)) {
    return error.message;
  }
  return "Something went wrong. Please try again.";
}
