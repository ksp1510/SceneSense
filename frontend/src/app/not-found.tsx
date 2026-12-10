import Link from "next/link";
import { FullScreenStatus } from "@/components/common/full-screen-status";

export default function NotFound() {
  return (
    <FullScreenStatus
      title="Page not found"
      description="This page doesn't exist."
      action={
        <Link href="/home" className="text-primary underline-offset-4 hover:underline">
          Go home
        </Link>
      }
    />
  );
}
