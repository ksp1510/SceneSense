import { AlertCircle, RefreshCw } from "lucide-react";
import { Button } from "@/components/ui/button";
import { describeAnalysisFailure, formatWait } from "../analysis-errors";

/** A failed analysis, with the actions that can help. Retake and Discard stay below it. */
export function AnalysisError({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  const failure = describeAnalysisFailure(error);
  return (
    <div
      role="alert"
      className="grid gap-3 rounded-xl border border-destructive/40 bg-destructive/10 p-4"
    >
      <div className="flex items-start gap-2 text-sm">
        <AlertCircle className="mt-0.5 size-4 shrink-0 text-destructive" aria-hidden />
        <div className="grid gap-1">
          <p className="font-medium text-destructive">{failure.title}</p>
          <p>{failure.message}</p>
          {failure.retryAfterSeconds ? (
            <p className="text-muted-foreground">
              Try again in about {formatWait(failure.retryAfterSeconds)}.
            </p>
          ) : null}
          {!failure.canRetry ? (
            <p className="text-muted-foreground">Retake the frame to try again.</p>
          ) : null}
        </div>
      </div>
      {failure.canRetry ? (
        <Button className="h-11" onClick={onRetry}>
          <RefreshCw aria-hidden />
          Try again
        </Button>
      ) : null}
    </div>
  );
}
