"use client";

import { useState, type ReactNode } from "react";
import { Button } from "@/components/ui/button";

/**
 * A Delete button that asks first, inline (no browser dialog). The question names what goes and
 * says it can't be undone.
 */
export function ConfirmDelete({
  label = "Delete",
  question,
  confirmLabel = "Delete permanently",
  pending,
  onConfirm,
  className = "h-9",
}: {
  label?: ReactNode;
  question: ReactNode;
  confirmLabel?: string;
  pending: boolean;
  onConfirm: () => void;
  className?: string;
}) {
  const [confirming, setConfirming] = useState(false);
  if (!confirming) {
    return (
      <Button variant="outline" className={className} onClick={() => setConfirming(true)}>
        {label}
      </Button>
    );
  }
  return (
    <div role="group" aria-label="Confirm deletion" className="grid gap-2 text-sm">
      <p>{question}</p>
      <div className="flex flex-wrap gap-2">
        <Button variant="destructive" className="h-9" disabled={pending} onClick={onConfirm}>
          {pending ? "Deleting…" : confirmLabel}
        </Button>
        <Button variant="outline" className="h-9" onClick={() => setConfirming(false)}>
          Keep it
        </Button>
      </div>
    </div>
  );
}
