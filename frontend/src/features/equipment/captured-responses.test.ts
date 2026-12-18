import { describe, expect, it } from "vitest";
import { z } from "zod";
import cameraDetail from "@/test/captured/camera-r6-mark-ii.json";
import cameras from "@/test/captured/cameras-canon.json";
import equipmentList from "@/test/captured/equipment-list.json";
import lensDetail from "@/test/captured/lens-rf24-105.json";
import lenses from "@/test/captured/lenses-for-r6-mark-ii.json";
import manufacturers from "@/test/captured/manufacturers.json";
import savedKitRecommendation from "@/test/captured/saved-kit-no-meter.json";
import { recommendationSchema } from "@/features/recommendations/schemas";
import {
  cameraSummarySchema,
  catalogueDetailSchema,
  kitSchema,
  lensSummarySchema,
  manufacturerSchema,
} from "./schemas";

/** Real backend responses (src/test/captured/README.md) against the web app's schemas. */
describe("captured catalogue and saved-equipment responses", () => {
  it("parses the catalogue", () => {
    expect(z.array(manufacturerSchema).parse(manufacturers)).toHaveLength(7);
    expect(z.array(cameraSummarySchema).parse(cameras).length).toBeGreaterThan(0);
    const fits = z.array(lensSummarySchema).parse(lenses);
    expect(fits.every((l) => l.cropMode !== null)).toBe(true);
    expect(catalogueDetailSchema.parse(cameraDetail).sources.length).toBeGreaterThan(0);
    expect(catalogueDetailSchema.parse(lensDetail).sources.length).toBeGreaterThan(0);
  });

  it("parses kits, including values the user left out", () => {
    const kits = z.array(kitSchema).parse(equipmentList);
    expect(kits).toHaveLength(2);
    const own = kits.find((k) => k.camera.userEntered !== null);
    expect(own?.camera.userEntered?.faceEyeDetection).toBe(false);
    expect(own?.camera.userEntered?.stabilisation.presence).toBe("UNKNOWN");
    expect(kits[0].lenses[0].focalLengthMaximumMm).toBeGreaterThan(0);
  });

  it("parses a recommendation for a saved kit", () => {
    const parsed = recommendationSchema.parse(savedKitRecommendation);
    expect(parsed.equipment.cameraSource).toBe("MANUFACTURER_UNVERIFIED");
    // A catalogue camera: the maker's own names for the named settings, unverified for now.
    const mode = parsed.settings.find((s) => s.setting === "SHOOTING_MODE");
    expect(mode?.manufacturerTerm).toMatchObject({ name: "Av", verification: "UNVERIFIED" });
    const aperture = parsed.settings.find((s) => s.setting === "APERTURE");
    expect(aperture?.manufacturerTerm).toBeNull();
  });
});
