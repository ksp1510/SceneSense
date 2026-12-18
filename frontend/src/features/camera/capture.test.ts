import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  CAPTURE_CONFIG,
  CaptureError,
  captureFrame,
  fitWithin,
  formatBytes,
  makeThumbnail,
} from "./capture";

describe("fitWithin", () => {
  it.each([
    [1920, 1080, 1536, 1536, 864],
    [1080, 1920, 1536, 864, 1536],
    [4032, 3024, 1536, 1536, 1152],
    [1000, 1000, 1536, 1000, 1000], // never upscales
    [640, 480, 1536, 640, 480],
  ])("fits %i×%i within %i → %i×%i", (w, h, max, ew, eh) => {
    expect(fitWithin(w, h, max)).toEqual({ width: ew, height: eh });
  });

  it("rejects empty dimensions", () => {
    expect(() => fitWithin(0, 1080, 1536)).toThrow(RangeError);
  });
});

describe("formatBytes", () => {
  it.each([
    [512, "512 B"],
    [2048, "2 KB"],
    [1_572_864, "1.5 MB"],
  ])("formats %i as %s", (bytes, text) => {
    expect(formatBytes(bytes)).toBe(text);
  });
});

function fakeVideo(width = 1920, height = 1080, readyState = 4) {
  return { videoWidth: width, videoHeight: height, readyState } as HTMLVideoElement;
}

describe("captureFrame", () => {
  const drawImage = vi.fn();
  let blobs: (Blob | null)[];
  let qualities: number[];
  let canvases: HTMLCanvasElement[];

  beforeEach(() => {
    blobs = [];
    qualities = [];
    canvases = [];
    const create = document.createElement.bind(document);
    vi.spyOn(document, "createElement").mockImplementation((tag: string) => {
      const element = create(tag);
      if (tag === "canvas") {
        canvases.push(element as HTMLCanvasElement);
      }
      return element;
    });
    vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue({
      drawImage,
      imageSmoothingQuality: "low",
    } as unknown as CanvasRenderingContext2D);
    vi.spyOn(HTMLCanvasElement.prototype, "toBlob").mockImplementation(
      function (callback, _type, quality) {
        qualities.push(quality as number);
        callback(blobs.shift() ?? null);
      },
    );
  });

  const jpeg = (bytes: number) => new Blob([new Uint8Array(bytes)], { type: "image/jpeg" });

  it("scales the frame down and encodes JPEG at the first quality step", async () => {
    blobs = [jpeg(200_000)];
    const capturedAt = new Date("2026-12-10T12:00:00Z");

    const frame = await captureFrame(fakeVideo(), CAPTURE_CONFIG, () => capturedAt);

    expect(frame).toMatchObject({
      width: 1536,
      height: 864,
      sourceWidth: 1920,
      sourceHeight: 1080,
      mimeType: "image/jpeg",
      capturedAt,
    });
    expect(drawImage).toHaveBeenCalledWith(expect.anything(), 0, 0, 1536, 864);
    expect(qualities).toEqual([0.85]);
  });

  it("steps quality down until the frame fits", async () => {
    blobs = [jpeg(2_000_000), jpeg(1_600_000), jpeg(900_000)];
    const frame = await captureFrame(fakeVideo());
    expect(qualities).toEqual([0.85, 0.75, 0.65]);
    expect(frame.blob.size).toBe(900_000);
  });

  it("fails when no quality step fits", async () => {
    blobs = [jpeg(2_000_000), jpeg(2_000_000), jpeg(2_000_000)];
    await expect(captureFrame(fakeVideo())).rejects.toMatchObject({ reason: "too-large" });
  });

  it("fails before the camera has delivered a frame", async () => {
    await expect(captureFrame(fakeVideo(0, 0, 0))).rejects.toBeInstanceOf(CaptureError);
    await expect(captureFrame(fakeVideo(1920, 1080, 1))).rejects.toMatchObject({
      reason: "no-frame",
    });
  });

  it("refuses a browser that substitutes another format", async () => {
    blobs = [new Blob(["x"], { type: "image/png" })];
    await expect(captureFrame(fakeVideo())).rejects.toMatchObject({ reason: "encode-failed" });
  });

  it("fails when encoding returns nothing", async () => {
    blobs = [null];
    await expect(captureFrame(fakeVideo())).rejects.toMatchObject({ reason: "encode-failed" });
  });

  it("releases the canvas memory afterwards", async () => {
    blobs = [jpeg(10)];
    await captureFrame(fakeVideo());
    expect(canvases[0]).toMatchObject({ width: 0, height: 0 });
  });
});

describe("makeThumbnail", () => {
  const drawImage = vi.fn();
  const close = vi.fn();
  let blobs: (Blob | null)[];
  let qualities: number[];
  const jpeg = (bytes: number) => new Blob([new Uint8Array(bytes)], { type: "image/jpeg" });
  const frame = jpeg(500_000);

  beforeEach(() => {
    blobs = [];
    qualities = [];
    drawImage.mockReset();
    close.mockReset();
    vi.stubGlobal(
      "createImageBitmap",
      vi.fn(async () => ({ width: 1536, height: 1152, close })),
    );
    vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue({
      drawImage,
      imageSmoothingQuality: "low",
    } as unknown as CanvasRenderingContext2D);
    vi.spyOn(HTMLCanvasElement.prototype, "toBlob").mockImplementation(
      function (callback, _type, quality) {
        qualities.push(quality as number);
        callback(blobs.shift() ?? null);
      },
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("scales the frame to 320 px on the long edge", async () => {
    blobs = [jpeg(20_000)];
    const thumbnail = await makeThumbnail(frame);
    expect(thumbnail?.size).toBe(20_000);
    expect(drawImage).toHaveBeenCalledWith(expect.anything(), 0, 0, 320, 240);
    expect(close).toHaveBeenCalled();
  });

  it("lowers the quality until it fits within 40 KB", async () => {
    blobs = [jpeg(60_000), jpeg(45_000), jpeg(39_000)];
    const thumbnail = await makeThumbnail(frame);
    expect(thumbnail?.size).toBe(39_000);
    expect(qualities).toEqual([0.8, 0.7, 0.6]);
  });

  it("gives up rather than send something the API would refuse", async () => {
    blobs = [jpeg(90_000), jpeg(80_000), jpeg(70_000), jpeg(60_000)];
    expect(await makeThumbnail(frame)).toBeNull();
    blobs = [new Blob([new Uint8Array(10)], { type: "image/png" })];
    expect(await makeThumbnail(frame)).toBeNull();
  });

  it("gives up when the frame can't be decoded or the browser can't decode at all", async () => {
    vi.stubGlobal(
      "createImageBitmap",
      vi.fn(async () => Promise.reject(new Error("bad"))),
    );
    expect(await makeThumbnail(frame)).toBeNull();
    vi.stubGlobal("createImageBitmap", undefined);
    expect(await makeThumbnail(frame)).toBeNull();
  });
});
