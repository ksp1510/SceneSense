"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useForm, useWatch } from "react-hook-form";
import { FormField } from "@/components/common/form-field";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import {
  customEquipmentFormSchema,
  genericProfileToForm,
  type CustomEquipmentForm,
} from "@/features/recommendations/equipment";
import { sensorFormatLabels, stabilisationLabels } from "@/features/recommendations/labels";
import {
  SENSOR_FORMAT,
  STABILISATION_PRESENCE,
  type GenericProfile,
} from "@/features/recommendations/schemas";
import {
  FASTEST_SHUTTER_OPTIONS,
  ISO_MAXIMUM_OPTIONS,
  ISO_MINIMUM_OPTIONS,
  SLOWEST_SHUTTER_OPTIONS,
} from "@/features/recommendations/stops";

const SENSOR_OPTIONS = SENSOR_FORMAT.map((f) => ({ value: f, label: sensorFormatLabels[f] }));
export const STABILISATION_OPTIONS = STABILISATION_PRESENCE.map((p) => ({
  value: p,
  label: stabilisationLabels[p],
}));

/**
 * The user's own camera and lens, starting from a generic profile's safe values (PHASE-5-PLAN S3).
 * Used for a kit whose camera isn't in the catalogue.
 */
export function OwnEquipmentForm({
  profiles,
  initial,
  onSave,
  submitLabel,
}: {
  profiles: GenericProfile[];
  initial: CustomEquipmentForm;
  onSave: (form: CustomEquipmentForm) => void;
  submitLabel: string;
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
        {submitLabel}
      </Button>
    </form>
  );
}
