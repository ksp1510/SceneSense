"use client";

import { ArrowLeft, ExternalLink, Info } from "lucide-react";
import Link from "next/link";
import { useEffect } from "react";
import { isApiError, userMessage } from "@/lib/api/errors";
import { useGuide } from "../hooks";
import type { Guide, GuideBlock } from "../schemas";

/** One guide (`/learn/guide?slug=…#section`), with its sources. */
export function GuideScreen({ slug }: { slug: string }) {
  const guide = useGuide(slug);

  // The page loads before the guide does, so the browser can't jump to the section by itself.
  useEffect(() => {
    if (!guide.data) return;
    const anchor = decodeURIComponent(window.location.hash.slice(1));
    if (anchor) document.getElementById(anchor)?.scrollIntoView();
  }, [guide.data]);

  if (slug === "" || guide.isError) {
    const missing =
      slug === "" || (isApiError(guide.error) && guide.error.code === "RESOURCE_NOT_FOUND");
    return (
      <div className="grid gap-3 text-sm">
        <p role="alert" className={missing ? undefined : "text-destructive"}>
          {missing ? "This guide isn't available." : userMessage(guide.error)}
        </p>
        <BackToLearn />
      </div>
    );
  }
  if (!guide.data) {
    return <p className="text-sm text-muted-foreground">Loading…</p>;
  }
  return <GuideView guide={guide.data} />;
}

function BackToLearn() {
  return (
    <Link href="/learn" className="inline-flex items-center gap-1 text-sm text-muted-foreground">
      <ArrowLeft className="size-4" aria-hidden />
      Learning Centre
    </Link>
  );
}

function GuideView({ guide }: { guide: Guide }) {
  const references = guide.sources.filter((s) => s.url);
  return (
    <article aria-labelledby="guide-title" className="grid gap-6">
      <BackToLearn />
      <header className="grid gap-2">
        <h1 id="guide-title" className="text-2xl font-semibold tracking-tight">
          {guide.title}
        </h1>
        <p className="text-sm text-muted-foreground">{guide.summary}</p>
        {guide.status === "DRAFT" ? (
          <p className="flex items-start gap-2 rounded-xl border border-border bg-card p-3 text-sm">
            <Info className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
            <span>
              Not yet reviewed. This guide is a draft that hasn&apos;t been checked by a reviewer;
              its facts cite the sources listed at the end.
            </span>
          </p>
        ) : null}
      </header>

      <nav aria-label="In this guide" className="text-sm">
        <ul className="grid gap-1">
          {guide.sections.map((section) => (
            <li key={section.anchor}>
              <a
                href={`#${section.anchor}`}
                className="text-primary underline-offset-4 hover:underline"
              >
                {section.heading}
              </a>
            </li>
          ))}
        </ul>
      </nav>

      {guide.sections.map((section) => (
        <section key={section.anchor} id={section.anchor} className="grid scroll-mt-20 gap-3">
          <h2 className="text-lg font-medium">{section.heading}</h2>
          {section.blocks.map((block, index) => (
            <Block key={index} block={block} />
          ))}
        </section>
      ))}

      <footer className="grid gap-2 border-t border-border pt-4 text-sm">
        <h2 className="font-medium">Sources</h2>
        <p className="text-muted-foreground">
          Written for SceneSense, version {guide.version}.
          {references.length > 0 ? " Facts are checked against:" : ""}
        </p>
        {references.length > 0 ? (
          <ul className="grid gap-1">
            {references.map((source) => (
              <li key={source.id}>
                <a
                  href={source.url ?? undefined}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 text-primary underline-offset-4 hover:underline"
                >
                  {source.title}
                  {source.publisher ? `, ${source.publisher}` : ""}
                  <ExternalLink className="size-3" aria-hidden />
                  <span className="sr-only">(opens in a new tab)</span>
                </a>
              </li>
            ))}
          </ul>
        ) : null}
      </footer>
    </article>
  );
}

function Block({ block }: { block: GuideBlock }) {
  if (block.type === "LIST") {
    return (
      <ul className="grid list-disc gap-1 pl-5 text-sm leading-relaxed">
        {block.items.map((item, index) => (
          <li key={index}>{item}</li>
        ))}
      </ul>
    );
  }
  return <p className="text-sm leading-relaxed">{block.text}</p>;
}
