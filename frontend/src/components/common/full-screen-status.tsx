import { Aperture } from "lucide-react";
import type { ReactNode } from "react";

/** Centred status used while the session loads or when the API cannot be reached. */
export function FullScreenStatus({
  title,
  description,
  action,
  busy = false,
}: {
  title: string;
  description?: string;
  action?: ReactNode;
  busy?: boolean;
}) {
  return (
    <div
      className="flex min-h-dvh flex-col items-center justify-center gap-4 p-6 text-center"
      role={busy ? "status" : undefined}
      aria-live="polite"
    >
      <Aperture
        className={`size-10 text-primary ${busy ? "[animation-duration:2.4s] motion-safe:animate-spin" : ""}`}
        aria-hidden
      />
      <div className="grid gap-1">
        <h1 className="text-lg font-semibold">{title}</h1>
        {description ? (
          <p className="max-w-sm text-sm text-muted-foreground">{description}</p>
        ) : null}
      </div>
      {action}
    </div>
  );
}
