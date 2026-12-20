import type { Metadata } from "next";
import { Suspense } from "react";
import { LearnScreen } from "@/features/learn/components/learn-screen";

export const metadata: Metadata = { title: "Learn" };

type SearchParams = Promise<{ q?: string }>;

/** `/learn`, or `/learn?q=…` for a search that can be shared or revisited. */
export default function LearnPage({ searchParams }: { searchParams: SearchParams }) {
  return (
    <Suspense>
      <Learn searchParams={searchParams} />
    </Suspense>
  );
}

async function Learn({ searchParams }: { searchParams: SearchParams }) {
  const { q } = await searchParams;
  return <LearnScreen initialQuery={q ?? ""} />;
}
