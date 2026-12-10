"use client";

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useEffect, useState, type ReactNode } from "react";
import { sessionQueryKey } from "@/features/auth/hooks";
// Registers the token refresher with the API client.
import "@/features/auth/session";
import { onSessionEnded } from "@/lib/api/token-store";

export function AppProviders({ children }: { children: ReactNode }) {
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: { retry: false, refetchOnWindowFocus: false },
          mutations: { retry: false },
        },
      }),
  );

  // When a refresh fails mid-session, mark the user signed out; the AuthGuard redirects.
  useEffect(
    () =>
      onSessionEnded(() => {
        queryClient.setQueryData(sessionQueryKey, null);
      }),
    [queryClient],
  );

  return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
}
