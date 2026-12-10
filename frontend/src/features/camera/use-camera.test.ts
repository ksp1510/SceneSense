import { act, renderHook, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import {
  domError,
  FakeStream,
  FakeTrack,
  installFakeMedia,
  setVisibility,
  uninstallFakeMedia,
} from "@/test/fake-media";
import { useCamera } from "./use-camera";

afterEach(() => {
  uninstallFakeMedia();
  setVisibility("visible");
});

async function renderStarted(options: Parameters<typeof installFakeMedia>[0] = {}) {
  const media = installFakeMedia(options);
  const hook = renderHook(() => useCamera());
  await act(() => hook.result.current.start());
  return { media, ...hook };
}

describe("useCamera", () => {
  it("doesn't touch the camera until started, but reads the permission", async () => {
    const media = installFakeMedia({ permission: "denied" });
    const { result } = renderHook(() => useCamera());

    await waitFor(() => expect(result.current.permission).toBe("denied"));
    expect(result.current.status).toBe("idle");
    expect(media.getUserMedia).not.toHaveBeenCalled();
  });

  it("opens the rear camera without audio", async () => {
    const { media, result } = await renderStarted({ cameras: 2 });

    expect(media.getUserMedia).toHaveBeenCalledWith({
      audio: false,
      video: {
        facingMode: { ideal: "environment" },
        width: { ideal: 1920 },
        height: { ideal: 1080 },
      },
    });
    expect(result.current.status).toBe("live");
    expect(result.current.stream).toBe(media.latest());
    expect(result.current.facing).toBe("environment");
    expect(result.current.permission).toBe("granted");
    await waitFor(() => expect(result.current.canSwitch).toBe(true));
  });

  it("offers no switching on a device with one camera", async () => {
    const { media, result } = await renderStarted({ cameras: 1 });
    await waitFor(() => expect(media.enumerateDevices).toHaveBeenCalled());
    expect(result.current.canSwitch).toBe(false);
  });

  it("reports a denied permission", async () => {
    const media = installFakeMedia();
    media.getUserMedia.mockRejectedValueOnce(domError("NotAllowedError"));
    const { result } = renderHook(() => useCamera());

    await act(() => result.current.start());

    expect(result.current.status).toBe("error");
    expect(result.current.error?.kind).toBe("permission-denied");
    expect(result.current.permission).toBe("denied");
  });

  it("refuses to start outside a secure context without calling getUserMedia", async () => {
    const media = installFakeMedia({ secure: false });
    const { result } = renderHook(() => useCamera());

    await act(() => result.current.start());

    expect(result.current.error?.kind).toBe("insecure-context");
    expect(media.getUserMedia).not.toHaveBeenCalled();
  });

  it("stops every track on stop()", async () => {
    const { media, result } = await renderStarted();
    act(() => result.current.stop());

    expect(media.latest().track.readyState).toBe("ended");
    expect(result.current.status).toBe("idle");
    expect(result.current.stream).toBeNull();
  });

  it("stops the camera on unmount", async () => {
    const { media, unmount } = await renderStarted();
    unmount();
    expect(media.latest().track.readyState).toBe("ended");
  });

  it("stops a stream that arrives after the screen has gone", async () => {
    const media = installFakeMedia();
    let resolve!: (stream: MediaStream) => void;
    media.getUserMedia.mockImplementationOnce(() => new Promise<MediaStream>((r) => (resolve = r)));
    const { result, unmount } = renderHook(() => useCamera());

    let started!: Promise<void>;
    act(() => {
      started = result.current.start();
    });
    unmount();
    const late = new FakeStream(new FakeTrack());
    resolve(late as unknown as MediaStream);
    await started;

    expect(late.track.readyState).toBe("ended");
  });

  it("pauses, stopping the camera, when the page is hidden", async () => {
    const { media, result } = await renderStarted();
    act(() => setVisibility("hidden"));

    expect(result.current.status).toBe("paused");
    expect(media.latest().track.readyState).toBe("ended");

    setVisibility("visible");
    await act(() => result.current.start());
    expect(result.current.status).toBe("live");
    expect(media.getUserMedia).toHaveBeenCalledTimes(2);
  });

  it("reports a camera that stops by itself", async () => {
    const { media, result } = await renderStarted();
    act(() => media.latest().track.endExternally());

    expect(result.current.status).toBe("error");
    expect(result.current.error?.kind).toBe("interrupted");
  });

  it("switches cameras, stopping the old stream before opening the new one", async () => {
    const { media, result } = await renderStarted({ cameras: 2 });
    const first = media.latest();
    let firstEndedBeforeRequest = false;
    media.getUserMedia.mockImplementationOnce(async (constraints) => {
      firstEndedBeforeRequest = first.track.readyState === "ended";
      const video = constraints.video as MediaTrackConstraints;
      const facing = (video.facingMode as ConstrainDOMStringParameters).ideal as string;
      return new FakeStream(new FakeTrack({ facingMode: facing })) as unknown as MediaStream;
    });

    let switching!: Promise<void>;
    act(() => {
      switching = result.current.switchCamera();
    });
    expect(result.current.status).toBe("starting");
    expect(result.current.restarting).toBe(true);
    await act(() => switching);

    expect(firstEndedBeforeRequest).toBe(true);
    expect(result.current.facing).toBe("user");
    expect(result.current.status).toBe("live");
  });

  it("turns the torch on where the camera supports it", async () => {
    const { media, result } = await renderStarted({ torch: true });
    expect(result.current.torchSupported).toBe(true);

    await act(() => result.current.setTorch(true));

    expect(media.latest().track.applyConstraints).toHaveBeenCalledWith({
      advanced: [{ torch: true }],
    });
    expect(result.current.torchOn).toBe(true);
  });

  it("hides the torch control if the device refuses it", async () => {
    const { media, result } = await renderStarted({ torch: true });
    media.latest().track.applyConstraints.mockRejectedValueOnce(domError("NotReadableError"));

    await act(() => result.current.setTorch(true));

    expect(result.current.torchOn).toBe(false);
    expect(result.current.torchSupported).toBe(false);
  });

  it("reports no torch where the camera has none", async () => {
    const { result } = await renderStarted();
    expect(result.current.torchSupported).toBe(false);
  });
});
