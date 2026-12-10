import { Aperture, BookOpen, History, Home, UserRound, type LucideIcon } from "lucide-react";

export interface NavItem {
  href: string;
  label: string;
  icon: LucideIcon;
}

/** The five primary destinations (PROJECT-INSTRUCTIONS §6). */
export const NAV_ITEMS: readonly NavItem[] = [
  { href: "/home", label: "Home", icon: Home },
  { href: "/analyze", label: "Analyze", icon: Aperture },
  { href: "/learn", label: "Learn", icon: BookOpen },
  { href: "/history", label: "History", icon: History },
  { href: "/profile", label: "Profile", icon: UserRound },
];

export function isActive(pathname: string, href: string): boolean {
  return pathname === href || pathname.startsWith(`${href}/`);
}
