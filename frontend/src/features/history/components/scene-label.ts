import { sceneCategoryLabels } from "@/features/analysis/labels";

/** A history item's scene category for display; unknown values show as sent. */
export function sceneLabel(category: string): string {
  return (sceneCategoryLabels as Record<string, string>)[category] ?? category;
}
