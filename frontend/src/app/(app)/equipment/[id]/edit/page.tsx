import type { Metadata } from "next";
import { EditKitScreen } from "@/features/equipment/components/kit-screens";

export const metadata: Metadata = { title: "Edit equipment" };

export default async function EditEquipmentPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return <EditKitScreen id={id} />;
}
