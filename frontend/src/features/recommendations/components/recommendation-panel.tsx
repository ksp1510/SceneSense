"use client";

import { Camera, SlidersHorizontal } from "lucide-react";
import { useId, useState } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { FormField } from "@/components/common/form-field";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import { isApiError, userMessage } from "@/lib/api/errors";
import type { MeterReadingInput } from "../api";
import { effectiveChoice, isStaleSavedChoice, savedLensRanges } from "@/features/equipment/choice";
import { EquipmentPicker } from "@/features/equipment/components/equipment-picker";
import { SaveRecommendation } from "@/features/history/components/save-recommendation";
import { useKits } from "@/features/equipment/hooks";
import { clearEquipmentChoice, focalRange, toEquipmentRequest } from "../equipment";
import { parseFocalLength } from "../forms";
import { useEquipmentChoice, useGenericProfiles, useIntents, useRecommendation } from "../hooks";
import { MeterReadingForm } from "./meter-reading-form";
import { RelatedReading } from "@/features/learn/components/related-reading";
import { RecommendationView } from "./recommendation-view";

/**
 * Camera settings for one scene analysis: choose the equipment and intent, get the engine's
 * recommendation, then refine it with the camera's meter reading.
 */
export function RecommendationPanel({ sceneAnalysisId }: { sceneAnalysisId: string }) {
  const { choice: stored, save } = useEquipmentChoice();
  const profiles = useGenericProfiles();
  const kits = useKits();
  // The remembered choice if it still works, else the default kit (S8).
  const choice = effectiveChoice(stored, kits.data);
  const intents = useIntents();
  const recommendation = useRecommendation();
  const ids = useId();

  const [intent, setIntent] = useState<string | null>(null);
  const [focalText, setFocalText] = useState("");
  const [focalError, setFocalError] = useState<string | null>(null);

  const selectedIntent = intent ?? intents.data?.find((i) => i.isDefault)?.id ?? null;
  const range = choice ? focalRange(choice, profiles.data, savedLensRanges(kits.data)) : null;
  const isZoom = range !== null && range.maximum > range.minimum;

  function request(meterReading?: MeterReadingInput) {
    if (!choice) {
      return;
    }
    let focalLengthMm: number | undefined;
    if (isZoom && range) {
      const parsed = parseFocalLength(focalText, range);
      if ("error" in parsed) {
        setFocalError(parsed.error);
        return;
      }
      focalLengthMm = parsed.value;
    }
    setFocalError(null);
    recommendation.mutate(
      {
        sceneAnalysisId,
        equipment: toEquipmentRequest(choice),
        intent: selectedIntent ?? undefined,
        focalLengthMm,
        meterReading,
      },
      {
        onError: (error) => {
          // The saved kit was deleted or changed elsewhere: forget it, so the default or a fresh
          // choice is used next time. The error still shows.
          if (choice.kind === "saved" && isStaleSavedChoice(error)) {
            clearEquipmentChoice();
          }
        },
      },
    );
  }

  const serverFocalError = isApiError(recommendation.error)
    ? recommendation.error.fieldErrors?.find((e) => e.field === "focalLengthMm")?.message
    : undefined;

  return (
    <section aria-labelledby={`${ids}-title`} className="grid gap-4">
      <h2 id={`${ids}-title`} className="flex items-center gap-2 text-sm font-medium">
        <SlidersHorizontal className="size-4" aria-hidden />
        Camera settings
      </h2>

      <div className="grid gap-4 rounded-xl border border-border bg-card p-4">
        <EquipmentPicker
          current={choice}
          stored={stored}
          kits={kits.data}
          profiles={profiles.data}
          onChoose={(next) => {
            save(next);
            recommendation.reset();
            setFocalText("");
          }}
        />

        {intents.data && intents.data.length > 0 ? (
          <SelectField
            id={`${ids}-intent`}
            label="Creative intent"
            options={intents.data.map((i) => ({ value: i.id, label: i.name }))}
            value={selectedIntent ?? ""}
            onChange={(e) => setIntent(e.target.value)}
            hint={intents.data.find((i) => i.id === selectedIntent)?.description}
          />
        ) : null}

        {isZoom && range ? (
          <FormField
            id={`${ids}-focal`}
            label="Focal length (mm, optional)"
            inputMode="decimal"
            value={focalText}
            onChange={(e) => setFocalText(e.target.value)}
            hint={`${range.minimum}–${range.maximum} mm. Leave empty to plan for ${range.maximum} mm, the hardest to hand-hold.`}
            error={focalError ?? serverFocalError}
          />
        ) : null}

        <FormAlert
          message={
            recommendation.error && !serverFocalError ? userMessage(recommendation.error) : null
          }
        />

        <Button
          className="h-11"
          disabled={!choice || recommendation.isPending}
          onClick={() => request()}
        >
          <Camera aria-hidden />
          {recommendation.isPending ? "Calculating…" : "Get camera settings"}
        </Button>
      </div>

      {recommendation.data ? (
        <>
          <RecommendationView recommendation={recommendation.data} />
          <RelatedReading
            sceneAnalysisId={recommendation.data.sceneAnalysisId}
            intent={recommendation.data.intent}
          />
          {recommendation.variables ? (
            // Keyed by request, so a new recommendation starts unsaved.
            <SaveRecommendation key={recommendation.submittedAt} input={recommendation.variables} />
          ) : null}
          {recommendation.data.meteredExposure ? (
            <p className="text-sm text-muted-foreground">
              Calculated from your meter reading: {recommendation.data.meteredExposure.aperture},{" "}
              {recommendation.data.meteredExposure.shutter},{" "}
              {recommendation.data.meteredExposure.iso}.
            </p>
          ) : null}
          <MeterReadingForm
            pending={recommendation.isPending}
            onSubmit={(reading) => request(reading)}
          />
        </>
      ) : null}
    </section>
  );
}
