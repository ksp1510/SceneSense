import { describe, expect, it } from "vitest";
import { parseFocalLength, toMeterReading } from "./forms";

describe("parseFocalLength", () => {
  const range = { minimum: 18, maximum: 55 };

  it("treats an empty field as no choice, so the engine assumes the long end", () => {
    expect(parseFocalLength("  ", range)).toEqual({ value: undefined });
  });

  it("accepts a value within the lens's range", () => {
    expect(parseFocalLength("35", range)).toEqual({ value: 35 });
  });

  it("rejects values outside the range, or not numbers", () => {
    for (const text of ["10", "200", "wide"]) {
      expect(parseFocalLength(text, range)).toEqual({
        error: "Enter a focal length from 18 to 55 mm.",
      });
    }
  });
});

it("converts the meter reading to numbers", () => {
  expect(toMeterReading({ aperture: "8", shutterSeconds: "0.004", iso: "100" })).toEqual({
    aperture: 8,
    shutterSeconds: 0.004,
    iso: 100,
  });
});
