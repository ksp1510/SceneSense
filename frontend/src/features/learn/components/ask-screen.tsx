"use client";

import { ArrowLeft, Sparkles } from "lucide-react";
import Link from "next/link";
import { useState, type FormEvent } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { userMessage } from "@/lib/api/errors";
import { isAskable, useAsk } from "../hooks";
import { ASK_MAX, ASK_MIN, guideHref, type AnswerResult } from "../schemas";
import { DraftBadge } from "./draft-badge";

/**
 * Ask SceneSense (`/learn/ask`): a question answered only from the guides, with each paragraph
 * citing its sections. The question isn't put in the address, because each one is a paid call.
 */
export function AskScreen() {
  const ask = useAsk();
  const [text, setText] = useState("");
  const [invalid, setInvalid] = useState(false);

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!isAskable(text)) {
      setInvalid(true);
      return;
    }
    setInvalid(false);
    ask.mutate(text);
  }

  return (
    <section aria-labelledby="ask-title" className="grid gap-6">
      <Link
        href="/learn"
        className="flex w-fit items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
      >
        <ArrowLeft className="size-4" aria-hidden />
        Learning Centre
      </Link>
      <div className="grid gap-1">
        <h1 id="ask-title" className="text-2xl font-semibold tracking-tight">
          Ask SceneSense
        </h1>
        <p className="text-sm text-muted-foreground">
          Answers are written by AI from SceneSense&apos;s guides only, with the sections they come
          from. For settings for a particular scene, use the Scene Analyzer.
        </p>
      </div>

      <form onSubmit={submit} className="grid gap-1.5">
        <label htmlFor="ask-question" className="text-sm font-medium">
          Your question
        </label>
        <textarea
          id="ask-question"
          rows={3}
          value={text}
          maxLength={ASK_MAX}
          placeholder="Why do my photos of snow look grey?"
          aria-invalid={invalid ? true : undefined}
          aria-describedby={invalid ? "ask-question-error" : "ask-question-hint"}
          onChange={(e) => setText(e.target.value)}
          className="min-h-20 w-full rounded-lg border border-input bg-input/30 px-2.5 py-2 text-base outline-none placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 aria-invalid:border-destructive/50 aria-invalid:ring-3 aria-invalid:ring-destructive/40 md:text-sm"
        />
        {invalid ? (
          <p id="ask-question-error" role="alert" className="text-xs text-destructive">
            Type a question of {ASK_MIN} to {ASK_MAX} characters.
          </p>
        ) : (
          <p id="ask-question-hint" className="text-xs text-muted-foreground">
            Your question isn&apos;t saved.
          </p>
        )}
        <Button type="submit" className="h-11 w-fit" disabled={ask.isPending}>
          <Sparkles aria-hidden />
          {ask.isPending ? "Asking…" : "Ask"}
        </Button>
      </form>

      {ask.isError ? <FormAlert message={userMessage(ask.error)} /> : null}
      {ask.data ? <Answer result={ask.data} /> : null}
    </section>
  );
}

function Answer({ result }: { result: AnswerResult }) {
  if (result.status === "NOT_COVERED") {
    return (
      <section
        aria-label="Answer"
        className="grid gap-2 rounded-xl border border-border bg-card p-4"
      >
        <p className="text-sm">
          The guides don&apos;t cover that yet, so SceneSense won&apos;t guess.
        </p>
        <Link
          href={`/learn?q=${encodeURIComponent(result.question.slice(0, 200))}`}
          className="w-fit text-sm text-primary underline-offset-4 hover:underline"
        >
          Search the guides instead
        </Link>
      </section>
    );
  }
  return (
    <section aria-label="Answer" className="grid gap-4 rounded-xl border border-border bg-card p-4">
      {result.basedOnDrafts ? (
        <p role="note" className="text-xs text-muted-foreground">
          Based on guides not yet reviewed. Check the sections below.
        </p>
      ) : null}
      <div className="grid gap-3">
        {result.paragraphs.map((paragraph, i) => (
          <p key={i} className="text-sm leading-relaxed">
            {paragraph.text}{" "}
            {paragraph.citations.map((n) => (
              <a
                key={n}
                href={`#source-${n}`}
                aria-label={`Source ${n}`}
                className="align-super text-xs text-primary"
              >
                [{n}]
              </a>
            ))}
          </p>
        ))}
      </div>
      <div className="grid gap-2">
        <h2 className="text-sm font-medium">From the guides</h2>
        <ol className="grid gap-2" aria-label="Sources for this answer">
          {result.citations.map((c) => (
            <li
              key={c.number}
              id={`source-${c.number}`}
              className="flex flex-wrap items-center gap-2"
            >
              <span className="text-xs text-muted-foreground">[{c.number}]</span>
              <Link
                href={guideHref(c.guideSlug, c.anchor)}
                className="text-sm text-primary underline-offset-4 hover:underline"
              >
                {c.heading}
              </Link>
              <span className="text-xs text-muted-foreground">{c.guideTitle}</span>
              <DraftBadge status={c.status} />
            </li>
          ))}
        </ol>
      </div>
      <p className="text-xs text-muted-foreground">
        Written by AI from the sections above. If something seems off, the guide is the reference.
      </p>
    </section>
  );
}
