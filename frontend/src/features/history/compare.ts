import { settingLabels, statusLabels } from "@/features/recommendations/labels";
import type { Recommendation } from "@/features/recommendations/schemas";

export interface CompareRow {
  key: string;
  label: string;
  /** What each recommendation shows; null when it has no such value. */
  a: string | null;
  b: string | null;
  differs: boolean;
}

/** A setting as shown on its card: the value, plus its status when it isn't a plain value. */
function settingText(setting: Recommendation["settings"][number]): string {
  const status = statusLabels[setting.status];
  return status ? `${setting.display} (${status})` : setting.display;
}

function row(key: string, label: string, a: string | null, b: string | null): CompareRow {
  return { key, label, a, b, differs: a !== b };
}

/**
 * Two saved recommendations, value by value, in the order the results screen shows them
 * (PHASE-7-PLAN §5, Compare). Only what the engine returned is compared; nothing is recalculated.
 */
export function compareRecommendations(a: Recommendation, b: Recommendation): CompareRow[] {
  const focal = (r: Recommendation) =>
    r.equipment.focalLengthMm === null ? null : `${r.equipment.focalLengthMm} mm`;
  const metered = (r: Recommendation) =>
    r.meteredExposure
      ? `${r.meteredExposure.aperture}, ${r.meteredExposure.shutter}, ${r.meteredExposure.iso}`
      : null;
  const rows: CompareRow[] = [
    row("camera", "Camera", a.equipment.cameraName, b.equipment.cameraName),
    row("lens", "Lens", a.equipment.lensName, b.equipment.lensName),
    row("focal", "Focal length", focal(a), focal(b)),
    row("meter", "From your meter reading", metered(a), metered(b)),
  ];

  // Settings in the order of the first, then any only the second has.
  const order = [...a.settings, ...b.settings]
    .map((s) => s.setting)
    .filter((name, index, all) => all.indexOf(name) === index);
  for (const name of order) {
    const sa = a.settings.find((s) => s.setting === name);
    const sb = b.settings.find((s) => s.setting === name);
    rows.push(
      row(
        `setting-${name}`,
        settingLabels[name],
        sa ? settingText(sa) : null,
        sb ? settingText(sb) : null,
      ),
    );
  }

  const floor = (r: Recommendation) =>
    r.shutterFloor
      ? `${r.shutterFloor.display}${r.shutterFloor.handheldOnly ? " (handheld)" : ""}`
      : null;
  rows.push(row("shutter-floor", "Slowest shutter speed", floor(a), floor(b)));
  rows.push(
    row(
      "shutter-target",
      "Shutter speed for the blur",
      a.shutterTarget?.display ?? null,
      b.shutterTarget?.display ?? null,
    ),
  );
  const warnings = (r: Recommendation) =>
    r.warnings.length === 0 ? null : r.warnings.map((w) => w.message).join(" ");
  rows.push(row("warnings", "Warnings", warnings(a), warnings(b)));

  // A value neither has is noise.
  return rows.filter((r) => r.a !== null || r.b !== null);
}
