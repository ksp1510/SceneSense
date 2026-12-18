"use client";

import { useCallback } from "react";

/**
 * Shows a Blob as an image. The object URL is made when the image mounts and revoked when it
 * unmounts or the Blob changes, so nothing outlives the element.
 */
export function BlobImage({
  blob,
  alt,
  className,
}: {
  blob: Blob;
  alt: string;
  className?: string;
}) {
  const ref = useCallback(
    (img: HTMLImageElement | null) => {
      if (!img) {
        return;
      }
      const url = URL.createObjectURL(blob);
      img.src = url;
      return () => URL.revokeObjectURL(url);
    },
    [blob],
  );
  // eslint-disable-next-line @next/next/no-img-element -- a blob URL
  return <img ref={ref} alt={alt} className={className} />;
}
