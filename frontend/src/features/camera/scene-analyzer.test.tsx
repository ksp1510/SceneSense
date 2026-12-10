import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  domError,
  installFakeMedia,
  stubVideoElement,
  uninstallFakeMedia,
} from "@/test/fake-media";
import { CaptureError, captureFrame, type CapturedFrame } from "./capture";
import { SceneAnalyzer } from "./scene-analyzer";

// jsdom can't decode video or draw to a canvas; capture.ts has its own tests.
vi.mock("./capture", async (importOriginal) => ({
  ...(await importOriginal<typeof import("./capture")>()),
  captureFrame: vi.fn(),
}));

const frame: CapturedFrame = {
  blob: new Blob([new Uint8Array(204_800)], { type: "image/jpeg" }),
  width: 1536,
  height: 864,
  mimeType: "image/jpeg",
  sourceWidth: 1920,
  sourceHeight: 1080,
  capturedAt: new Date("2026-12-10T12:00:00Z"),
};

beforeEach(() => {
  stubVideoElement();
  vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:frame");
  vi.spyOn(URL, "revokeObjectURL").mockReturnValue(undefined);
});
afterEach(uninstallFakeMedia);

async function openCamera(options: Parameters<typeof installFakeMedia>[0] = {}) {
  const media = installFakeMedia(options);
  const user = userEvent.setup();
  render(<SceneAnalyzer />);
  await user.click(screen.getByRole("button", { name: "Start camera" }));
  const dialog = await screen.findByRole("dialog", { name: "Camera" });
  return { media, user, dialog };
}

describe("SceneAnalyzer", () => {
  it("asks before using the camera", () => {
    const media = installFakeMedia();
    render(<SceneAnalyzer />);

    expect(screen.getByRole("heading", { name: "Scene Analyzer" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Start camera" })).toBeInTheDocument();
    expect(media.getUserMedia).not.toHaveBeenCalled();
  });

  it("shows the live camera full screen with an on indicator and the grid", async () => {
    const { dialog } = await openCamera();

    expect(within(dialog).getByText("Camera on")).toBeInTheDocument();
    expect(within(dialog).getByLabelText("Live camera preview")).toBeInTheDocument();
    expect(within(dialog).getByTestId("composition-grid")).toBeInTheDocument();
    expect(within(dialog).getByRole("button", { name: "Capture frame" })).toHaveFocus();
  });

  it("toggles the composition grid", async () => {
    const { user, dialog } = await openCamera();
    await user.click(within(dialog).getByRole("button", { name: "Hide composition grid" }));

    expect(within(dialog).queryByTestId("composition-grid")).not.toBeInTheDocument();
    expect(within(dialog).getByRole("button", { name: "Show composition grid" })).toHaveAttribute(
      "aria-pressed",
      "false",
    );
  });

  it("shows switch and flashlight controls only where supported", async () => {
    const { dialog } = await openCamera({ cameras: 1, torch: false });
    expect(within(dialog).queryByRole("button", { name: "Switch camera" })).toBeNull();
    expect(within(dialog).queryByRole("button", { name: /flashlight/ })).toBeNull();
  });

  it("switches camera and toggles the flashlight where supported", async () => {
    const { media, user, dialog } = await openCamera({ cameras: 2, torch: true });

    await user.click(within(dialog).getByRole("button", { name: "Turn flashlight on" }));
    expect(media.latest().track.applyConstraints).toHaveBeenCalled();
    expect(within(dialog).getByRole("button", { name: "Turn flashlight off" })).toBeInTheDocument();

    await user.click(await within(dialog).findByRole("button", { name: "Switch camera" }));
    const view = await screen.findByRole("dialog", { name: "Camera" });
    await waitFor(() => expect(media.streams).toHaveLength(2));
    expect(media.streams[0].track.readyState).toBe("ended");
    expect(within(view).getByLabelText("Live camera preview")).toHaveClass("-scale-x-100");
  });

  it("closing the camera stops it", async () => {
    const { media, user, dialog } = await openCamera();
    await user.click(within(dialog).getByRole("button", { name: "Close camera" }));

    expect(screen.queryByRole("dialog")).toBeNull();
    expect(media.latest().track.readyState).toBe("ended");
    expect(screen.getByRole("button", { name: "Start camera" })).toBeInTheDocument();
  });

  it("Escape closes the camera", async () => {
    const { media, user } = await openCamera();
    await user.keyboard("{Escape}");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(media.latest().track.readyState).toBe("ended");
  });

  it("captures a frame, stops the camera and shows it for review", async () => {
    vi.mocked(captureFrame).mockResolvedValueOnce(frame);
    const { media, user, dialog } = await openCamera();

    await user.click(within(dialog).getByRole("button", { name: "Capture frame" }));

    expect(await screen.findByRole("heading", { name: "Captured frame" })).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(media.latest().track.readyState).toBe("ended");
    expect(screen.getByRole("img", { name: "The frame you captured" })).toHaveAttribute(
      "src",
      "blob:frame",
    );
    expect(screen.getByTestId("capture-details")).toHaveTextContent("1536 × 864 · 200 KB · JPEG");
    // Analysis isn't built yet, and the screen says so rather than offering a dead button.
    expect(screen.getByText(/Scene analysis · Phase 3/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /analy[sz]e/i })).toBeNull();
  });

  it("retake restarts the camera; discard returns to the start", async () => {
    vi.mocked(captureFrame).mockResolvedValue(frame);
    const { media, user, dialog } = await openCamera();
    await user.click(within(dialog).getByRole("button", { name: "Capture frame" }));

    await user.click(await screen.findByRole("button", { name: "Retake" }));
    const again = await screen.findByRole("dialog", { name: "Camera" });
    expect(media.getUserMedia).toHaveBeenCalledTimes(2);
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:frame");

    await user.click(within(again).getByRole("button", { name: "Capture frame" }));
    await user.click(await screen.findByRole("button", { name: "Discard" }));
    expect(screen.getByRole("button", { name: "Start camera" })).toBeInTheDocument();
    expect(URL.revokeObjectURL).toHaveBeenCalledTimes(2);
  });

  it("releases the captured frame when leaving the screen", async () => {
    vi.mocked(captureFrame).mockResolvedValueOnce(frame);
    const media = installFakeMedia();
    const user = userEvent.setup();
    const { unmount } = render(<SceneAnalyzer />, { reactStrictMode: true });
    await user.click(screen.getByRole("button", { name: "Start camera" }));
    await user.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Capture frame" }),
    );
    await screen.findByRole("heading", { name: "Captured frame" });
    // Strict Mode's double effects must not revoke the URL while the frame is on screen.
    expect(URL.revokeObjectURL).not.toHaveBeenCalled();
    expect(media.latest().track.readyState).toBe("ended");

    unmount();

    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:frame");
  });

  it("keeps the camera open and explains a failed capture", async () => {
    vi.mocked(captureFrame).mockRejectedValueOnce(
      new CaptureError("no-frame", "The camera hasn't delivered a frame yet."),
    );
    const { user, dialog } = await openCamera();

    await user.click(within(dialog).getByRole("button", { name: "Capture frame" }));

    expect(await within(dialog).findByRole("alert")).toHaveTextContent(
      "The camera hasn't delivered a frame yet.",
    );
    expect(screen.getByRole("dialog", { name: "Camera" })).toBeInTheDocument();
  });

  it("explains a blocked camera and offers to try again", async () => {
    const media = installFakeMedia();
    media.getUserMedia.mockRejectedValueOnce(domError("NotAllowedError"));
    const user = userEvent.setup();
    render(<SceneAnalyzer />);

    await user.click(screen.getByRole("button", { name: "Start camera" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Camera access is blocked");
    await user.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("dialog", { name: "Camera" })).toBeInTheDocument();
  });

  it("explains that the camera needs HTTPS, with no pointless retry", async () => {
    installFakeMedia({ secure: false });
    const user = userEvent.setup();
    render(<SceneAnalyzer />);

    await user.click(screen.getByRole("button", { name: "Start camera" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Camera needs a secure connection");
    expect(screen.queryByRole("button", { name: "Try again" })).toBeNull();
  });

  it("warns up front when the permission is already blocked", async () => {
    installFakeMedia({ permission: "denied" });
    render(<SceneAnalyzer />);
    expect(await screen.findByText(/Allow camera access for this site/)).toBeInTheDocument();
  });
});
