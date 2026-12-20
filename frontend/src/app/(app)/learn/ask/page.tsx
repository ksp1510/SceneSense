import type { Metadata } from "next";
import { AskScreen } from "@/features/learn/components/ask-screen";

export const metadata: Metadata = { title: "Ask SceneSense" };

export default function AskPage() {
  return <AskScreen />;
}
