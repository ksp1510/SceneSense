import type { Metadata } from "next";
import { Suspense } from "react";
import { CompareScreen } from "@/features/history/components/compare-screen";

export const metadata: Metadata = { title: "Compare saved settings" };

type SearchParams = Promise<{ a?: string; b?: string }>;

/** `/history/compare?a=…&b=…`: query parameters keep the route static. */
export default function ComparePage({ searchParams }: { searchParams: SearchParams }) {
  return (
    <Suspense>
      <Compare searchParams={searchParams} />
    </Suspense>
  );
}

async function Compare({ searchParams }: { searchParams: SearchParams }) {
  const { a, b } = await searchParams;
  return <CompareScreen a={a ?? ""} b={b ?? ""} />;
}
