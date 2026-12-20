import { AlertTriangle, Info, Wrench } from "lucide-react";
import type { ReactNode } from "react";
import { LearnMoreLinks } from "@/features/learn/components/learn-more-links";
import { evidenceLabels, settingLabels, statusLabels } from "../labels";
import type { Recommendation, SettingRecommendation } from "../schemas";

/**
 * The engine's recommendation, as readouts. Every value shows how it was arrived at (ADR-0005):
 * its status and its evidence. A value that needs a meter reading shows no number.
 */
export function RecommendationView({ recommendation }: { recommendation: Recommendation }) {
  const { equipment, shutterFloor, shutterTarget } = recommendation;
  return (
    <div className="grid gap-4">
      <p className="text-sm text-muted-foreground">
        For {equipment.cameraName} with {equipment.lensName}
        {equipment.focalLengthMm ? ` at ${equipment.focalLengthMm} mm` : ""}.
      </p>

      <NoticeList
        title="Warnings"
        tone="warning"
        icon={<AlertTriangle className="size-4" aria-hidden />}
        notices={recommendation.warnings}
      />

      <ul className="grid gap-3" aria-label="Recommended settings">
        {recommendation.settings.map((setting) => (
          <li key={setting.setting}>
            <SettingCard setting={setting} />
          </li>
        ))}
      </ul>

      {shutterTarget ? (
        <section
          aria-labelledby="shutter-target-title"
          className="grid gap-1 rounded-xl border border-border bg-card p-4 text-sm"
        >
          <h3 id="shutter-target-title" className="font-medium">
            Shutter speed for the blur: about{" "}
            <span className="font-mono">{shutterTarget.display}</span>
          </h3>
          <p className="text-muted-foreground">{shutterTarget.explanation}</p>
        </section>
      ) : null}

      {shutterFloor ? (
        <section
          aria-labelledby="shutter-floor-title"
          className="grid gap-1 rounded-xl border border-border bg-card p-4 text-sm"
        >
          <h3 id="shutter-floor-title" className="font-medium">
            Slowest shutter speed: <span className="font-mono">{shutterFloor.display}</span>
            {shutterFloor.handheldOnly ? " (handheld)" : ""}
          </h3>
          <p className="text-muted-foreground">{shutterFloor.explanation}</p>
          {shutterFloor.tripodLimit ? (
            <p className="text-muted-foreground">
              Even on a tripod, no slower than{" "}
              <span className="font-mono">{shutterFloor.tripodLimit}</span>.
            </p>
          ) : null}
        </section>
      ) : null}

      {recommendation.alternatives.length > 0 ? (
        <section aria-labelledby="alternatives-title" className="grid gap-2">
          <h3 id="alternatives-title" className="text-sm font-medium">
            Alternatives
          </h3>
          <ul className="grid gap-2">
            {recommendation.alternatives.map((alt) => (
              <li
                key={alt.code + alt.settings}
                className="grid gap-0.5 rounded-xl border border-border bg-card p-3 text-sm"
              >
                <span className="font-medium">{alt.title}</span>
                <span className="font-mono">{alt.settings}</span>
                <span className="text-muted-foreground">{alt.tradeOff}</span>
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <NoticeList
        title="Equipment advice"
        tone="info"
        icon={<Wrench className="size-4" aria-hidden />}
        notices={recommendation.equipmentAdvice}
      />
      <NoticeList
        title="Assumptions"
        tone="info"
        icon={<Info className="size-4" aria-hidden />}
        notices={recommendation.assumptions}
      />
    </div>
  );
}

/** The camera maker's own name for the value, with where it comes from. */
function ManufacturerTerm({
  term,
}: {
  term: NonNullable<SettingRecommendation["manufacturerTerm"]>;
}) {
  return (
    <p className="flex flex-wrap items-baseline gap-x-2 gap-y-1 text-sm text-muted-foreground">
      <span>
        On your camera: <span className="font-mono text-foreground">{term.name}</span>
      </span>
      <a
        href={term.sourceUrl}
        target="_blank"
        rel="noreferrer"
        className="text-primary underline-offset-2 hover:underline"
        aria-label={`Source: ${term.sourceTitle} (opens in a new tab)`}
      >
        Source
      </a>
      {term.verification === "UNVERIFIED" ? (
        <span className="rounded-full bg-destructive/15 px-2 py-0.5 text-xs text-destructive">
          Unverified name
        </span>
      ) : null}
    </p>
  );
}

function SettingCard({ setting }: { setting: SettingRecommendation }) {
  const label = settingLabels[setting.setting];
  const status = statusLabels[setting.status];
  const { explanation } = setting;
  return (
    <article
      aria-label={label}
      data-status={setting.status}
      className="grid gap-2 rounded-xl border border-border bg-card p-4"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="text-sm text-muted-foreground">{label}</h3>
        {status ? (
          <span
            className={
              setting.status === "UNSUPPORTED_BY_EQUIPMENT"
                ? "rounded-full bg-destructive/15 px-2 py-0.5 text-xs text-destructive"
                : "rounded-full bg-primary/15 px-2 py-0.5 text-xs text-primary"
            }
          >
            {status}
          </span>
        ) : null}
      </div>
      <p className="font-mono text-lg">{setting.display}</p>
      {setting.manufacturerTerm ? <ManufacturerTerm term={setting.manufacturerTerm} /> : null}
      <ul className="flex flex-wrap gap-1.5" aria-label="Based on">
        {setting.evidence.map((e) => (
          <li
            key={e}
            data-evidence={e}
            className="rounded-md border border-border px-1.5 py-0.5 text-xs text-muted-foreground"
          >
            {evidenceLabels[e]}
          </li>
        ))}
      </ul>
      <details className="text-sm">
        <summary className="cursor-pointer text-primary">Why this setting</summary>
        <dl className="mt-2 grid gap-2">
          <Explained term="Reason" text={explanation.reason} />
          <Explained term="What you'll get" text={explanation.expectedResult} />
          <Explained term="Trade-offs" text={explanation.tradeOffs} />
          <Explained term="Adjusting it" text={explanation.adjustment} />
        </dl>
      </details>
      <LearnMoreLinks setting={label} links={setting.learnMore} />
    </article>
  );
}

function Explained({ term, text }: { term: string; text: string | null }) {
  if (!text) {
    return null;
  }
  return (
    <div>
      <dt className="font-medium">{term}</dt>
      <dd className="text-muted-foreground">{text}</dd>
    </div>
  );
}

function NoticeList({
  title,
  tone,
  icon,
  notices,
}: {
  title: string;
  tone: "warning" | "info";
  icon: ReactNode;
  notices: { code: string; message: string }[];
}) {
  if (notices.length === 0) {
    return null;
  }
  return (
    <section
      aria-label={title}
      className={
        tone === "warning"
          ? "grid gap-2 rounded-xl border border-destructive/40 bg-destructive/10 p-4 text-sm"
          : "grid gap-2 rounded-xl border border-border p-4 text-sm"
      }
    >
      <h3 className="flex items-center gap-2 font-medium">
        {icon}
        {title}
      </h3>
      <ul className="grid list-disc gap-1 pl-5">
        {notices.map((n) => (
          <li key={n.code} data-code={n.code}>
            {n.message}
          </li>
        ))}
      </ul>
    </section>
  );
}
