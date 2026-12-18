import Link from "next/link";
import { isApiError, userMessage } from "@/lib/api/errors";

/** A missing analysis or saved recommendation: deleted, someone else's, or a broken link. */
export function LoadProblem({ error, what }: { error: unknown; what: string }) {
  // No error means there was nothing to look up (a link without an id).
  const missing = error === null || (isApiError(error) && error.code === "RESOURCE_NOT_FOUND");
  return (
    <div className="grid gap-3 text-sm">
      <p role="alert" className={missing ? undefined : "text-destructive"}>
        {missing
          ? `This ${what} isn't in your history. It may have been deleted.`
          : userMessage(error)}
      </p>
      <Link href="/history" className="underline underline-offset-4">
        Back to History
      </Link>
    </div>
  );
}
