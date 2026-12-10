import { z } from "zod";

/** Mirrors the API's rules (RegisterRequest, PasswordPolicy) so most errors show before sending. */
export const PASSWORD_MIN = 12;
export const PASSWORD_MAX = 128;

const codePoints = (value: string) => Array.from(value).length;

export const loginSchema = z.object({
  email: z.string().trim().min(1, "Email is required.").max(254),
  password: z.string().min(1, "Password is required.").max(PASSWORD_MAX),
});

export type LoginValues = z.infer<typeof loginSchema>;

export const registerSchema = z
  .object({
    displayName: z
      .string()
      .trim()
      .min(1, "Display name is required.")
      .max(60, "Display name must be at most 60 characters."),
    email: z
      .string()
      .trim()
      .min(1, "Email is required.")
      .max(254, "Email must be at most 254 characters.")
      .pipe(z.email("Enter a valid email address.")),
    password: z
      .string()
      .refine((v) => codePoints(v) >= PASSWORD_MIN, `Use at least ${PASSWORD_MIN} characters.`)
      .refine((v) => codePoints(v) <= PASSWORD_MAX, `Use at most ${PASSWORD_MAX} characters.`),
    confirmPassword: z.string(),
  })
  .refine((v) => v.password === v.confirmPassword, {
    path: ["confirmPassword"],
    message: "Passwords do not match.",
  })
  .refine((v) => v.password.toLowerCase() !== v.email.toLowerCase(), {
    path: ["password"],
    message: "Password must not be your email address.",
  });

export type RegisterValues = z.infer<typeof registerSchema>;
