import type { Metadata } from "next";
import { Suspense } from "react";
import { SavedScreen } from "@/features/history/components/saved-screen";

export const metadata: Metadata = { title: "Saved settings" };

type SearchParams = Promise<{ id?: string }>;

/** `/history/saved?id=…`: a query parameter keeps the route static. */
export default function SavedSettingsPage({ searchParams }: { searchParams: SearchParams }) {
  return (
    <Suspense>
      <Saved searchParams={searchParams} />
    </Suspense>
  );
}

async function Saved({ searchParams }: { searchParams: SearchParams }) {
  const { id } = await searchParams;
  return <SavedScreen id={id ?? ""} />;
}
