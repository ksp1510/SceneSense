"use client";

import { ImageOff } from "lucide-react";
import { BlobImage } from "@/components/common/blob-image";
import { useThumbnail } from "../hooks";

/** An analysis's thumbnail, or a placeholder when none was kept. */
export function HistoryThumbnail({
  analysisId,
  hasThumbnail,
  className = "size-16",
  alt = "",
}: {
  analysisId: string;
  hasThumbnail: boolean;
  className?: string;
  alt?: string;
}) {
  const blob = useThumbnail(analysisId, hasThumbnail);
  if (blob) {
    return (
      <BlobImage
        blob={blob}
        alt={alt}
        className={`${className} shrink-0 rounded-lg bg-black object-cover`}
      />
    );
  }
  return (
    <div
      aria-hidden
      className={`${className} grid shrink-0 place-items-center rounded-lg border border-border bg-background text-muted-foreground`}
    >
      <ImageOff className="size-5" />
    </div>
  );
}
