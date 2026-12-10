import { z } from "zod";

/**
 * Public (browser-visible) configuration. Only NEXT_PUBLIC_* values belong here, and none of
 * them may be secret. Each variable is referenced literally so that Next.js can inline it.
 */
const publicEnvSchema = z.object({
  NEXT_PUBLIC_APP_NAME: z.string().min(1).default("SceneSense"),
  NEXT_PUBLIC_APP_ENV: z.enum(["local", "test", "staging", "production"]).default("local"),
});

const parsed = publicEnvSchema.safeParse({
  NEXT_PUBLIC_APP_NAME: process.env.NEXT_PUBLIC_APP_NAME || undefined,
  NEXT_PUBLIC_APP_ENV: process.env.NEXT_PUBLIC_APP_ENV || undefined,
});

if (!parsed.success) {
  throw new Error(`Invalid public environment configuration: ${z.prettifyError(parsed.error)}`);
}

export const env = {
  appName: parsed.data.NEXT_PUBLIC_APP_NAME,
  appEnv: parsed.data.NEXT_PUBLIC_APP_ENV,
} as const;
