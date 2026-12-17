"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { Check } from "lucide-react";
import { useId, useState } from "react";
import { useForm, useWatch } from "react-hook-form";
import { FormField } from "@/components/common/form-field";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import {
  customEquipmentFormSchema,
  customEquipmentToForm,
  formToCustomEquipment,
  genericProfileToForm,
  type CustomEquipmentForm,
  type EquipmentChoice,
} from "../equipment";
import { useEquipmentChoice, useGenericProfiles } from "../hooks";
import { sensorFormatLabels, stabilisationLabels } from "../labels";
import { SENSOR_FORMAT, STABILISATION_PRESENCE, type GenericProfile } from "../schemas";
import {
  FASTEST_SHUTTER_OPTIONS,
  ISO_MAXIMUM_OPTIONS,
  ISO_MINIMUM_OPTIONS,
  SLOWEST_SHUTTER_OPTIONS,
} from "../stops";

const SENSOR_OPTIONS = SENSOR_FORMAT.map((f) => ({ value: f, label: sensorFormatLabels[f] }));
const STABILISATION_OPTIONS = STABILISATION_PRESENCE.map((p) => ({
  value: p,
  label: stabilisationLabels[p],
}));

/**
 * The equipment the settings are calculated for (PHASE-5-PLAN S3): a generic profile, or the
 * user's own camera and lens, starting from a generic profile. Saved in this browser.
 */
export function EquipmentSettings() {
  const { choice, save } = useEquipmentChoice();
  const profiles = useGenericProfiles();
  const [mode, setMode] = useState<"generic" | "custom" | null>(null);
  const [saved, setSaved] = useState(false);
  const ids = useId();

  const current = mode ?? choice?.kind ?? "generic";

  function store(next: EquipmentChoice) {
    save(next);
    setSaved(true);
  }

  return (
    <section
      id="equipment"
      aria-labelledby={`${ids}-title`}
      className="grid gap-4 rounded-xl border border-border bg-card p-5"
    >
      <div className="grid gap-1">
        <h2 id={`${ids}-title`} className="font-medium">
          My equipment
        </h2>
        <p className="text-sm text-muted-foreground">
          Settings are calculated for this camera and lens. Saved on this device only.
        </p>
      </div>

      <fieldset className="grid gap-2 text-sm">
        <legend className="sr-only">Equipment type</legend>
        <label className="flex items-center gap-2">
          <input
            type="radio"
            name={`${ids}-mode`}
            checked={current === "generic"}
            onChange={() => {
              setMode("generic");
              setSaved(false);
            }}
          />
          A generic profile (quick; safe limits for the type)
        </label>
        <label className="flex items-center gap-2">
          <input
            type="radio"
            name={`${ids}-mode`}
            checked={current === "custom"}
            onChange={() => {
              setMode("custom");
              setSaved(false);
            }}
          />
          My own camera and lens (more accurate)
        </label>
      </fieldset>

      {profiles.isError ? (
        <p role="alert" className="text-sm text-destructive">
          The equipment profiles couldn&apos;t be loaded. Try again later.
        </p>
      ) : !profiles.data ? (
        <p className="text-sm text-muted-foreground">Loading…</p>
      ) : current === "generic" ? (
        <GenericChoice
          profiles={profiles.data}
          initial={choice?.kind === "generic" ? choice.profileId : profiles.data[0]?.id}
          onSave={(profileId) => store({ kind: "generic", profileId })}
        />
      ) : (
        <CustomEquipmentFormView
          profiles={profiles.data}
          initial={
            choice?.kind === "custom"
              ? customEquipmentToForm(choice.equipment)
              : genericProfileToForm(
                  profiles.data.find(
                    (p) => choice?.kind === "generic" && p.id === choice.profileId,
                  ) ?? profiles.data[0],
                )
          }
          onSave={(form) => store({ kind: "custom", equipment: formToCustomEquipment(form) })}
        />
      )}

      {saved ? (
        <p role="status" className="flex items-center gap-2 text-sm text-primary">
          <Check className="size-4" aria-hidden />
          Saved
        </p>
      ) : null}
    </section>
  );
}

function GenericChoice({
  profiles,
  initial,
  onSave,
}: {
  profiles: GenericProfile[];
  initial: string | undefined;
  onSave: (profileId: string) => void;
}) {
  const [selected, setSelected] = useState(initial ?? "");
  const profile = profiles.find((p) => p.id === selected);
  return (
    <div className="grid gap-3">
      <SelectField
        id="generic-profile"
        label="Closest type"
        options={profiles.map((p) => ({ value: p.id, label: p.name }))}
        value={selected}
        onChange={(e) => setSelected(e.target.value)}
        hint={profile?.description}
      />
      <Button
        className="h-10 justify-self-start"
        disabled={!selected}
        onClick={() => onSave(selected)}
      >
        Save
      </Button>
    </div>
  );
}

function CustomEquipmentFormView({
  profiles,
  initial,
  onSave,
}: {
  profiles: GenericProfile[];
  initial: CustomEquipmentForm;
  onSave: (form: CustomEquipmentForm) => void;
}) {
  const form = useForm<CustomEquipmentForm>({
    resolver: zodResolver(customEquipmentFormSchema),
    defaultValues: initial,
  });
  const { errors } = form.formState;
  const bodyStabilised = useWatch({ control: form.control, name: "bodyStabilisation" }) === "YES";
  const lensStabilised = useWatch({ control: form.control, name: "lensStabilisation" }) === "YES";

  return (
    <form noValidate className="grid gap-5" onSubmit={form.handleSubmit(onSave)}>
      <SelectField
        id="start-from"
        label="Start from a generic profile"
        placeholder="Keep my values"
        options={profiles.map((p) => ({ value: p.id, label: p.name }))}
        defaultValue=""
        onChange={(e) => {
          const profile = profiles.find((p) => p.id === e.target.value);
          if (profile) {
            form.reset(genericProfileToForm(profile));
          }
        }}
        hint="Fills in safe values for the type. Change them to your camera's and lens's own figures from their manuals."
      />

      <fieldset className="grid gap-3">
        <legend className="mb-1 text-sm font-medium">Camera</legend>
        <FormField
          id="camera-name"
          label="Name (optional)"
          error={errors.cameraName?.message}
          {...form.register("cameraName")}
        />
        <SelectField
          id="sensor-format"
          label="Sensor format"
          options={SENSOR_OPTIONS}
          error={errors.sensorFormat?.message}
          {...form.register("sensorFormat")}
        />
        <div className="grid gap-3 sm:grid-cols-2">
          <SelectField
            id="iso-minimum"
            label="Lowest native ISO"
            options={ISO_MINIMUM_OPTIONS}
            error={errors.isoMinimum?.message}
            {...form.register("isoMinimum")}
          />
          <SelectField
            id="iso-maximum"
            label="Highest native ISO"
            options={ISO_MAXIMUM_OPTIONS}
            error={errors.isoMaximum?.message}
            {...form.register("isoMaximum")}
          />
          <SelectField
            id="slowest-shutter"
            label="Slowest shutter speed"
            options={SLOWEST_SHUTTER_OPTIONS}
            error={errors.slowestShutterSeconds?.message}
            {...form.register("slowestShutterSeconds")}
          />
          <SelectField
            id="fastest-shutter"
            label="Fastest shutter speed"
            options={FASTEST_SHUTTER_OPTIONS}
            error={errors.fastestShutterSeconds?.message}
            {...form.register("fastestShutterSeconds")}
          />
          <SelectField
            id="body-stabilisation"
            label="In-body stabilisation"
            options={STABILISATION_OPTIONS}
            {...form.register("bodyStabilisation")}
          />
          {bodyStabilised ? (
            <FormField
              id="body-stabilisation-stops"
              label="Rated stops (optional)"
              inputMode="decimal"
              error={errors.bodyStabilisationStops?.message}
              {...form.register("bodyStabilisationStops")}
            />
          ) : null}
        </div>
        <div className="grid gap-2 text-sm">
          <p className="font-medium">My camera has</p>
          {(
            [
              ["faceEyeDetection", "Face or eye detection autofocus"],
              ["animalDetection", "Animal detection autofocus"],
              ["tracking", "Subject tracking autofocus"],
              ["spotMetering", "Spot metering"],
              ["bracketing", "Automatic exposure bracketing"],
            ] as const
          ).map(([name, label]) => (
            <label key={name} className="flex items-center gap-2">
              <input type="checkbox" {...form.register(name)} />
              {label}
            </label>
          ))}
        </div>
      </fieldset>

      <fieldset className="grid gap-3">
        <legend className="mb-1 text-sm font-medium">Lens</legend>
        <FormField
          id="lens-name"
          label="Name (optional)"
          error={errors.lensName?.message}
          {...form.register("lensName")}
        />
        <div className="grid gap-3 sm:grid-cols-2">
          <FormField
            id="focal-minimum"
            label="Shortest focal length (mm)"
            inputMode="decimal"
            error={errors.focalLengthMinimumMm?.message}
            {...form.register("focalLengthMinimumMm")}
          />
          <FormField
            id="focal-maximum"
            label="Longest focal length (mm)"
            inputMode="decimal"
            hint="The same as the shortest for a prime lens."
            error={errors.focalLengthMaximumMm?.message}
            {...form.register("focalLengthMaximumMm")}
          />
          <FormField
            id="aperture-wide"
            label="Widest aperture, short end (f/)"
            inputMode="decimal"
            error={errors.maximumApertureWide?.message}
            {...form.register("maximumApertureWide")}
          />
          <FormField
            id="aperture-tele"
            label="Widest aperture, long end (f/)"
            inputMode="decimal"
            hint="The same as the short end for a constant-aperture lens."
            error={errors.maximumApertureTele?.message}
            {...form.register("maximumApertureTele")}
          />
          <FormField
            id="aperture-minimum"
            label="Narrowest aperture (f/)"
            inputMode="decimal"
            error={errors.minimumAperture?.message}
            {...form.register("minimumAperture")}
          />
          <SelectField
            id="lens-stabilisation"
            label="Lens stabilisation"
            options={STABILISATION_OPTIONS}
            {...form.register("lensStabilisation")}
          />
          {lensStabilised ? (
            <FormField
              id="lens-stabilisation-stops"
              label="Rated stops (optional)"
              inputMode="decimal"
              error={errors.lensStabilisationStops?.message}
              {...form.register("lensStabilisationStops")}
            />
          ) : null}
        </div>
      </fieldset>

      <Button type="submit" className="h-10 justify-self-start">
        Save my equipment
      </Button>
    </form>
  );
}
