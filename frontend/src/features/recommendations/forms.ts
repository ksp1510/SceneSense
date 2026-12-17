import { z } from "zod";
import type { MeterReadingInput } from "./api";

/** What the user's camera meters, picked from nominal values (PHASE-5-PLAN S7). */
export const meterReadingFormSchema = z.object({
  aperture: z.string().min(1, "Choose the aperture your camera shows."),
  shutterSeconds: z.string().min(1, "Choose the shutter speed your camera shows."),
  iso: z.string().min(1, "Choose the ISO your camera shows."),
});
export type MeterReadingForm = z.infer<typeof meterReadingFormSchema>;

export function toMeterReading(form: MeterReadingForm): MeterReadingInput {
  return {
    aperture: Number(form.aperture),
    shutterSeconds: Number(form.shutterSeconds),
    iso: Number(form.iso),
  };
}

/**
 * The optional focal length: empty means "assume the long end" (PHASE-5-PLAN P6). Returns the
 * value, or an error message for the field.
 */
export function parseFocalLength(
  text: string,
  range: { minimum: number; maximum: number },
): { value: number | undefined } | { error: string } {
  const trimmed = text.trim();
  if (trimmed === "") {
    return { value: undefined };
  }
  const value = Number(trimmed);
  if (!Number.isFinite(value) || value < range.minimum || value > range.maximum) {
    return { error: `Enter a focal length from ${range.minimum} to ${range.maximum} mm.` };
  }
  return { value };
}
