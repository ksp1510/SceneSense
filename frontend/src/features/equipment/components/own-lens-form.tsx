"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useForm, useWatch } from "react-hook-form";
import { FormField } from "@/components/common/form-field";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import {
  EMPTY_OWN_LENS_FORM,
  ownLensFormSchema,
  ownLensFormToLens,
  type CustomEquipment,
  type OwnLensForm,
} from "@/features/recommendations/equipment";
import { STABILISATION_OPTIONS } from "./own-equipment-form";

/** A lens the catalogue doesn't list, for a catalogue camera. Values from the lens's manual. */
export function OwnLensForm({
  onAdd,
  onCancel,
}: {
  onAdd: (lens: CustomEquipment["lens"]) => void;
  onCancel: () => void;
}) {
  const form = useForm<OwnLensForm>({
    resolver: zodResolver(ownLensFormSchema),
    defaultValues: EMPTY_OWN_LENS_FORM,
  });
  const { errors } = form.formState;
  const stabilised = useWatch({ control: form.control, name: "lensStabilisation" }) === "YES";

  return (
    <fieldset className="grid gap-3 rounded-lg border border-border p-4">
      <legend className="px-1 text-sm font-medium">A lens that isn&apos;t listed</legend>
      <FormField
        id="own-lens-name"
        label="Lens name (optional)"
        error={errors.lensName?.message}
        {...form.register("lensName")}
      />
      <div className="grid gap-3 sm:grid-cols-2">
        <FormField
          id="own-lens-focal-minimum"
          label="Shortest focal length (mm)"
          inputMode="decimal"
          error={errors.focalLengthMinimumMm?.message}
          {...form.register("focalLengthMinimumMm")}
        />
        <FormField
          id="own-lens-focal-maximum"
          label="Longest focal length (mm)"
          inputMode="decimal"
          hint="The same as the shortest for a prime lens."
          error={errors.focalLengthMaximumMm?.message}
          {...form.register("focalLengthMaximumMm")}
        />
        <FormField
          id="own-lens-aperture-wide"
          label="Widest aperture, short end (f/)"
          inputMode="decimal"
          error={errors.maximumApertureWide?.message}
          {...form.register("maximumApertureWide")}
        />
        <FormField
          id="own-lens-aperture-tele"
          label="Widest aperture, long end (f/)"
          inputMode="decimal"
          hint="The same as the short end for a constant-aperture lens."
          error={errors.maximumApertureTele?.message}
          {...form.register("maximumApertureTele")}
        />
        <FormField
          id="own-lens-aperture-minimum"
          label="Narrowest aperture (f/)"
          inputMode="decimal"
          error={errors.minimumAperture?.message}
          {...form.register("minimumAperture")}
        />
        <SelectField
          id="own-lens-stabilisation"
          label="Lens stabilisation"
          options={STABILISATION_OPTIONS}
          {...form.register("lensStabilisation")}
        />
        {stabilised ? (
          <FormField
            id="own-lens-stabilisation-stops"
            label="Rated stops (optional)"
            inputMode="decimal"
            error={errors.lensStabilisationStops?.message}
            {...form.register("lensStabilisationStops")}
          />
        ) : null}
      </div>
      <div className="flex flex-wrap gap-2">
        <Button
          type="button"
          className="h-10"
          onClick={form.handleSubmit((values) => onAdd(ownLensFormToLens(values)))}
        >
          Add this lens
        </Button>
        <Button type="button" variant="outline" className="h-10" onClick={onCancel}>
          Cancel
        </Button>
      </div>
    </fieldset>
  );
}
