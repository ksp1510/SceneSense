import type { Metadata } from "next";
import { Suspense } from "react";
import { AnalysisScreen } from "@/features/history/components/analysis-screen";

export const metadata: Metadata = { title: "Scene analysis" };

type SearchParams = Promise<{ id?: string }>;

/** `/history/analysis?id=…`: a query parameter rather than a path segment keeps the route static. */
export default function HistoryAnalysisPage({ searchParams }: { searchParams: SearchParams }) {
  return (
    <Suspense>
      <Analysis searchParams={searchParams} />
    </Suspense>
  );
}

async function Analysis({ searchParams }: { searchParams: SearchParams }) {
  const { id } = await searchParams;
  return <AnalysisScreen id={id ?? ""} />;
}
