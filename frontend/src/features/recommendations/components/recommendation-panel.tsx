"use client";

import { Camera, SlidersHorizontal } from "lucide-react";
import Link from "next/link";
import { useId, useState } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { FormField } from "@/components/common/form-field";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import { isApiError, userMessage } from "@/lib/api/errors";
import type { MeterReadingInput } from "../api";
import { focalRange, toEquipmentRequest, type EquipmentChoice } from "../equipment";
import { parseFocalLength } from "../forms";
import { useEquipmentChoice, useGenericProfiles, useIntents, useRecommendation } from "../hooks";
import type { GenericProfile } from "../schemas";
import { MeterReadingForm } from "./meter-reading-form";
import { RecommendationView } from "./recommendation-view";

/**
 * Camera settings for one scene analysis: choose the equipment and intent, get the engine's
 * recommendation, then refine it with the camera's meter reading.
 */
export function RecommendationPanel({ sceneAnalysisId }: { sceneAnalysisId: string }) {
  const { choice, save } = useEquipmentChoice();
  const profiles = useGenericProfiles();
  const intents = useIntents();
  const recommendation = useRecommendation();
  const ids = useId();

  const [intent, setIntent] = useState<string | null>(null);
  const [focalText, setFocalText] = useState("");
  const [focalError, setFocalError] = useState<string | null>(null);

  const selectedIntent = intent ?? intents.data?.find((i) => i.isDefault)?.id ?? null;
  const range = choice ? focalRange(choice, profiles.data) : null;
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
    recommendation.mutate({
      sceneAnalysisId,
      equipment: toEquipmentRequest(choice),
      intent: selectedIntent ?? undefined,
      focalLengthMm,
      meterReading,
    });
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
        {choice ? (
          <EquipmentSummary choice={choice} profiles={profiles.data} />
        ) : (
          <ChooseEquipment
            profiles={profiles.data}
            loading={profiles.isPending}
            onChoose={(profileId) => save({ kind: "generic", profileId })}
          />
        )}

        {intents.data && intents.data.length > 0 ? (
          <fieldset className="grid gap-2">
            <legend className="mb-1 text-sm font-medium">Creative intent</legend>
            {intents.data.map((i) => (
              <label key={i.id} className="flex items-start gap-2 text-sm">
                <input
                  type="radio"
                  name={`${ids}-intent`}
                  value={i.id}
                  checked={selectedIntent === i.id}
                  onChange={() => setIntent(i.id)}
                  className="mt-1"
                />
                <span>
                  <span className="font-medium">{i.name}</span>
                  <span className="block text-muted-foreground">{i.description}</span>
                </span>
              </label>
            ))}
          </fieldset>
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

function EquipmentSummary({
  choice,
  profiles,
}: {
  choice: EquipmentChoice;
  profiles: GenericProfile[] | undefined;
}) {
  const text =
    choice.kind === "custom"
      ? `${choice.equipment.camera.name ?? "Your camera"} with ${choice.equipment.lens.name ?? "your lens"}`
      : (profiles?.find((p) => p.id === choice.profileId)?.name ?? "Generic profile");
  return (
    <div className="flex flex-wrap items-baseline justify-between gap-2 text-sm">
      <p>
        <span className="text-muted-foreground">Equipment: </span>
        {text}
        {choice.kind === "generic" ? (
          <span className="text-muted-foreground"> (generic)</span>
        ) : null}
      </p>
      <Link href="/profile#equipment" className="text-primary underline-offset-4 hover:underline">
        Change
      </Link>
    </div>
  );
}

function ChooseEquipment({
  profiles,
  loading,
  onChoose,
}: {
  profiles: GenericProfile[] | undefined;
  loading: boolean;
  onChoose: (profileId: string) => void;
}) {
  return (
    <div className="grid gap-2 text-sm">
      <SelectField
        id="choose-generic-profile"
        label="Your equipment"
        placeholder={loading ? "Loading…" : "Choose the closest type"}
        options={(profiles ?? []).map((p) => ({ value: p.id, label: p.name }))}
        onChange={(e) => {
          if (e.target.value) {
            onChoose(e.target.value);
          }
        }}
        hint="A generic profile uses safe limits that every camera of the type has."
      />
      <Link href="/profile#equipment" className="text-primary underline-offset-4 hover:underline">
        Or enter your own camera and lens
      </Link>
    </div>
  );
}
