"use client";

import { usePathname, useRouter } from "next/navigation";
import { useEffect, type ReactNode } from "react";
import { FullScreenStatus } from "@/components/common/full-screen-status";
import { Button } from "@/components/ui/button";
import { userMessage } from "@/lib/api/errors";
import { useSession } from "../hooks";
import { loginPath } from "../return-to";

/**
 * Shows the signed-in area only once a session exists, and sends signed-out visitors to the
 * sign-in page. This is a UX gate: the API enforces authorisation on every request.
 */
export function AuthGuard({ children }: { children: ReactNode }) {
  const session = useSession();
  const router = useRouter();
  const pathname = usePathname();
  const signedOut = session.isSuccess && session.data === null;

  useEffect(() => {
    if (signedOut) {
      router.replace(loginPath(pathname));
    }
  }, [signedOut, pathname, router]);

  if (session.isPending) {
    return <FullScreenStatus title="Restoring your session" busy />;
  }
  if (session.isError) {
    return (
      <FullScreenStatus
        title="Can't reach SceneSense"
        description={userMessage(session.error)}
        action={
          <Button variant="outline" onClick={() => session.refetch()}>
            Try again
          </Button>
        }
      />
    );
  }
  if (signedOut) {
    return <FullScreenStatus title="Redirecting to sign in" busy />;
  }
  return <>{children}</>;
}
