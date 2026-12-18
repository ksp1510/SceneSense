"use client";

import { Plus, Trash2 } from "lucide-react";
import { useDeferredValue, useId, useState } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { FormField } from "@/components/common/form-field";
import { SelectField } from "@/components/common/select-field";
import { Button } from "@/components/ui/button";
import {
  customEquipmentToForm,
  formToCustomEquipment,
  genericProfileToForm,
} from "@/features/recommendations/equipment";
import { useGenericProfiles } from "@/features/recommendations/hooks";
import {
  useCameraDetail,
  useCameras,
  useCreateKit,
  useLensDetail,
  useLensesFor,
  useManufacturers,
  useReplaceKit,
} from "../hooks";
import {
  draftProblems,
  kitToDraft,
  saveErrorMessage,
  saveErrorTarget,
  toKitRequest,
  EMPTY_DRAFT,
  MAX_LENSES,
  MAX_NICKNAME,
  type KitDraft,
  type LensDraft,
} from "../kit";
import { CAMERA_TYPE, type CameraType, type Kit, type LensSummary } from "../schemas";
import { OwnEquipmentForm } from "./own-equipment-form";
import { OwnLensForm } from "./own-lens-form";
import { SourceLinks, VerificationBadge } from "./verification";

const TYPE_LABELS: Record<CameraType, string> = {
  DSLR: "DSLR",
  MIRRORLESS: "Mirrorless",
  COMPACT: "Compact",
  BRIDGE: "Bridge",
};

/**
 * Adds or edits a kit (PHASE-4-PLAN §14.3): manufacturer → camera → lenses that fit → name. At
 * each step the user can enter their own values instead, since the catalogue may not list their
 * gear (and lists nothing verified until the owner checks the entries).
 */
export function KitEditor({ kit, onSaved }: { kit?: Kit; onSaved: (kit: Kit) => void }) {
  const ids = useId();
  const [draft, setDraft] = useState<KitDraft>(() => (kit ? kitToDraft(kit) : EMPTY_DRAFT));
  const [cameraMode, setCameraMode] = useState<"catalogue" | "own">(
    kit?.camera.userEntered ? "own" : "catalogue",
  );
  const [submitted, setSubmitted] = useState(false);
  const create = useCreateKit();
  const replace = useReplaceKit();
  const save = kit ? replace : create;

  const catalogueCameraId = draft.camera?.kind === "catalogue" ? draft.camera.id : null;
  const lenses = useLensesFor(catalogueCameraId);
  const builtIn = lenses.data?.find((l) => l.lensMount === "FIXED") ?? null;
  const finalDraft: KitDraft = builtIn
    ? { ...draft, lenses: [{ kind: "catalogue", id: builtIn.id }] }
    : draft;

  const problems = submitted ? draftProblems(finalDraft) : [];
  const problem = (field: string) => problems.find((p) => p.field === field)?.message;
  const target = save.error ? saveErrorTarget(save.error) : null;
  const serverError = (where: string) =>
    target === where ? saveErrorMessage(save.error) : undefined;

  function update(next: Partial<KitDraft>) {
    setDraft((d) => ({ ...d, ...next }));
    save.reset();
  }

  function submit() {
    setSubmitted(true);
    if (draftProblems(finalDraft).length > 0) {
      return;
    }
    const body = toKitRequest(finalDraft);
    const options = { onSuccess: onSaved };
    if (kit) {
      replace.mutate({ id: kit.id, body }, options);
    } else {
      create.mutate(body, options);
    }
  }

  return (
    <div className="grid gap-6">
      <section aria-labelledby={`${ids}-camera`} className="grid gap-3">
        <h2 id={`${ids}-camera`} className="font-medium">
          Camera
        </h2>
        <fieldset className="grid gap-2 text-sm">
          <legend className="sr-only">Where the camera comes from</legend>
          <label className="flex items-center gap-2">
            <input
              type="radio"
              name={`${ids}-camera-mode`}
              checked={cameraMode === "catalogue"}
              onChange={() => {
                setCameraMode("catalogue");
                update({ camera: null, lenses: [] });
              }}
            />
            Choose it from the catalogue
          </label>
          <label className="flex items-center gap-2">
            <input
              type="radio"
              name={`${ids}-camera-mode`}
              checked={cameraMode === "own"}
              onChange={() => {
                setCameraMode("own");
                update({ camera: null, lenses: [] });
              }}
            />
            Enter my own camera and lens
          </label>
        </fieldset>

        {cameraMode === "catalogue" ? (
          <CatalogueCamera
            selectedId={catalogueCameraId}
            onSelect={(id) => update({ camera: { kind: "catalogue", id }, lenses: [] })}
            onEnterOwn={() => {
              setCameraMode("own");
              update({ camera: null, lenses: [] });
            }}
          />
        ) : (
          <OwnCamera draft={draft} onChange={(camera) => update({ camera, lenses: [] })} />
        )}
        <PartError message={problem("camera") ?? serverError("camera")} />
      </section>

      {catalogueCameraId ? (
        <section aria-labelledby={`${ids}-lenses`} className="grid gap-3">
          <h2 id={`${ids}-lenses`} className="font-medium">
            Lenses
          </h2>
          {lenses.isError ? (
            <p role="alert" className="text-sm text-destructive">
              The lenses for this camera couldn&apos;t be loaded. Try again later.
            </p>
          ) : !lenses.data ? (
            <p className="text-sm text-muted-foreground">Loading lenses…</p>
          ) : builtIn ? (
            <div className="grid gap-1 text-sm">
              <p>
                Built-in lens: <LensName lens={builtIn} />
              </p>
              <p className="text-muted-foreground">This camera takes no other lens.</p>
            </div>
          ) : (
            <LensChooser
              lenses={lenses.data}
              chosen={draft.lenses}
              onChange={(next) => update({ lenses: next })}
            />
          )}
          <PartError message={problem("lenses") ?? serverError("lenses")} />
        </section>
      ) : null}

      <section aria-labelledby={`${ids}-name`} className="grid gap-3">
        <h2 id={`${ids}-name`} className="sr-only">
          Name
        </h2>
        <FormField
          id={`${ids}-nickname`}
          label="Name for this kit"
          placeholder="e.g. Travel kit"
          maxLength={MAX_NICKNAME}
          value={draft.nickname}
          onChange={(e) => update({ nickname: e.target.value })}
          error={problem("nickname") ?? serverError("nickname")}
        />
      </section>

      <FormAlert message={serverError("form")} />

      <Button className="h-11 justify-self-start" disabled={save.isPending} onClick={submit}>
        {save.isPending ? "Saving…" : kit ? "Save changes" : "Save equipment"}
      </Button>
    </div>
  );
}

function PartError({ message }: { message?: string }) {
  return message ? (
    <p role="alert" className="text-sm text-destructive">
      {message}
    </p>
  ) : null;
}

function CatalogueCamera({
  selectedId,
  onSelect,
  onEnterOwn,
}: {
  selectedId: string | null;
  onSelect: (id: string) => void;
  onEnterOwn: () => void;
}) {
  const ids = useId();
  const manufacturers = useManufacturers();
  const [manufacturer, setManufacturer] = useState("");
  const [type, setType] = useState<CameraType | "">("");
  const [search, setSearch] = useState("");
  const q = useDeferredValue(search);
  const cameras = useCameras(
    { manufacturer: manufacturer || undefined, type: type || undefined, q },
    manufacturer !== "" || q.trim() !== "",
  );
  const detail = useCameraDetail(selectedId);
  const makerName = manufacturers.data?.find((m) => m.id === manufacturer)?.name;
  const filtered = type !== "" || q.trim() !== "";

  return (
    <div className="grid gap-3">
      <div className="grid gap-3 sm:grid-cols-2">
        <SelectField
          id={`${ids}-manufacturer`}
          label="Manufacturer"
          placeholder={manufacturers.isPending ? "Loading…" : "Choose a manufacturer"}
          options={(manufacturers.data ?? []).map((m) => ({ value: m.id, label: m.name }))}
          value={manufacturer}
          onChange={(e) => setManufacturer(e.target.value)}
          error={manufacturers.isError ? "The manufacturers couldn't be loaded." : undefined}
        />
        <SelectField
          id={`${ids}-type`}
          label="Type"
          placeholder="Any type"
          options={CAMERA_TYPE.map((t) => ({ value: t, label: TYPE_LABELS[t] }))}
          value={type}
          onChange={(e) => setType(e.target.value as CameraType | "")}
        />
      </div>
      <FormField
        id={`${ids}-search`}
        label="Search by model"
        type="search"
        maxLength={80}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />

      {cameras.isError ? (
        <p role="alert" className="text-sm text-destructive">
          The cameras couldn&apos;t be loaded. Try again later.
        </p>
      ) : cameras.data && cameras.data.length > 0 ? (
        <fieldset className="grid gap-2">
          <legend className="sr-only">Camera</legend>
          {cameras.data.map((c) => (
            <label
              key={c.id}
              className="flex items-center justify-between gap-3 rounded-lg border border-border p-3 text-sm has-checked:border-primary"
            >
              <span className="flex items-center gap-2">
                <input
                  type="radio"
                  name={`${ids}-camera`}
                  checked={selectedId === c.id}
                  onChange={() => onSelect(c.id)}
                />
                <span>
                  {c.manufacturerName} {c.model}
                  <span className="text-muted-foreground"> · {TYPE_LABELS[c.type]}</span>
                </span>
              </span>
              <VerificationBadge status={c.verification.status} />
            </label>
          ))}
        </fieldset>
      ) : cameras.data ? (
        <p role="status" className="text-sm text-muted-foreground">
          {filtered
            ? "No cameras match."
            : `No ${makerName ?? ""} cameras are available yet. Entries appear here once they've been checked against the manufacturer's documents.`}
        </p>
      ) : null}

      {detail.data ? <SourceLinks sources={detail.data.sources} /> : null}

      <Button variant="outline" className="h-10 justify-self-start" onClick={onEnterOwn}>
        Not listed? Enter your own camera and lens
      </Button>
    </div>
  );
}

function OwnCamera({
  draft,
  onChange,
}: {
  draft: KitDraft;
  onChange: (camera: KitDraft["camera"]) => void;
}) {
  const profiles = useGenericProfiles();
  const [editing, setEditing] = useState(draft.camera?.kind !== "own");

  if (profiles.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        The starting values couldn&apos;t be loaded. Try again later.
      </p>
    );
  }
  if (!profiles.data) {
    return <p className="text-sm text-muted-foreground">Loading…</p>;
  }
  if (!editing && draft.camera?.kind === "own") {
    const { camera, lens } = draft.camera.equipment;
    return (
      <div className="flex flex-wrap items-baseline justify-between gap-2 text-sm">
        <p>
          {camera.name ?? "Your camera"} with {lens.name ?? "your lens"}
        </p>
        <Button variant="outline" className="h-9" onClick={() => setEditing(true)}>
          Change
        </Button>
      </div>
    );
  }
  return (
    <OwnEquipmentForm
      profiles={profiles.data}
      initial={
        draft.camera?.kind === "own"
          ? customEquipmentToForm(draft.camera.equipment)
          : genericProfileToForm(profiles.data[0])
      }
      submitLabel="Use this camera and lens"
      onSave={(form) => {
        onChange({ kind: "own", equipment: formToCustomEquipment(form) });
        setEditing(false);
      }}
    />
  );
}

function LensChooser({
  lenses,
  chosen,
  onChange,
}: {
  lenses: LensSummary[];
  chosen: LensDraft[];
  onChange: (next: LensDraft[]) => void;
}) {
  const [adding, setAdding] = useState(false);
  const isChosen = (id: string) => chosen.some((l) => l.kind === "catalogue" && l.id === id);
  const own = chosen.flatMap((l, i) => (l.kind === "own" ? [{ lens: l.lens, i }] : []));
  const full = chosen.length >= MAX_LENSES;

  return (
    <div className="grid gap-3">
      {lenses.length > 0 ? (
        <fieldset className="grid gap-2">
          <legend className="mb-1 text-sm text-muted-foreground">
            Lenses that fit this camera
          </legend>
          {lenses.map((l) => (
            <div key={l.id} className="grid gap-1 rounded-lg border border-border p-3 text-sm">
              <label className="flex items-center justify-between gap-3">
                <span className="flex items-center gap-2">
                  <input
                    type="checkbox"
                    checked={isChosen(l.id)}
                    disabled={!isChosen(l.id) && full}
                    onChange={(e) =>
                      onChange(
                        e.target.checked
                          ? [...chosen, { kind: "catalogue", id: l.id }]
                          : chosen.filter((c) => !(c.kind === "catalogue" && c.id === l.id)),
                      )
                    }
                  />
                  <LensName lens={l} />
                </span>
                <VerificationBadge status={l.verification.status} />
              </label>
              {l.cropMode ? (
                <p className="text-xs text-muted-foreground">
                  Made for a smaller sensor: the camera crops the frame for this lens.
                </p>
              ) : null}
              {isChosen(l.id) ? <LensSources id={l.id} /> : null}
            </div>
          ))}
        </fieldset>
      ) : (
        <p role="status" className="text-sm text-muted-foreground">
          No lenses for this camera are available yet. Add yours below.
        </p>
      )}

      {own.length > 0 ? (
        <ul className="grid gap-2" aria-label="Your own lenses">
          {own.map(({ lens, i }) => (
            <li
              key={i}
              className="flex items-center justify-between gap-2 rounded-lg border border-border p-3 text-sm"
            >
              <span>
                {lens.name ?? "Your lens"}{" "}
                <span className="text-muted-foreground">
                  ({focal(lens.focalLengthMinimumMm, lens.focalLengthMaximumMm)}, your own values)
                </span>
              </span>
              <Button
                variant="outline"
                size="icon"
                aria-label={`Remove ${lens.name ?? "your lens"}`}
                onClick={() => onChange(chosen.filter((_, j) => j !== i))}
              >
                <Trash2 aria-hidden />
              </Button>
            </li>
          ))}
        </ul>
      ) : null}

      {adding ? (
        <OwnLensForm
          onAdd={(lens) => {
            onChange([...chosen, { kind: "own", lens }]);
            setAdding(false);
          }}
          onCancel={() => setAdding(false)}
        />
      ) : (
        <Button
          variant="outline"
          className="h-10 justify-self-start"
          disabled={full}
          onClick={() => setAdding(true)}
        >
          <Plus aria-hidden />
          Add a lens that isn&apos;t listed
        </Button>
      )}
    </div>
  );
}

function LensSources({ id }: { id: string }) {
  const detail = useLensDetail(id);
  return detail.data ? <SourceLinks sources={detail.data.sources} /> : null;
}

function LensName({ lens }: { lens: LensSummary }) {
  return (
    <span>
      {lens.manufacturerName} {lens.model}
      <span className="text-muted-foreground">
        {" "}
        · {focal(lens.focalLengthMinimumMm, lens.focalLengthMaximumMm)}
      </span>
    </span>
  );
}

function focal(minimum: number, maximum: number): string {
  return minimum === maximum ? `${minimum} mm` : `${minimum}–${maximum} mm`;
}
