"use client";

import { Aperture } from "lucide-react";
import Link from "next/link";
import { useId, useState } from "react";
import { ConfirmDelete } from "@/components/common/confirm-delete";
import { FormAlert } from "@/components/common/form-alert";
import { Button } from "@/components/ui/button";
import { userMessage } from "@/lib/api/errors";
import { useDeleteAllHistory, useHistory } from "../hooks";
import { HistoryListItem } from "./history-list-item";

/** History (PHASE-7-PLAN §5): the user's analyses, newest first. */
export function HistoryScreen() {
  const ids = useId();
  const [favourites, setFavourites] = useState(false);
  const history = useHistory(favourites);
  const deleteAll = useDeleteAllHistory();
  const items = history.data?.pages.flatMap((p) => p.items) ?? [];
  const total = history.data?.pages[0]?.total ?? 0;

  return (
    <section aria-labelledby={`${ids}-title`} className="grid gap-4">
      <div className="grid gap-1">
        <h1 id={`${ids}-title`} className="text-2xl font-semibold tracking-tight">
          History
        </h1>
        <p className="text-sm text-muted-foreground">
          Every scene you analyse, with the settings you saved. Only you can see them.
        </p>
      </div>

      <div role="group" aria-label="Show" className="flex gap-2">
        <Button
          variant={favourites ? "outline" : "default"}
          className="h-9"
          aria-pressed={!favourites}
          onClick={() => setFavourites(false)}
        >
          All
        </Button>
        <Button
          variant={favourites ? "default" : "outline"}
          className="h-9"
          aria-pressed={favourites}
          onClick={() => setFavourites(true)}
        >
          Favourites
        </Button>
      </div>

      {history.isError ? (
        <p role="alert" className="text-sm text-destructive">
          Your history couldn&apos;t be loaded. {userMessage(history.error)}
        </p>
      ) : history.isPending ? (
        <p className="text-sm text-muted-foreground">Loading…</p>
      ) : items.length === 0 ? (
        favourites ? (
          <p className="text-sm text-muted-foreground">
            No favourites yet. Star saved settings to find them here.
          </p>
        ) : (
          <div className="grid gap-3 rounded-xl border border-border bg-card p-5 text-sm">
            <p>No analyses yet.</p>
            <p className="text-muted-foreground">
              Each scene you analyse appears here, with what the AI saw and any settings you save.
              You can delete one at a time or all of them.
            </p>
            <Link
              href="/analyze"
              className="inline-flex h-9 items-center gap-1.5 justify-self-start rounded-lg border border-border px-3 outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              <Aperture className="size-4" aria-hidden />
              Analyse a scene
            </Link>
          </div>
        )
      ) : (
        <>
          <ul className="grid gap-3" aria-label="Analyses">
            {items.map((item) => (
              <li key={item.id}>
                <HistoryListItem item={item} />
              </li>
            ))}
          </ul>
          {history.hasNextPage ? (
            <Button
              variant="outline"
              className="h-11"
              disabled={history.isFetchingNextPage}
              onClick={() => void history.fetchNextPage()}
            >
              {history.isFetchingNextPage ? "Loading…" : "Load more"}
            </Button>
          ) : null}
          {history.isFetchNextPageError ? (
            <FormAlert message="More analyses couldn't be loaded. Try again." />
          ) : null}
        </>
      )}

      {!favourites && total > 0 ? (
        <div className="grid gap-2 border-t border-border pt-4">
          <FormAlert message={deleteAll.error ? userMessage(deleteAll.error) : null} />
          <ConfirmDelete
            label="Delete all history"
            question={`Delete all ${total} ${total === 1 ? "analysis" : "analyses"}, with their notes, thumbnails and saved settings? This can't be undone.`}
            confirmLabel="Delete everything"
            pending={deleteAll.isPending}
            onConfirm={() => deleteAll.mutate()}
            className="h-9 justify-self-start"
          />
        </div>
      ) : null}
    </section>
  );
}
