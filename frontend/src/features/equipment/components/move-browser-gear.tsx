"use client";

import { useState, useSyncExternalStore } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { saveEquipmentChoice } from "@/features/recommendations/equipment";
import { useEquipmentChoice } from "@/features/recommendations/hooks";
import { userMessage } from "@/lib/api/errors";
import { useCreateKit, useKits } from "../hooks";
import {
  declineMove,
  movedKitRequest,
  MOVED_KIT_NAME,
  readMoveDeclined,
  shouldOfferMove,
} from "../move";

const noSubscribe = () => () => {};

/**
 * Offers to save the camera and lens entered in this browser (Phase 5) to the account
 * (PHASE-4-PLAN §6.3, S9). Saved: the browser copy is replaced by the saved kit. Declined: the
 * browser copy keeps working and the offer isn't shown again in this browser.
 */
export function MoveBrowserGear() {
  const { choice } = useEquipmentChoice();
  const kits = useKits();
  const create = useCreateKit();
  const storedDeclined = useSyncExternalStore(noSubscribe, readMoveDeclined, () => true);
  const [declined, setDeclined] = useState(false);

  if (
    choice?.kind !== "custom" ||
    !shouldOfferMove({ stored: choice, kits: kits.data, declined: storedDeclined || declined })
  ) {
    return null;
  }
  const { camera, lens } = choice.equipment;

  return (
    <section
      aria-label="Save your equipment to your account"
      className="grid gap-3 rounded-xl border border-primary/40 bg-card p-4 text-sm"
    >
      <p>
        This device has your {camera.name ?? "camera"} with {lens.name ?? "lens"}. Save it to your
        account as &ldquo;{MOVED_KIT_NAME}&rdquo; to use it on any device?
      </p>
      <FormAlert message={create.error ? userMessage(create.error) : null} />
      <div className="flex flex-wrap gap-2">
        <Button
          className="h-9"
          disabled={create.isPending}
          onClick={() =>
            create.mutate(movedKitRequest(choice), {
              onSuccess: (kit) =>
                saveEquipmentChoice({ kind: "saved", equipmentId: kit.id, lensIndex: 0 }),
            })
          }
        >
          {create.isPending ? "Saving…" : "Save to my account"}
        </Button>
        <Button
          variant="outline"
          className="h-9"
          onClick={() => {
            declineMove();
            setDeclined(true);
          }}
        >
          Not now
        </Button>
      </div>
    </section>
  );
}
