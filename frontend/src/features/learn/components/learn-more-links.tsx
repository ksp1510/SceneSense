import { BookOpen } from "lucide-react";
import Link from "next/link";
import { guideHref } from "../schemas";

export interface LearnMoreLink {
  guideSlug: string;
  guideTitle: string;
  anchor: string;
  heading: string;
  status: string;
}

/** "Learn more" under a setting's explanation: guide sections chosen by the guides' tags (K9). */
export function LearnMoreLinks({ setting, links }: { setting: string; links: LearnMoreLink[] }) {
  if (links.length === 0) {
    return null;
  }
  return (
    <div className="grid gap-1 text-sm">
      <p className="flex items-center gap-1.5 text-muted-foreground">
        <BookOpen className="size-4" aria-hidden />
        Learn more
      </p>
      <ul className="grid gap-1 pl-5" aria-label={`Learn more about ${setting}`}>
        {links.map((link) => (
          <li key={`${link.guideSlug}#${link.anchor}`}>
            <Link
              href={guideHref(link.guideSlug, link.anchor)}
              className="text-primary underline-offset-4 hover:underline"
            >
              {link.heading}
            </Link>{" "}
            <span className="text-muted-foreground">
              ({link.guideTitle}
              {link.status === "DRAFT" ? ", not yet reviewed" : ""})
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
