import { HttpResponse } from "msw";
import type { User } from "@/features/auth/types";

/** Mock data for tests only. */
export const testUser: User = {
  id: "u-1",
  email: "ada@example.com",
  displayName: "Ada",
  roles: ["USER"],
  preferences: { experienceLevel: "BEGINNER", preferredUnits: "METRIC" },
  createdAt: "2026-12-01T10:00:00Z",
};

export function authResponse(token = "access-1", user: User = testUser) {
  return { accessToken: token, tokenType: "Bearer", expiresIn: 900, user };
}

export function problem(
  status: number,
  code: string,
  detail: string,
  details: { field: string; message: string }[] = [],
) {
  return HttpResponse.json(
    {
      type: `https://scenesense.app/problems/${code.toLowerCase()}`,
      title: code,
      status,
      detail,
      code,
      timestamp: "2026-12-10T10:00:00Z",
      details,
      traceId: "trace-1",
    },
    { status, headers: { "Content-Type": "application/problem+json" } },
  );
}
