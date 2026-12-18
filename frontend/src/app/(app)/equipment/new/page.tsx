import type { Metadata } from "next";
import { AddKitScreen } from "@/features/equipment/components/kit-screens";

export const metadata: Metadata = { title: "Add equipment" };

export default async function AddEquipmentPage({
  searchParams,
}: {
  searchParams: Promise<{ welcome?: string }>;
}) {
  const { welcome } = await searchParams;
  return <AddKitScreen welcome={welcome === "1"} />;
}
