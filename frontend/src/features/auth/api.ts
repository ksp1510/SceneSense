import { apiRequest } from "@/lib/api/client";
import { authResponseSchema, userSchema, type AuthResponse, type User } from "./types";

export function register(input: { email: string; password: string; displayName: string }) {
  return apiRequest("/auth/register", { method: "POST", body: input, auth: false });
}

export function login(input: { email: string; password: string }): Promise<AuthResponse> {
  return apiRequest("/auth/login", {
    method: "POST",
    body: input,
    auth: false,
    schema: authResponseSchema,
  });
}

/** Exchanges the httpOnly refresh cookie for a new access token (and a rotated cookie). */
export function refresh(): Promise<AuthResponse> {
  return apiRequest("/auth/refresh", { method: "POST", auth: false, schema: authResponseSchema });
}

export function logout() {
  return apiRequest("/auth/logout", { method: "POST", auth: false });
}

export function getMe(): Promise<User> {
  return apiRequest("/users/me", { schema: userSchema });
}
