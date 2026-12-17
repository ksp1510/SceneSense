/**
 * Nominal camera values, as cameras display them, for the web app's pickers. Display data only:
 * the backend rounds every value to the nearest third stop itself.
 */

export interface Option {
  value: string;
  label: string;
}

const fraction = (denominator: number): Option => ({
  value: String(1 / denominator),
  label: `1/${denominator} s`,
});
const seconds = (s: number): Option => ({ value: String(s), label: `${s} s` });
const iso = (value: number): Option => ({ value: String(value), label: `ISO ${value}` });

export const APERTURE_OPTIONS: Option[] = [
  1, 1.1, 1.2, 1.4, 1.6, 1.8, 2, 2.2, 2.5, 2.8, 3.2, 3.5, 4, 4.5, 5, 5.6, 6.3, 7.1, 8, 9, 10, 11,
  13, 14, 16, 18, 20, 22, 25, 29, 32,
].map((f) => ({ value: String(f), label: `f/${f}` }));

export const SHUTTER_OPTIONS: Option[] = [
  ...[30, 25, 20, 15, 13, 10, 8, 6, 5, 4, 3.2, 2.5, 2, 1.6, 1.3, 1, 0.8, 0.6, 0.5, 0.4, 0.3].map(
    seconds,
  ),
  ...[
    4, 5, 6, 8, 10, 13, 15, 20, 25, 30, 40, 50, 60, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640,
    800, 1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000,
  ].map(fraction),
];

export const ISO_OPTIONS: Option[] = [
  50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200,
  4000, 5000, 6400, 8000, 10000, 12800, 16000, 20000, 25600, 32000, 40000, 51200, 64000, 102400,
].map(iso);

/** Camera limits, for describing the user's own body. */
export const ISO_MINIMUM_OPTIONS: Option[] = [50, 64, 80, 100, 125, 160, 200].map(iso);
export const ISO_MAXIMUM_OPTIONS: Option[] = [
  3200, 6400, 12800, 25600, 32000, 51200, 102400, 204800, 409600,
].map(iso);
export const FASTEST_SHUTTER_OPTIONS: Option[] = [2000, 4000, 8000, 16000, 32000].map(fraction);
export const SLOWEST_SHUTTER_OPTIONS: Option[] = [30, 60].map(seconds);

/** Finds the option whose value equals `value` numerically, so 0.00025 matches "0.00025". */
export function optionFor(options: Option[], value: number): Option | undefined {
  return options.find((o) => Math.abs(Number(o.value) - value) <= Math.abs(value) * 1e-6);
}
