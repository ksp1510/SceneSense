import { z } from "zod";

export const userSchema = z.object({
  id: z.string(),
  email: z.string(),
  displayName: z.string(),
  roles: z.array(z.enum(["USER", "ADMIN", "CONTENT_MANAGER"])),
  preferences: z.object({
    experienceLevel: z.enum(["BEGINNER", "INTERMEDIATE", "ADVANCED", "PROFESSIONAL"]),
    preferredUnits: z.enum(["METRIC", "IMPERIAL"]),
  }),
  createdAt: z.string().nullable(),
});

export type User = z.infer<typeof userSchema>;

export const authResponseSchema = z.object({
  accessToken: z.string().min(1),
  tokenType: z.literal("Bearer"),
  expiresIn: z.number().int().positive(),
  user: userSchema,
});

export type AuthResponse = z.infer<typeof authResponseSchema>;
