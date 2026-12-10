"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { setAccessToken } from "@/lib/api/token-store";
import { isApiError } from "@/lib/api/errors";
import * as authApi from "./api";
import { loadSession } from "./session";
import type { User } from "./types";

export const sessionQueryKey = ["session"] as const;

/** The signed-in user (data), null when signed out, or an error when the API is unreachable. */
export function useSession() {
  return useQuery<User | null>({
    queryKey: sessionQueryKey,
    queryFn: loadSession,
    staleTime: 5 * 60 * 1000,
    retry: (failureCount, error) =>
      failureCount < 2 && isApiError(error) && error.code === "NETWORK_ERROR",
    refetchOnWindowFocus: false,
  });
}

export function useLogin() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: authApi.login,
    onSuccess: (response) => {
      setAccessToken(response.accessToken);
      queryClient.setQueryData(sessionQueryKey, response.user);
    },
  });
}

/**
 * Registers, then signs in with the same credentials. The API answers registration identically
 * whether or not the email already has an account, so a failed sign-in here may mean the email
 * was already registered with another password.
 */
export function useRegister() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: { email: string; password: string; displayName: string }) => {
      await authApi.register(input);
      return authApi.login({ email: input.email, password: input.password });
    },
    onSuccess: (response) => {
      setAccessToken(response.accessToken);
      queryClient.setQueryData(sessionQueryKey, response.user);
    },
  });
}

export function useLogout() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      try {
        await authApi.logout();
      } finally {
        // Sign out locally even if the server could not be reached.
        setAccessToken(null);
      }
    },
    onSettled: () => {
      queryClient.clear();
      queryClient.setQueryData(sessionQueryKey, null);
    },
  });
}
