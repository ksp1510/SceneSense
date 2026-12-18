import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { z } from "zod";
import { testSceneAnalysis } from "@/test/fixtures";
import {
  analyzeFormSchema,
  characterCount,
  MAX_CONTEXT_LENGTH,
  sceneAnalysisSchema,
  sceneFactsSchema,
} from "./schemas";

/** The JSON Schema the backend sends to the model: the source of truth for scene facts. */
const backendSchema = JSON.parse(
  readFileSync(
    resolve(process.cwd(), "../backend/src/main/resources/ai/scene-facts.v1.schema.json"),
    "utf8",
  ),
) as JsonSchema;

interface JsonSchema {
  type?: string | string[];
  properties?: Record<string, JsonSchema>;
  items?: JsonSchema;
  enum?: string[];
}

/** Lists every difference in fields and enum values between the JSON Schema and a Zod schema. */
function compare(json: JsonSchema, schema: z.ZodType, path: string, out: string[]): void {
  let zod: z.ZodType = schema;
  if (zod instanceof z.ZodNullable) {
    zod = zod.unwrap() as z.ZodType;
  }
  if (json.properties) {
    if (!(zod instanceof z.ZodObject)) {
      out.push(`${path}: expected an object`);
      return;
    }
    const shape = zod.shape as Record<string, z.ZodType>;
    const jsonKeys = Object.keys(json.properties).sort();
    const zodKeys = Object.keys(shape).sort();
    if (jsonKeys.join() !== zodKeys.join()) {
      out.push(`${path}: fields ${zodKeys.join()} != ${jsonKeys.join()}`);
    }
    for (const key of jsonKeys) {
      if (shape[key]) {
        compare(json.properties[key], shape[key], `${path}.${key}`, out);
      }
    }
  } else if (json.items) {
    if (!(zod instanceof z.ZodArray)) {
      out.push(`${path}: expected an array`);
      return;
    }
    compare(json.items, zod.element as z.ZodType, `${path}[]`, out);
  } else if (json.enum) {
    if (!(zod instanceof z.ZodEnum)) {
      out.push(`${path}: expected an enum`);
      return;
    }
    const zodValues = [...(zod.options as string[])].sort().join();
    const jsonValues = [...json.enum].sort().join();
    if (zodValues !== jsonValues) {
      out.push(`${path}: enum ${zodValues} != ${jsonValues}`);
    }
  }
}

describe("scene facts schema", () => {
  it("matches the backend's scene-facts.v1 schema field for field and value for value", () => {
    const differences: string[] = [];
    compare(backendSchema, sceneFactsSchema, "$", differences);
    expect(differences).toEqual([]);
  });

  it("accepts an API response", () => {
    expect(sceneAnalysisSchema.parse(testSceneAnalysis)).toEqual(testSceneAnalysis);
  });

  it("rejects a response from another schema version", () => {
    expect(
      sceneAnalysisSchema.safeParse({ ...testSceneAnalysis, schemaVersion: "scene-facts.v2" })
        .success,
    ).toBe(false);
  });
});

describe("description limit", () => {
  it("counts characters as the server does", () => {
    expect(characterCount("📷📷")).toBe(2);
    expect("📷📷".length).toBe(4);
  });

  it("allows up to the limit after trimming", () => {
    const atLimit = "📷".repeat(MAX_CONTEXT_LENGTH);
    expect(
      analyzeFormSchema.safeParse({ keepThumbnail: false, additionalContext: `  ${atLimit}  ` })
        .success,
    ).toBe(true);
    expect(
      analyzeFormSchema.safeParse({ keepThumbnail: false, additionalContext: `${atLimit}x` })
        .success,
    ).toBe(false);
    expect(
      analyzeFormSchema.safeParse({ keepThumbnail: false, additionalContext: "" }).success,
    ).toBe(true);
  });
});
