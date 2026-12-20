import type { Metadata } from "next";
import { Suspense } from "react";
import { GuideScreen } from "@/features/learn/components/guide-screen";

export const metadata: Metadata = { title: "Guide" };

type SearchParams = Promise<{ slug?: string }>;

/** `/learn/guide?slug=…`: a query parameter keeps the route static. */
export default function GuidePage({ searchParams }: { searchParams: SearchParams }) {
  return (
    <Suspense>
      <Guide searchParams={searchParams} />
    </Suspense>
  );
}

async function Guide({ searchParams }: { searchParams: SearchParams }) {
  const { slug } = await searchParams;
  return <GuideScreen slug={slug ?? ""} />;
}
