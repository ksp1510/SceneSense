import { apiRequest } from "@/lib/api/client";
import { sceneAnalysisSchema, type SceneAnalysis } from "./schemas";

/**
 * Sends one captured frame for analysis. The frame goes to SceneSense and, from there, to the AI
 * provider; neither stores it. The analysis (what the AI saw, not the frame) goes into the user's
 * history. A thumbnail is sent only when the user chose to keep one (PHASE-7-PLAN H4). No retries
 * here: each attempt is a paid model call.
 */
export function createSceneAnalysis(input: {
  image: Blob;
  additionalContext?: string;
  thumbnail?: Blob;
  signal?: AbortSignal;
}): Promise<SceneAnalysis> {
  const form = new FormData();
  form.append("image", input.image, "frame.jpg");
  if (input.thumbnail) {
    form.append("thumbnail", input.thumbnail, "thumbnail.jpg");
    form.append("keepThumbnail", "true");
  }
  const context = input.additionalContext?.trim();
  if (context) {
    form.append("additionalContext", context);
  }
  return apiRequest("/scene-analyses", {
    method: "POST",
    body: form,
    schema: sceneAnalysisSchema,
    signal: input.signal,
  });
}
