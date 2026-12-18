import { describe, expect, it } from "vitest";
import type { Recommendation } from "@/features/recommendations/schemas";
import { testRecommendation } from "@/test/fixtures";
import { compareRecommendations } from "./compare";

const base = testRecommendation as Recommendation;

function withSetting(
  r: Recommendation,
  name: Recommendation["settings"][number]["setting"],
  patch: Partial<Recommendation["settings"][number]>,
): Recommendation {
  return {
    ...r,
    settings: r.settings.map((s) => (s.setting === name ? { ...s, ...patch } : s)),
  };
}

describe("compareRecommendations", () => {
  it("finds no differences between identical recommendations", () => {
    const rows = compareRecommendations(base, base);
    expect(rows.length).toBeGreaterThan(base.settings.length);
    expect(rows.every((r) => !r.differs)).toBe(true);
  });

  it("marks the settings that differ, keeping the results screen's order", () => {
    const other = withSetting(base, "APERTURE", { display: "f/2.8" });
    const rows = compareRecommendations(base, other);
    const differing = rows.filter((r) => r.differs);
    expect(differing.map((r) => r.label)).toEqual(["Aperture"]);
    expect(differing[0].b).toBe("f/2.8");
    const settingRows = rows.filter((r) => r.key.startsWith("setting-"));
    expect(settingRows.map((r) => r.key)).toEqual(base.settings.map((s) => `setting-${s.setting}`));
  });

  it("treats a change of status as a difference even with the same text", () => {
    const shutter = base.settings.find((s) => s.setting === "SHUTTER_SPEED")!;
    const other = withSetting(base, "SHUTTER_SPEED", { status: "REQUIRES_METERING" });
    const row = compareRecommendations(base, other).find((r) => r.key === "setting-SHUTTER_SPEED")!;
    expect(row.differs).toBe(shutter.status !== "REQUIRES_METERING");
    expect(row.b).toContain("Needs your meter reading");
  });

  it("compares equipment, focal length and the meter reading, and drops rows neither has", () => {
    const other: Recommendation = {
      ...base,
      equipment: { ...base.equipment, lensName: "Generic 50 mm f/1.8 prime", focalLengthMm: 50 },
      meteredExposure: { aperture: "f/8", shutter: "1/250 s", iso: "ISO 100", ev100: 14 },
    };
    const rows = compareRecommendations({ ...base, meteredExposure: null }, other);
    const byKey = Object.fromEntries(rows.map((r) => [r.key, r]));
    expect(byKey.lens.differs).toBe(true);
    expect(byKey.focal).toMatchObject({
      a: base.equipment.focalLengthMm === null ? null : expect.any(String),
      b: "50 mm",
    });
    expect(byKey.meter).toMatchObject({ a: null, b: "f/8, 1/250 s, ISO 100", differs: true });
    expect(byKey.camera.differs).toBe(false);
    expect(rows.find((r) => r.key === "shutter-target")).toBeUndefined();
  });

  it("shows a setting only one of them has", () => {
    const fewer: Recommendation = {
      ...base,
      settings: base.settings.filter((s) => s.setting !== "ISO"),
    };
    const row = compareRecommendations(fewer, base).find((r) => r.key === "setting-ISO")!;
    expect(row).toMatchObject({ a: null, differs: true });
  });
});
