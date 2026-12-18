"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useForm } from "react-hook-form";
import { FormAlert } from "@/components/common/form-alert";
import { FormField } from "@/components/common/form-field";
import { Button } from "@/components/ui/button";
import { isApiError, userMessage } from "@/lib/api/errors";
import { useRegister } from "../hooks";
import { PASSWORD_MIN, registerSchema, type RegisterValues } from "../schemas";
import { applyServerErrors } from "./server-errors";

export function RegisterForm() {
  const router = useRouter();
  const registerAccount = useRegister();
  const form = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { displayName: "", email: "", password: "", confirmPassword: "" },
  });
  const { errors, isSubmitting } = form.formState;

  const onSubmit = form.handleSubmit(async ({ displayName, email, password }) => {
    try {
      await registerAccount.mutateAsync({ displayName, email, password });
      // Onboarding: the user's camera next, which they can skip (PHASE-4-PLAN §14.3).
      router.replace("/equipment/new?welcome=1");
    } catch (error) {
      if (!applyServerErrors(error, form.setError)) {
        form.setError("root", { message: registerErrorMessage(error) });
      }
    }
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4" aria-label="Create account">
      <FormAlert message={errors.root?.message} />
      <FormField
        id="displayName"
        label="Display name"
        autoComplete="nickname"
        error={errors.displayName?.message}
        {...form.register("displayName")}
      />
      <FormField
        id="email"
        label="Email"
        type="email"
        autoComplete="email"
        inputMode="email"
        error={errors.email?.message}
        {...form.register("email")}
      />
      <FormField
        id="password"
        label="Password"
        type="password"
        autoComplete="new-password"
        hint={`At least ${PASSWORD_MIN} characters. A short phrase works well.`}
        error={errors.password?.message}
        {...form.register("password")}
      />
      <FormField
        id="confirmPassword"
        label="Confirm password"
        type="password"
        autoComplete="new-password"
        error={errors.confirmPassword?.message}
        {...form.register("confirmPassword")}
      />
      <Button type="submit" size="lg" className="h-10" disabled={isSubmitting}>
        {isSubmitting ? "Creating account…" : "Create account"}
      </Button>
      <p className="text-center text-sm text-muted-foreground">
        Already have an account?{" "}
        <Link href="/login" className="text-primary underline-offset-4 hover:underline">
          Sign in
        </Link>
      </p>
    </form>
  );
}

function registerErrorMessage(error: unknown): string {
  if (isApiError(error)) {
    switch (error.code) {
      case "INVALID_CREDENTIALS":
        // Registration does not reveal existing accounts, so the follow-up sign-in fails instead.
        return "We couldn't sign you in. If you already have an account with this email, sign in with your existing password.";
      case "REGISTRATION_DISABLED":
        return "Registration is currently closed.";
    }
  }
  return userMessage(error);
}
