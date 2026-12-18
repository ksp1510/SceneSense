import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { delay, http, HttpResponse } from "msw";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { installFakeMedia, stubVideoElement, uninstallFakeMedia } from "@/test/fake-media";
import { problem, testSceneAnalysis } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { captureFrame, makeThumbnail, type CapturedFrame } from "./capture";
import { SceneAnalyzer } from "./scene-analyzer";

vi.mock("./capture", async (importOriginal) => ({
  ...(await importOriginal<typeof import("./capture")>()),
  captureFrame: vi.fn(),
  makeThumbnail: vi.fn(),
}));

const frame: CapturedFrame = {
  blob: new Blob([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 9, 9, 9, 9])], { type: "image/jpeg" }),
  width: 1536,
  height: 864,
  mimeType: "image/jpeg",
  sourceWidth: 1920,
  sourceHeight: 1080,
  capturedAt: new Date("2026-12-17T12:00:00Z"),
};

interface Upload {
  size: number;
  additionalContext: FormDataEntryValue | null;
  thumbnail: FormDataEntryValue | null;
  keepThumbnail: FormDataEntryValue | null;
}

/** Answers the analysis endpoint with the given responses in turn, recording each upload. */
function mockAnalysis(...responses: (() => Response | Promise<Response>)[]) {
  const uploads: Upload[] = [];
  let call = 0;
  server.use(
    http.post("*/api/v1/scene-analyses", async ({ request }) => {
      const form = await request.formData();
      uploads.push({
        size: (form.get("image") as Blob).size,
        additionalContext: form.get("additionalContext"),
        thumbnail: form.get("thumbnail"),
        keepThumbnail: form.get("keepThumbnail"),
      });
      const respond = responses[Math.min(call, responses.length - 1)];
      call += 1;
      return respond();
    }),
  );
  return uploads;
}

const ok = () => HttpResponse.json(testSceneAnalysis, { status: 201 });
const thumb = new Blob([new Uint8Array([0xff, 0xd8, 0xff, 1, 2, 3])], { type: "image/jpeg" });

beforeEach(() => {
  stubVideoElement();
  vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:frame");
  vi.spyOn(URL, "revokeObjectURL").mockReturnValue(undefined);
  vi.mocked(captureFrame).mockResolvedValue(frame);
  vi.mocked(makeThumbnail).mockResolvedValue(thumb);
});
afterEach(uninstallFakeMedia);

async function captureAFrame() {
  installFakeMedia();
  const user = userEvent.setup();
  const view = renderWithClient(<SceneAnalyzer />);
  await user.click(screen.getByRole("button", { name: "Start camera" }));
  const dialog = await screen.findByRole("dialog", { name: "Camera" });
  await user.click(within(dialog).getByRole("button", { name: "Capture frame" }));
  await screen.findByRole("heading", { name: "Captured frame" });
  return { user, ...view };
}

describe("Scene Analyzer: analysis", () => {
  it("sends nothing until the user taps Analyze", async () => {
    const uploads = mockAnalysis(ok);
    await captureAFrame();
    expect(screen.getByText(/leaves this device only when you tap Analyze/)).toBeInTheDocument();
    expect(uploads).toHaveLength(0);
  });

  it("analyses the frame with the description and shows the results", async () => {
    const uploads = mockAnalysis(async () => {
      await delay(50);
      return ok();
    });
    const { user } = await captureAFrame();

    await user.type(
      screen.getByLabelText("Describe the scene (optional)"),
      "Mountain lake at sunset",
    );
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));

    expect(await screen.findByRole("status")).toHaveTextContent("Analysing the scene…");
    expect(await screen.findByRole("heading", { name: "Scene analysis" })).toHaveFocus();
    expect(screen.getByText("Landscape")).toBeInTheDocument();
    expect(screen.getByRole("img", { name: "The analysed frame" })).toHaveAttribute(
      "src",
      "blob:frame",
    );
    expect(uploads).toEqual([
      {
        size: frame.blob.size,
        additionalContext: "Mountain lake at sunset",
        thumbnail: null,
        keepThumbnail: null,
      },
    ]);
  });

  it("checks the description length before sending", async () => {
    const uploads = mockAnalysis(ok);
    const { user } = await captureAFrame();
    const field = screen.getByLabelText("Describe the scene (optional)");
    await user.click(field);
    await user.paste("x".repeat(501));
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Keep the description under 500 characters.",
    );
    expect(field).toHaveAttribute("aria-invalid", "true");
    expect(uploads).toHaveLength(0);
  });

  it("explains a failure and retries with the same frame and description", async () => {
    const uploads = mockAnalysis(
      () => problem(504, "ANALYSIS_TIMEOUT", "The analysis took too long. Try again shortly."),
      ok,
    );
    const { user } = await captureAFrame();
    await user.type(screen.getByLabelText("Describe the scene (optional)"), "Harbour at night");
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("Analysis took too long");
    expect(alert).toHaveTextContent("The analysis took too long. Try again shortly.");
    // The frame is kept, so there's no need to capture again.
    expect(screen.getByRole("img", { name: "The frame you captured" })).toBeInTheDocument();

    await user.click(within(alert).getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("heading", { name: "Scene analysis" })).toBeInTheDocument();
    expect(uploads).toHaveLength(2);
    expect(uploads[1]).toEqual(uploads[0]);
    expect(uploads[1].additionalContext).toBe("Harbour at night");
  });

  it("offers only a retake when the frame was refused", async () => {
    mockAnalysis(() =>
      problem(
        422,
        "ANALYSIS_REFUSED",
        "This frame couldn't be analysed. Try capturing a different view.",
      ),
    );
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("This frame couldn't be analysed");
    expect(within(alert).queryByRole("button", { name: "Try again" })).toBeNull();
    expect(screen.getByRole("button", { name: "Retake" })).toBeInTheDocument();
  });

  it("says how long to wait when the limit is reached", async () => {
    mockAnalysis(() => {
      const response = problem(429, "RATE_LIMITED", "You've reached the limit for scene analyses.");
      response.headers.set("Retry-After", "1800");
      return response;
    });
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));

    const alert = await screen.findByRole("alert");
    expect(alert).toHaveTextContent("Analysis limit reached");
    expect(alert).toHaveTextContent("Try again in about 30 minutes.");
  });

  it("cancel stops the request and returns to the form", async () => {
    let aborted = false;
    server.use(
      http.post("*/api/v1/scene-analyses", async ({ request }) => {
        request.signal.addEventListener("abort", () => {
          aborted = true;
        });
        await delay("infinite");
        return ok();
      }),
    );
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByRole("status");

    await user.click(screen.getByRole("button", { name: "Cancel" }));

    expect(screen.getByRole("button", { name: "Analyze scene" })).toBeInTheDocument();
    expect(screen.queryByRole("alert")).toBeNull();
    await waitFor(() => expect(aborted).toBe(true));
  });

  it("discarding during analysis stops the request and drops the frame", async () => {
    let aborted = false;
    server.use(
      http.post("*/api/v1/scene-analyses", async ({ request }) => {
        request.signal.addEventListener("abort", () => {
          aborted = true;
        });
        await delay("infinite");
        return ok();
      }),
    );
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByRole("status");

    await user.click(screen.getByRole("button", { name: "Discard" }));

    expect(screen.getByRole("heading", { name: "Scene Analyzer" })).toBeInTheDocument();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:frame");
    await waitFor(() => expect(aborted).toBe(true));
  });

  it("leaving the screen during analysis stops the request", async () => {
    let aborted = false;
    server.use(
      http.post("*/api/v1/scene-analyses", async ({ request }) => {
        request.signal.addEventListener("abort", () => {
          aborted = true;
        });
        await delay("infinite");
        return ok();
      }),
    );
    const { user, unmount } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByRole("status");

    unmount();
    await waitFor(() => expect(aborted).toBe(true));
  });

  it("Done after results returns to the start and drops the frame", async () => {
    mockAnalysis(ok);
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByRole("heading", { name: "Scene analysis" });

    await user.click(screen.getByRole("button", { name: "Done" }));
    expect(screen.getByRole("heading", { name: "Scene Analyzer" })).toBeInTheDocument();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:frame");
  });

  it("keeps no thumbnail unless the user ticks the box, unticked for each frame", async () => {
    const uploads = mockAnalysis(() =>
      HttpResponse.json({ ...testSceneAnalysis, hasThumbnail: true }, { status: 201 }),
    );
    const { user } = await captureAFrame();
    const box = screen.getByRole("checkbox", { name: /Keep a small thumbnail/ });
    expect(box).not.toBeChecked();

    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByRole("heading", { name: "Scene analysis" });
    expect(uploads[0]).toMatchObject({ thumbnail: null, keepThumbnail: null });
    expect(makeThumbnail).not.toHaveBeenCalled();
    expect(screen.getByText(/Saved to your/)).toBeInTheDocument();
  });

  it("sends a thumbnail with consent", async () => {
    const uploads = mockAnalysis(() =>
      HttpResponse.json({ ...testSceneAnalysis, hasThumbnail: true }, { status: 201 }),
    );
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("checkbox", { name: /Keep a small thumbnail/ }));
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByText(/with a small thumbnail/);
    expect(makeThumbnail).toHaveBeenCalledWith(frame.blob);
    expect(uploads[0].keepThumbnail).toBe("true");
    expect((uploads[0].thumbnail as Blob).size).toBe(thumb.size);
  });

  it("analyses without a thumbnail, and says so, when one can't be made", async () => {
    vi.mocked(makeThumbnail).mockResolvedValue(null);
    const uploads = mockAnalysis(ok);
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("checkbox", { name: /Keep a small thumbnail/ }));
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await screen.findByText(/couldn't make a thumbnail/);
    expect(uploads[0]).toMatchObject({ thumbnail: null, keepThumbnail: null });
  });

  it("deletes the new analysis from history and leaves the results", async () => {
    mockAnalysis(ok);
    let deleted = "";
    server.use(
      http.delete("*/api/v1/scene-analyses/:id", ({ params }) => {
        deleted = params.id as string;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { user } = await captureAFrame();
    await user.click(screen.getByRole("button", { name: "Analyze scene" }));
    await user.click(await screen.findByRole("button", { name: "Delete from history" }));
    await user.click(screen.getByRole("button", { name: "Delete permanently" }));
    await screen.findByRole("heading", { name: "Scene Analyzer" });
    expect(deleted).toBe(testSceneAnalysis.id);
  });
});
