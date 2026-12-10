import type { Metadata } from "next";
import { Suspense } from "react";
import { LoginForm } from "@/features/auth/components/login-form";

export const metadata: Metadata = { title: "Sign in" };

export default function LoginPage() {
  return (
    <>
      <h1 className="mb-1 text-xl font-semibold">Sign in</h1>
      <p className="mb-6 text-sm text-muted-foreground">Welcome back.</p>
      {/* The form reads ?returnTo, which is only known at request time. */}
      <Suspense>
        <LoginForm />
      </Suspense>
    </>
  );
}
