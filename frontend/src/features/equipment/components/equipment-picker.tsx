"use client";

import Link from "next/link";
import { useId } from "react";
import { Label } from "@/components/ui/label";
import type { EquipmentChoice } from "@/features/recommendations/equipment";
import type { GenericProfile } from "@/features/recommendations/schemas";
import { choiceValue, parseChoiceValue, savedLens } from "../choice";
import type { Kit } from "../schemas";
import { partSourceLabels } from "./verification";

/**
 * The equipment the settings are for (PHASE-4-PLAN §14.3): a lens of one of the user's kits, a
 * generic profile, or the camera and lens entered in this browser. Only usable lenses are offered.
 */
export function EquipmentPicker({
  current,
  stored,
  kits,
  profiles,
  onChoose,
}: {
  current: EquipmentChoice | null;
  stored: EquipmentChoice | null;
  kits: Kit[] | undefined;
  profiles: GenericProfile[] | undefined;
  onChoose: (choice: EquipmentChoice) => void;
}) {
  const id = useId();
  const usable = (kits ?? []).filter(
    (k) => k.camera.available && k.lenses.some((l) => l.available),
  );
  const custom = stored?.kind === "custom" ? stored : null;
  const kit =
    current?.kind === "saved" ? kits?.find((k) => k.id === current.equipmentId) : undefined;
  const lens =
    current?.kind === "saved" && kits
      ? savedLens(kits, current.equipmentId, current.lensIndex)
      : undefined;

  return (
    <div className="grid gap-1.5 text-sm">
      <Label htmlFor={id}>Your equipment</Label>
      <select
        id={id}
        className="h-10 rounded-lg border border-input bg-transparent px-2.5 text-sm outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
        value={choiceValue(current)}
        aria-describedby={`${id}-hint`}
        onChange={(e) => {
          const next = parseChoiceValue(e.target.value, custom);
          if (next) {
            onChoose(next);
          }
        }}
      >
        {current ? null : <option value="">Choose your equipment</option>}
        {usable.map((k) => (
          <optgroup key={k.id} label={k.nickname}>
            {k.lenses
              .filter((l) => l.available)
              .map((l) => (
                <option key={l.index} value={`saved:${k.id}:${l.index}`}>
                  {k.camera.name} with {l.name}
                </option>
              ))}
          </optgroup>
        ))}
        {custom ? (
          <optgroup label="On this device">
            <option value="custom">
              {custom.equipment.camera.name ?? "Your camera"} with{" "}
              {custom.equipment.lens.name ?? "your lens"}
            </option>
          </optgroup>
        ) : null}
        {profiles && profiles.length > 0 ? (
          <optgroup label="Generic profiles (safe limits for the type)">
            {profiles.map((p) => (
              <option key={p.id} value={`generic:${p.id}`}>
                {p.name}
              </option>
            ))}
          </optgroup>
        ) : null}
      </select>
      <p id={`${id}-hint`} className="text-muted-foreground">
        {kit && lens && kit.camera.source && lens.source
          ? `Camera: ${partSourceLabels[kit.camera.source]}. Lens: ${partSourceLabels[lens.source]}.`
          : current?.kind === "generic"
            ? "A generic profile uses safe limits that every camera of the type has."
            : current?.kind === "custom"
              ? "Your own values, saved on this device."
              : "Choose a kit, or a generic profile if yours isn't saved yet."}
      </p>
      <Link href="/profile#equipment" className="text-primary underline-offset-4 hover:underline">
        Manage my equipment
      </Link>
    </div>
  );
}
