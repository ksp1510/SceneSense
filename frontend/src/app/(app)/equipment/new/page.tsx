import type { Metadata } from "next";
import { Suspense } from "react";
import { AddKitScreen } from "@/features/equipment/components/kit-screens";

export const metadata: Metadata = { title: "Add equipment" };

type SearchParams = Promise<{ welcome?: string }>;

export default function AddEquipmentPage({ searchParams }: { searchParams: SearchParams }) {
  // ?welcome is only known at request time.
  return (
    <Suspense>
      <AddEquipment searchParams={searchParams} />
    </Suspense>
  );
}

async function AddEquipment({ searchParams }: { searchParams: SearchParams }) {
  const { welcome } = await searchParams;
  return <AddKitScreen welcome={welcome === "1"} />;
}
