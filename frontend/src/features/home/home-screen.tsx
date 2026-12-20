"use client";

import { Aperture, BookOpen, Camera } from "lucide-react";
import Link from "next/link";
import { useSession } from "@/features/auth/hooks";
import { MoveBrowserGear } from "@/features/equipment/components/move-browser-gear";
import { useKits } from "@/features/equipment/hooks";
import { RecentAnalyses } from "@/features/history/components/recent-analyses";

/** What is coming, by phase. Nothing here pretends to work before its phase ships. */
const ROADMAP = [
  {
    phase: "Phase 4",
    title: "Verified camera specifications",
    text: "Catalogue cameras and lenses checked against their manufacturers' documents.",
  },
] as const;

export function HomeScreen() {
  const { data: user } = useSession();
  return (
    <div className="grid gap-8">
      <header className="grid gap-1">
        <p className="text-sm text-muted-foreground">
          Welcome{user ? `, ${user.displayName}` : ""}
        </p>
        <h1 className="text-2xl font-semibold tracking-tight">SceneSense</h1>
        <p className="text-sm text-muted-foreground">
          Camera settings for the scene in front of you, with the reasons behind them. Your phone
          observes the scene; you apply the settings on your own camera.
        </p>
      </header>

      <Link
        href="/analyze"
        className="flex items-center gap-4 rounded-xl border border-primary/40 bg-card p-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <Aperture className="size-8 shrink-0 text-primary" aria-hidden />
        <span className="grid gap-0.5">
          <span className="font-medium">Scene Analyzer</span>
          <span className="text-sm text-muted-foreground">
            Point your phone at a scene and capture a frame.
          </span>
        </span>
      </Link>

      <Link
        href="/learn"
        className="flex items-center gap-4 rounded-xl border border-border bg-card p-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <BookOpen className="size-8 shrink-0 text-primary" aria-hidden />
        <span className="grid gap-0.5">
          <span className="font-medium">Learning Centre</span>
          <span className="text-sm text-muted-foreground">
            Guides to the settings behind every recommendation.
          </span>
        </span>
      </Link>

      <MoveBrowserGear />
      <AddEquipmentPrompt />
      <RecentAnalyses />

      <section aria-labelledby="coming-next" className="grid gap-3">
        <h2 id="coming-next" className="text-sm font-medium">
          Being built
        </h2>
        <ul className="grid gap-3 sm:grid-cols-2">
          {ROADMAP.map((item) => (
            <li key={item.title} className="grid gap-1 rounded-xl border border-border bg-card p-4">
              <span className="text-xs font-medium text-primary">{item.phase}</span>
              <span className="font-medium">{item.title}</span>
              <span className="text-sm text-muted-foreground">{item.text}</span>
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}

/** Shown while the account has no saved equipment (PHASE-4-PLAN §14.3). */
function AddEquipmentPrompt() {
  const kits = useKits();
  if (!kits.data || kits.data.length > 0) {
    return null;
  }
  return (
    <Link
      href="/equipment/new"
      className="flex items-center gap-4 rounded-xl border border-border bg-card p-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
    >
      <Camera className="size-8 shrink-0 text-primary" aria-hidden />
      <span className="grid gap-0.5">
        <span className="font-medium">Add your camera</span>
        <span className="text-sm text-muted-foreground">
          Settings fit your own camera and lenses better than a generic profile.
        </span>
      </span>
    </Link>
  );
}
