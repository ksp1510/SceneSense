"use client";

import { AlertTriangle, Plus, Star } from "lucide-react";
import Link from "next/link";
import { useId, useState } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { userMessage } from "@/lib/api/errors";
import { useDeleteKit, useKits, useMakeDefaultKit } from "../hooks";
import type { Kit } from "../schemas";
import { partSourceLabels } from "./verification";

/** Profile → My equipment (PHASE-4-PLAN §14.3): the account's kits. */
export function MyEquipment() {
  const ids = useId();
  const kits = useKits();

  return (
    <section
      id="equipment"
      aria-labelledby={`${ids}-title`}
      className="grid gap-4 rounded-xl border border-border bg-card p-5"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <div className="grid gap-1">
          <h2 id={`${ids}-title`} className="font-medium">
            My equipment
          </h2>
          <p className="text-sm text-muted-foreground">
            Settings are calculated for the camera and lens you choose. Saved to your account.
          </p>
        </div>
        <Link
          href="/equipment/new"
          className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-border px-3 text-sm outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          <Plus className="size-4" aria-hidden />
          Add equipment
        </Link>
      </div>

      {kits.isError ? (
        <p role="alert" className="text-sm text-destructive">
          Your equipment couldn&apos;t be loaded. Try again later.
        </p>
      ) : !kits.data ? (
        <p className="text-sm text-muted-foreground">Loading…</p>
      ) : kits.data.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          No equipment saved yet. Add your camera and lenses, or pick a generic profile when you get
          settings.
        </p>
      ) : (
        <ul className="grid gap-3">
          {kits.data.map((kit) => (
            <li key={kit.id}>
              <KitCard kit={kit} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function KitCard({ kit }: { kit: Kit }) {
  const [confirming, setConfirming] = useState(false);
  const remove = useDeleteKit();
  const makeDefault = useMakeDefaultKit();
  const error = remove.error ?? makeDefault.error;
  const unavailable = !kit.camera.available || kit.lenses.some((l) => !l.available);

  return (
    <article
      aria-label={kit.nickname}
      className="grid gap-3 rounded-lg border border-border p-4 text-sm"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="font-medium">{kit.nickname}</h3>
        {kit.isDefault ? (
          <span className="inline-flex items-center gap-1 text-xs text-primary">
            <Star className="size-3" aria-hidden />
            Default
          </span>
        ) : null}
      </div>
      <dl className="grid gap-1">
        <Part
          term="Camera"
          name={kit.camera.name}
          source={kit.camera.source}
          available={kit.camera.available}
        />
        {kit.lenses.map((l) => (
          <Part
            key={l.index}
            term="Lens"
            name={l.name}
            source={l.source}
            available={l.available}
            note={l.cropMode ? "the camera crops the frame for it" : undefined}
          />
        ))}
      </dl>
      {unavailable ? (
        <p className="flex items-start gap-2 text-destructive">
          <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
          Part of this kit isn&apos;t available here, so it can&apos;t be used for settings. Edit
          the kit to replace it.
        </p>
      ) : null}

      <FormAlert message={error ? userMessage(error) : null} />

      {confirming ? (
        <div role="group" aria-label="Confirm deletion" className="grid gap-2">
          <p>Delete &ldquo;{kit.nickname}&rdquo;? This can&apos;t be undone.</p>
          <div className="flex flex-wrap gap-2">
            <Button
              variant="destructive"
              className="h-9"
              disabled={remove.isPending}
              onClick={() => remove.mutate(kit.id)}
            >
              {remove.isPending ? "Deleting…" : "Delete permanently"}
            </Button>
            <Button variant="outline" className="h-9" onClick={() => setConfirming(false)}>
              Keep it
            </Button>
          </div>
        </div>
      ) : (
        <div className="flex flex-wrap gap-2">
          <Link
            href={`/equipment/edit?id=${encodeURIComponent(kit.id)}`}
            className="inline-flex h-9 items-center rounded-lg border border-border px-3 outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            Edit
          </Link>
          {!kit.isDefault ? (
            <Button
              variant="outline"
              className="h-9"
              disabled={makeDefault.isPending}
              onClick={() => makeDefault.mutate(kit.id)}
            >
              Make default
            </Button>
          ) : null}
          <Button variant="outline" className="h-9" onClick={() => setConfirming(true)}>
            Delete
          </Button>
        </div>
      )}
    </article>
  );
}

function Part({
  term,
  name,
  source,
  available,
  note,
}: {
  term: string;
  name: string | null;
  source: Kit["camera"]["source"];
  available: boolean;
  note?: string;
}) {
  return (
    <div className="flex flex-wrap gap-x-2">
      <dt className="text-muted-foreground">{term}</dt>
      <dd>
        {available && name ? name : "Not available here"}
        {available && source ? (
          <span className="text-muted-foreground">
            {" "}
            · {partSourceLabels[source]}
            {note ? `; ${note}` : ""}
          </span>
        ) : null}
      </dd>
    </div>
  );
}
