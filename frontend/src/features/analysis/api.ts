import { apiRequest } from "@/lib/api/client";
import { sceneAnalysisSchema, type SceneAnalysis } from "./schemas";

/**
 * Sends one captured frame for analysis. The frame goes to SceneSense and, from there, to the AI
 * provider; neither stores it. No retries here: each attempt is a paid model call.
 */
export function createSceneAnalysis(input: {
  image: Blob;
  additionalContext?: string;
  signal?: AbortSignal;
}): Promise<SceneAnalysis> {
  const form = new FormData();
  form.append("image", input.image, "frame.jpg");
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
