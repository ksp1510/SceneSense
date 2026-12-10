import { afterEach, describe, expect, it } from "vitest";
import { domError, installFakeMedia, uninstallFakeMedia } from "@/test/fake-media";
import { cameraAvailability, cameraErrorCopy, classifyCameraError } from "./camera-errors";

describe("classifyCameraError", () => {
  it.each([
    ["NotAllowedError", "permission-denied"],
    ["PermissionDeniedError", "permission-denied"],
    ["SecurityError", "insecure-context"],
    ["NotFoundError", "not-found"],
    ["OverconstrainedError", "not-found"],
    ["NotReadableError", "in-use"],
    ["AbortError", "in-use"],
    ["TypeError", "unsupported"],
    ["SomethingNew", "unknown"],
  ])("maps %s to %s", (name, kind) => {
    expect(classifyCameraError(domError(name))).toEqual({ kind, cause: name });
  });

  it("treats non-errors as unknown", () => {
    expect(classifyCameraError("boom")).toEqual({ kind: "unknown", cause: undefined });
  });
});

describe("cameraAvailability", () => {
  afterEach(uninstallFakeMedia);

  it("is available in a secure context with getUserMedia", () => {
    installFakeMedia();
    expect(cameraAvailability()).toBeNull();
  });

  it("reports an insecure context, where browsers hide getUserMedia", () => {
    installFakeMedia({ secure: false });
    expect(cameraAvailability()).toEqual({ kind: "insecure-context" });
  });

  it("reports a browser without MediaDevices as unsupported", () => {
    installFakeMedia();
    Reflect.deleteProperty(navigator, "mediaDevices");
    expect(cameraAvailability()).toEqual({ kind: "unsupported" });
  });
});

describe("cameraErrorCopy", () => {
  it("offers no retry where retrying can't help", () => {
    expect(cameraErrorCopy("insecure-context").retryable).toBe(false);
    expect(cameraErrorCopy("unsupported").retryable).toBe(false);
    expect(cameraErrorCopy("permission-denied").retryable).toBe(true);
  });
});
