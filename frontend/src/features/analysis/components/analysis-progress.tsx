import { LoaderCircle, X } from "lucide-react";
import { Button } from "@/components/ui/button";

/** Shown while the frame is being analysed. */
export function AnalysisProgress({ onCancel }: { onCancel: () => void }) {
  return (
    <div className="grid gap-3 rounded-xl border border-border bg-card p-4">
      <div role="status" className="flex items-start gap-3">
        <LoaderCircle
          className="mt-0.5 size-5 shrink-0 text-primary motion-safe:animate-spin"
          aria-hidden
        />
        <div className="grid gap-1">
          <p className="text-sm font-medium">Analysing the scene…</p>
          <p className="text-sm text-muted-foreground">This usually takes 10–20 seconds.</p>
        </div>
      </div>
      <Button variant="outline" className="h-11" onClick={onCancel}>
        <X aria-hidden />
        Cancel
      </Button>
    </div>
  );
}
