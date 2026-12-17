import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { ApiError } from "@/lib/api/errors";
import { setAccessToken } from "@/lib/api/token-store";
import { problem, testSceneAnalysis } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { createSceneAnalysis } from "./api";

const jpeg = () =>
  new Blob([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3])], { type: "image/jpeg" });

interface Captured {
  contentType: string | null;
  authorization: string | null;
  image: FormDataEntryValue | null;
  additionalContext: FormDataEntryValue | null;
}

function captureRequest(): { requests: Captured[] } {
  const state = { requests: [] as Captured[] };
  server.use(
    http.post("*/api/v1/scene-analyses", async ({ request }) => {
      const contentType = request.headers.get("Content-Type");
      const authorization = request.headers.get("Authorization");
      const form = await request.formData();
      state.requests.push({
        contentType,
        authorization,
        image: form.get("image"),
        additionalContext: form.get("additionalContext"),
      });
      return HttpResponse.json(testSceneAnalysis, { status: 201 });
    }),
  );
  return state;
}

describe("createSceneAnalysis", () => {
  it("uploads the frame as multipart with the access token", async () => {
    setAccessToken("token-1");
    const state = captureRequest();

    const analysis = await createSceneAnalysis({
      image: jpeg(),
      additionalContext: "  Beach at dusk ",
    });

    expect(analysis).toEqual(testSceneAnalysis);
    const [request] = state.requests;
    expect(request.contentType).toMatch(/^multipart\/form-data; boundary=/);
    expect(request.authorization).toBe("Bearer token-1");
    // Duck-typed: jsdom's File and Node's are different classes, and the jsdom → Node fetch
    // bridge drops the file name (browsers send "frame.jpg"; the API ignores it either way).
    const image = request.image as File;
    expect(typeof image).toBe("object");
    expect(image.type).toBe("image/jpeg");
    expect(image.size).toBe(7);
    expect(new Uint8Array(await image.arrayBuffer()).slice(0, 3)).toEqual(
      new Uint8Array([0xff, 0xd8, 0xff]),
    );
    expect(request.additionalContext).toBe("Beach at dusk");
  });

  it("leaves out a blank description", async () => {
    const state = captureRequest();
    await createSceneAnalysis({ image: jpeg(), additionalContext: "   " });
    expect(state.requests[0].additionalContext).toBeNull();
  });

  it("turns an analysis error into an ApiError with the server's code", async () => {
    server.use(
      http.post("*/api/v1/scene-analyses", () =>
        problem(
          422,
          "ANALYSIS_REFUSED",
          "This frame couldn't be analysed. Try capturing a different view.",
        ),
      ),
    );
    await expect(createSceneAnalysis({ image: jpeg() })).rejects.toMatchObject({
      code: "ANALYSIS_REFUSED",
      status: 422,
    });
  });

  it("refuses a response it doesn't understand", async () => {
    server.use(
      http.post("*/api/v1/scene-analyses", () =>
        HttpResponse.json(
          { ...testSceneAnalysis, facts: { sceneCategory: "UNDERWATER" } },
          { status: 201 },
        ),
      ),
    );
    const error = await createSceneAnalysis({ image: jpeg() }).catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).code).toBe("UNEXPECTED_RESPONSE");
  });

  it("can be aborted", async () => {
    server.use(
      http.post("*/api/v1/scene-analyses", async () => {
        await new Promise((resolve) => setTimeout(resolve, 1000));
        return HttpResponse.json(testSceneAnalysis, { status: 201 });
      }),
    );
    const controller = new AbortController();
    const pending = createSceneAnalysis({ image: jpeg(), signal: controller.signal });
    controller.abort();
    await expect(pending).rejects.toMatchObject({ name: "AbortError" });
  });
});
