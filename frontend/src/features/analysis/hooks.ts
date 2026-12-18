"use client";

import { useMutation } from "@tanstack/react-query";
import { useCallback, useEffect, useRef } from "react";
import { createSceneAnalysis } from "./api";

function isAbort(error: unknown): boolean {
  return (
    typeof error === "object" && error !== null && "name" in error && error.name === "AbortError"
  );
}

/**
 * Analyses one frame. Never retried automatically, because each attempt is a paid model call.
 * The request is aborted by cancel(), by reset() and when the component unmounts, so leaving the
 * screen doesn't leave an upload running.
 */
export function useAnalyzeFrame() {
  const controller = useRef<AbortController | null>(null);
  const mutation = useMutation({
    mutationFn: (input: { image: Blob; additionalContext?: string; thumbnail?: Blob }) => {
      controller.current?.abort();
      const next = new AbortController();
      controller.current = next;
      return createSceneAnalysis({ ...input, signal: next.signal });
    },
    retry: false,
  });
  const { reset: resetMutation } = mutation;

  const cancel = useCallback(() => {
    controller.current?.abort();
    controller.current = null;
    resetMutation();
  }, [resetMutation]);

  useEffect(() => () => controller.current?.abort(), []);

  return {
    analyze: mutation.mutate,
    cancel,
    reset: cancel,
    pending: mutation.isPending,
    result: mutation.data ?? null,
    // A cancelled request is not an error to show.
    error: mutation.isError && !isAbort(mutation.error) ? mutation.error : null,
    lastInput: mutation.variables ?? null,
  };
}
