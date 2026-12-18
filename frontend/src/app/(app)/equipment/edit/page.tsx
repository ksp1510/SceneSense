import type { Metadata } from "next";
import { Suspense } from "react";
import { EditKitScreen } from "@/features/equipment/components/kit-screens";

export const metadata: Metadata = { title: "Edit equipment" };

type SearchParams = Promise<{ id?: string }>;

/** `/equipment/edit?id=…`: a query parameter rather than a path segment keeps the route static. */
export default function EditEquipmentPage({ searchParams }: { searchParams: SearchParams }) {
  return (
    <Suspense>
      <EditEquipment searchParams={searchParams} />
    </Suspense>
  );
}

async function EditEquipment({ searchParams }: { searchParams: SearchParams }) {
  const { id } = await searchParams;
  return <EditKitScreen id={id ?? ""} />;
}
