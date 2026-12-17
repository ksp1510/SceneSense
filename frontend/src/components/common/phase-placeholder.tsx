import { Construction } from "lucide-react";

/**
 * Marks a screen whose feature is not built yet. It states which phase delivers it and never
 * imitates working functionality.
 */
export function PhasePlaceholder({
  title,
  phase,
  description,
  headingLevel = 1,
}: {
  title: string;
  phase: string;
  description: string;
  /** 1 for a whole screen; 2 for an unbuilt section within a screen. */
  headingLevel?: 1 | 2;
}) {
  const Heading = headingLevel === 1 ? "h1" : "h2";
  return (
    <section className="grid gap-4">
      <Heading
        className={
          headingLevel === 1 ? "text-2xl font-semibold tracking-tight" : "text-sm font-medium"
        }
      >
        {title}
      </Heading>
      <div className="grid gap-2 rounded-xl border border-dashed border-border bg-card p-6">
        <p className="flex items-center gap-2 text-sm font-medium text-primary">
          <Construction className="size-4" aria-hidden />
          Not available yet · {phase}
        </p>
        <p className="text-sm text-muted-foreground">{description}</p>
      </div>
    </section>
  );
}
