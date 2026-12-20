"use client";

import { Search, Sparkles, X } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { userMessage } from "@/lib/api/errors";
import { isSearchable, useKnowledgeSearch, useTopics } from "../hooks";
import { guideHref, SEARCH_MAX, SEARCH_MIN } from "../schemas";
import { DraftBadge } from "./draft-badge";
import { PassageList } from "./search-results";

/** The Learning Centre (`/learn`, `/learn?q=…`): search and the topics with their guides. */
export function LearnScreen({ initialQuery = "" }: { initialQuery?: string }) {
  const router = useRouter();
  const [text, setText] = useState(initialQuery);
  const [query, setQuery] = useState(initialQuery.trim());
  const [tooShort, setTooShort] = useState(false);

  function submit(event: FormEvent) {
    event.preventDefault();
    const trimmed = text.trim();
    if (!isSearchable(trimmed)) {
      setTooShort(true);
      return;
    }
    setTooShort(false);
    setQuery(trimmed);
    router.replace(`/learn?q=${encodeURIComponent(trimmed)}`);
  }

  function clear() {
    setText("");
    setQuery("");
    setTooShort(false);
    router.replace("/learn");
  }

  return (
    <section aria-labelledby="learn-title" className="grid gap-6">
      <div className="grid gap-1">
        <h1 id="learn-title" className="text-2xl font-semibold tracking-tight">
          Learning Centre
        </h1>
        <p className="text-sm text-muted-foreground">
          Photography guides, from the exposure triangle to night skies. They explain the
          principles; SceneSense&apos;s settings come from its photography engine.
        </p>
      </div>

      <form role="search" onSubmit={submit} className="grid gap-1.5">
        <label htmlFor="learn-search" className="text-sm font-medium">
          Search the guides
        </label>
        <div className="flex gap-2">
          <Input
            id="learn-search"
            type="search"
            className="h-11"
            value={text}
            maxLength={SEARCH_MAX}
            placeholder="How do I blur the background?"
            aria-invalid={tooShort ? true : undefined}
            aria-describedby={tooShort ? "learn-search-error" : undefined}
            onChange={(e) => setText(e.target.value)}
          />
          <Button type="submit" className="h-11 shrink-0">
            <Search aria-hidden />
            Search
          </Button>
        </div>
        {tooShort ? (
          <p id="learn-search-error" role="alert" className="text-xs text-destructive">
            Type at least {SEARCH_MIN} characters to search.
          </p>
        ) : null}
      </form>

      <Link
        href="/learn/ask"
        className="flex items-center gap-3 rounded-xl border border-primary/40 bg-card p-4 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <Sparkles className="size-6 shrink-0 text-primary" aria-hidden />
        <span className="grid gap-0.5">
          <span className="font-medium">Ask SceneSense</span>
          <span className="text-sm text-muted-foreground">
            Ask a question; the answer comes from the guides, with its sources.
          </span>
        </span>
      </Link>

      {query ? <Results query={query} onClear={clear} /> : <Topics />}
    </section>
  );
}

function Results({ query, onClear }: { query: string; onClear: () => void }) {
  const search = useKnowledgeSearch(query);
  return (
    <section aria-label="Search results" className="grid gap-3">
      <div className="flex items-center justify-between gap-2">
        <h2 className="text-lg font-medium">Results for &ldquo;{query}&rdquo;</h2>
        <Button variant="ghost" className="h-11" onClick={onClear}>
          <X aria-hidden />
          Clear
        </Button>
      </div>
      {search.isError ? <FormAlert message={userMessage(search.error)} /> : null}
      {search.isPending && !search.isError ? (
        <p className="text-sm text-muted-foreground">Searching…</p>
      ) : null}
      {search.data ? (
        <>
          {search.data.mode === "KEYWORD_ONLY" ? (
            <p role="note" className="text-xs text-muted-foreground">
              Matched by keywords only, so try the words a guide would use.
            </p>
          ) : null}
          {search.data.items.length === 0 ? (
            <p className="text-sm">Nothing in the guides matches that yet. Try other words.</p>
          ) : (
            <PassageList label="Matching sections" items={search.data.items} />
          )}
        </>
      ) : null}
    </section>
  );
}

function Topics() {
  const topics = useTopics();
  if (topics.isError) {
    return <FormAlert message={userMessage(topics.error)} />;
  }
  if (!topics.data) {
    return <p className="text-sm text-muted-foreground">Loading…</p>;
  }
  return (
    <ul className="grid gap-3 sm:grid-cols-2" aria-label="Topics">
      {topics.data.map((topic) => (
        <li key={topic.id} className="grid gap-2 rounded-xl border border-border bg-card p-4">
          <h2 className="font-medium">{topic.title}</h2>
          <p className="text-sm text-muted-foreground">{topic.summary}</p>
          {topic.guides.length === 0 ? (
            <p className="text-xs text-muted-foreground">No guide yet.</p>
          ) : (
            <ul className="grid gap-1">
              {topic.guides.map((guide) => (
                <li key={guide.slug} className="flex flex-wrap items-center gap-2">
                  <Link
                    href={guideHref(guide.slug)}
                    className="text-sm text-primary underline-offset-4 hover:underline"
                  >
                    {guide.title}
                  </Link>
                  <DraftBadge status={guide.status} />
                </li>
              ))}
            </ul>
          )}
        </li>
      ))}
    </ul>
  );
}
