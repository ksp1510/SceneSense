"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useKits } from "../hooks";
import { KitEditor } from "./kit-editor";

/**
 * Adding a kit. After registration (`welcome`) it is the onboarding step and can be skipped
 * (PHASE-4-PLAN §14.3).
 */
export function AddKitScreen({ welcome }: { welcome: boolean }) {
  const router = useRouter();
  return (
    <div className="grid gap-6">
      <header className="grid gap-1">
        <h1 className="text-2xl font-semibold tracking-tight">
          {welcome ? "Tell SceneSense about your camera" : "Add equipment"}
        </h1>
        <p className="text-sm text-muted-foreground">
          Settings are calculated for your camera and lens: their ISO range, shutter speeds,
          apertures and stabilisation.
        </p>
        {welcome ? (
          <Link href="/home" className="text-sm text-primary underline-offset-4 hover:underline">
            Skip for now: use a generic profile until you add yours
          </Link>
        ) : null}
      </header>
      <KitEditor onSaved={() => router.replace(welcome ? "/home" : "/profile#equipment")} />
    </div>
  );
}

export function EditKitScreen({ id }: { id: string }) {
  const router = useRouter();
  const kits = useKits();
  const kit = kits.data?.find((k) => k.id === id);

  return (
    <div className="grid gap-6">
      <header className="grid gap-1">
        <h1 className="text-2xl font-semibold tracking-tight">Edit equipment</h1>
        <Link
          href="/profile#equipment"
          className="text-sm text-primary underline-offset-4 hover:underline"
        >
          Back to my equipment
        </Link>
      </header>
      {kits.isError ? (
        <p role="alert" className="text-sm text-destructive">
          Your equipment couldn&apos;t be loaded. Try again later.
        </p>
      ) : !kits.data ? (
        <p className="text-sm text-muted-foreground">Loading…</p>
      ) : !kit ? (
        <p role="alert" className="text-sm text-destructive">
          This equipment wasn&apos;t found. It may have been deleted.
        </p>
      ) : (
        <KitEditor kit={kit} onSaved={() => router.replace("/profile#equipment")} />
      )}
    </div>
  );
}
