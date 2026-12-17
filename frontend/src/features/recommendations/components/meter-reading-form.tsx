"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { Gauge } from "lucide-react";
import { useForm } from "react-hook-form";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import type { MeterReadingInput } from "../api";
import { meterReadingFormSchema, toMeterReading, type MeterReadingForm } from "../forms";
import { APERTURE_OPTIONS, ISO_OPTIONS, SHUTTER_OPTIONS } from "../stops";

/**
 * The camera-meter loop (ADR-0005): the phone can't measure light, so the user's own camera
 * meters the scene and the engine works out exact settings from that.
 */
export function MeterReadingForm({
  pending,
  onSubmit,
}: {
  pending: boolean;
  onSubmit: (reading: MeterReadingInput) => void;
}) {
  const form = useForm<MeterReadingForm>({
    resolver: zodResolver(meterReadingFormSchema),
    defaultValues: { aperture: "", shutterSeconds: "", iso: "" },
  });
  const { errors } = form.formState;

  return (
    <form
      noValidate
      aria-labelledby="meter-title"
      className="grid gap-3 rounded-xl border border-primary/40 bg-card p-4"
      onSubmit={form.handleSubmit((values) => onSubmit(toMeterReading(values)))}
    >
      <h3 id="meter-title" className="flex items-center gap-2 text-sm font-medium">
        <Gauge className="size-4 text-primary" aria-hidden />
        Exact settings from your camera&apos;s meter
      </h3>
      <p className="text-sm text-muted-foreground">
        Set your camera to aperture priority with the aperture above and exposure compensation at 0.
        Point it at the scene, half-press the shutter button, and enter what it shows.
      </p>
      <div className="grid gap-3 sm:grid-cols-3">
        <SelectField
          id="meter-aperture"
          label="Aperture"
          placeholder="Choose"
          options={APERTURE_OPTIONS}
          error={errors.aperture?.message}
          {...form.register("aperture")}
        />
        <SelectField
          id="meter-shutter"
          label="Shutter speed"
          placeholder="Choose"
          options={SHUTTER_OPTIONS}
          error={errors.shutterSeconds?.message}
          {...form.register("shutterSeconds")}
        />
        <SelectField
          id="meter-iso"
          label="ISO"
          placeholder="Choose"
          options={ISO_OPTIONS}
          error={errors.iso?.message}
          {...form.register("iso")}
        />
      </div>
      <Button
        type="submit"
        variant="outline"
        className="h-10 justify-self-start"
        disabled={pending}
      >
        {pending ? "Calculating…" : "Calculate exact settings"}
      </Button>
    </form>
  );
}
