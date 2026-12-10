"use client";

import { Aperture } from "lucide-react";
import Link from "next/link";
import { useSession } from "@/features/auth/hooks";

/** What is coming, by phase. Nothing here pretends to work before its phase ships. */
const ROADMAP = [
  {
    phase: "Phase 3",
    title: "Scene analysis",
    text: "Subject, lighting, movement and difficult conditions, with confidence.",
  },
  {
    phase: "Phase 4",
    title: "My camera equipment",
    text: "Your camera bodies and lenses, from verified specifications.",
  },
  {
    phase: "Phase 5",
    title: "Settings recommendations",
    text: "Aperture, shutter, ISO and focus for your camera, and why.",
  },
  {
    phase: "Phase 6",
    title: "Learning Centre",
    text: "Photography fundamentals linked to each recommendation.",
  },
  { phase: "Phase 7", title: "History", text: "Saved analyses, notes and feedback." },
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
