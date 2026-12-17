import { describe, expect, it } from "vitest";
import { z } from "zod";
import birdMeter from "@/test/captured/bird-generic-meter.json";
import birdNoMeter from "@/test/captured/bird-generic-no-meter.json";
import genericNoMeter from "@/test/captured/generic-no-meter.json";
import genericProfiles from "@/test/captured/generic-profiles.json";
import intents from "@/test/captured/intents.json";
import ownGearMeter from "@/test/captured/own-gear-meter.json";
import { genericProfileSchema, intentSchema, recommendationSchema } from "./schemas";

/** Real backend responses (src/test/captured/README.md) against the web app's schemas. */
describe("captured API responses", () => {
  const recommendations = { genericNoMeter, ownGearMeter, birdNoMeter, birdMeter };

  it.each(Object.entries(recommendations))("%s matches the recommendation schema", (_, body) => {
    const parsed = recommendationSchema.parse(body);
    expect(parsed.settings).toHaveLength(9);
    for (const s of parsed.settings.filter((s) => s.status === "REQUIRES_METERING")) {
      expect(s.value).toBeNull();
      expect(s.display).not.toMatch(/\d/);
    }
  });

  it("includes the warning, alternatives and exact values from a meter reading", () => {
    const parsed = recommendationSchema.parse(birdMeter);
    expect(parsed.warnings.length).toBeGreaterThan(0);
    expect(parsed.alternatives.length).toBeGreaterThan(0);
    expect(parsed.meteredExposure).not.toBeNull();
    expect(parsed.settings.find((s) => s.setting === "SHUTTER_SPEED")?.status).toBe("FIXED");
  });

  it("marks generic equipment, and the user's own as user input", () => {
    const generic = recommendationSchema.parse(genericNoMeter);
    expect(generic.settings.flatMap((s) => s.evidence)).not.toContain("EQUIPMENT_SPEC");
    expect(generic.settings.find((s) => s.setting === "APERTURE")?.evidence).toContain(
      "GENERIC_PROFILE",
    );
    const own = recommendationSchema.parse(ownGearMeter);
    expect(own.equipment.cameraSource).toBe("USER_INPUT");
    expect(own.settings.find((s) => s.setting === "APERTURE")?.evidence).toContain("USER_INPUT");
  });

  it("matches the intent and generic profile schemas", () => {
    expect(
      z
        .array(intentSchema)
        .parse(intents)
        .map((i) => i.id),
    ).toEqual(["BALANCED", "MAXIMUM_SHARPNESS"]);
    expect(z.array(genericProfileSchema).parse(genericProfiles)).toHaveLength(6);
  });
});
