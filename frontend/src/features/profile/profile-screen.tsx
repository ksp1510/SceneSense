"use client";

import { LogOut } from "lucide-react";
import { useRouter } from "next/navigation";
import { Button } from "@/components/ui/button";
import { useLogout, useSession } from "@/features/auth/hooks";
import { MoveBrowserGear } from "@/features/equipment/components/move-browser-gear";
import { MyEquipment } from "@/features/equipment/components/my-equipment";

const EXPERIENCE_LABELS = {
  BEGINNER: "Beginner",
  INTERMEDIATE: "Intermediate",
  ADVANCED: "Advanced",
  PROFESSIONAL: "Professional",
} as const;

export function ProfileScreen() {
  const { data: user } = useSession();
  const logout = useLogout();
  const router = useRouter();

  if (!user) {
    return null;
  }

  const memberSince = user.createdAt
    ? new Intl.DateTimeFormat(undefined, { dateStyle: "long" }).format(new Date(user.createdAt))
    : null;

  return (
    <div className="grid gap-6">
      <h1 className="text-2xl font-semibold tracking-tight">Profile</h1>

      <section
        className="grid gap-4 rounded-xl border border-border bg-card p-5"
        aria-label="Account"
      >
        <dl className="grid gap-3 text-sm">
          <Row label="Name" value={user.displayName} />
          <Row label="Email" value={user.email} />
          <Row label="Experience" value={EXPERIENCE_LABELS[user.preferences.experienceLevel]} />
          {memberSince ? <Row label="Member since" value={memberSince} /> : null}
        </dl>
      </section>

      <MoveBrowserGear />
      <MyEquipment />

      <section className="grid gap-1 rounded-xl border border-dashed border-border p-5 text-sm">
        <p className="font-medium">Preferences</p>
        <p className="text-muted-foreground">
          Editing your preferences isn&apos;t available yet; no phase plans it so far.
        </p>
      </section>

      <Button
        variant="outline"
        size="lg"
        className="h-10 justify-self-start"
        disabled={logout.isPending}
        onClick={async () => {
          await logout.mutateAsync().catch(() => undefined);
          router.replace("/login");
        }}
      >
        <LogOut aria-hidden />
        {logout.isPending ? "Signing out…" : "Sign out"}
      </Button>
    </div>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="grid grid-cols-[8rem_1fr] gap-2">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="min-w-0 break-words">{value}</dd>
    </div>
  );
}
