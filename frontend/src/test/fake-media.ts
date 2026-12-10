import { vi } from "vitest";

/**
 * A stand-in for the MediaDevices API, which jsdom lacks. Test-only: it models the parts SceneSense
 * uses (getUserMedia, enumerateDevices, track stop/ended, settings, capabilities, torch).
 */

export class FakeTrack extends EventTarget {
  readonly kind = "video";
  readyState: "live" | "ended" = "live";
  readonly applyConstraints = vi.fn<(constraints: MediaTrackConstraints) => Promise<void>>(
    async () => undefined,
  );

  constructor(
    private readonly settings: MediaTrackSettings = {},
    private readonly capabilities: Record<string, unknown> = {},
  ) {
    super();
  }

  /** Like the real stop(): ends the track without firing "ended". */
  stop() {
    this.readyState = "ended";
  }

  getSettings() {
    return this.settings;
  }

  getCapabilities() {
    return this.capabilities;
  }

  /** Simulates the device ending the track (unplugged, or taken by another app). */
  endExternally() {
    this.readyState = "ended";
    this.dispatchEvent(new Event("ended"));
  }
}

export class FakeStream {
  constructor(readonly track: FakeTrack) {}
  getTracks() {
    return [this.track];
  }
  getVideoTracks() {
    return [this.track];
  }
  get active() {
    return this.track.readyState === "live";
  }
}

export interface FakeMediaOptions {
  /** Number of cameras enumerateDevices reports. */
  cameras?: number;
  permission?: PermissionState;
  secure?: boolean;
  torch?: boolean;
}

export function installFakeMedia(options: FakeMediaOptions = {}) {
  const { cameras = 1, permission = "prompt", secure = true, torch = false } = options;
  const streams: FakeStream[] = [];

  const getUserMedia = vi.fn(async (constraints: MediaStreamConstraints) => {
    const video = constraints.video as MediaTrackConstraints;
    const facing = (video.facingMode as ConstrainDOMStringParameters).ideal as string;
    const stream = new FakeStream(
      new FakeTrack(
        { facingMode: facing, width: 1920, height: 1080 },
        torch ? { torch: true } : {},
      ),
    );
    streams.push(stream);
    return stream as unknown as MediaStream;
  });

  const enumerateDevices = vi.fn(async () =>
    Array.from({ length: cameras }, (_, i) => ({
      kind: "videoinput",
      deviceId: `camera-${i}`,
      label: "",
      groupId: "",
    })),
  );

  vi.stubGlobal("isSecureContext", secure);
  Object.defineProperty(navigator, "mediaDevices", {
    configurable: true,
    value: { getUserMedia, enumerateDevices },
  });
  Object.defineProperty(navigator, "permissions", {
    configurable: true,
    value: { query: vi.fn(async () => ({ state: permission })) },
  });

  return {
    getUserMedia,
    enumerateDevices,
    streams,
    /** The most recently opened stream. */
    latest: () => streams[streams.length - 1],
  };
}

export function uninstallFakeMedia() {
  vi.unstubAllGlobals();
  Reflect.deleteProperty(navigator, "mediaDevices");
  Reflect.deleteProperty(navigator, "permissions");
}

export function domError(name: string) {
  return new DOMException("test", name);
}

/** jsdom has no video playback or MediaStream; make the preview's video calls no-ops. */
export function stubVideoElement() {
  vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue(undefined);
  Object.defineProperty(HTMLMediaElement.prototype, "srcObject", {
    configurable: true,
    get() {
      return (this as { _src?: unknown })._src ?? null;
    },
    set(value: unknown) {
      (this as { _src?: unknown })._src = value;
    },
  });
}

export function setVisibility(state: DocumentVisibilityState) {
  Object.defineProperty(document, "visibilityState", { configurable: true, value: state });
  document.dispatchEvent(new Event("visibilitychange"));
}
