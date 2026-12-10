import { Aperture } from "lucide-react";
import { env } from "@/lib/env";

export default function AuthLayout({ children }: { children: React.ReactNode }) {
  return (
    <main className="flex min-h-dvh flex-col items-center justify-center px-4 py-10">
      <div className="mb-8 flex items-center gap-2 text-lg font-semibold">
        <Aperture className="size-7 text-primary" aria-hidden />
        {env.appName}
      </div>
      <div className="w-full max-w-sm rounded-2xl border border-border bg-card p-6 shadow-lg">
        {children}
      </div>
    </main>
  );
}
