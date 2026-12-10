import { render, screen, within } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { AppShell } from "./app-shell";

vi.mock("next/navigation", () => nextNavigationMock());

describe("AppShell", () => {
  beforeEach(() => navigation.reset());

  it("renders the five primary destinations in both navigation layouts", () => {
    render(<AppShell>content</AppShell>);
    const navs = screen.getAllByRole("navigation", { name: "Primary" });
    expect(navs).toHaveLength(2);
    for (const nav of navs) {
      const labels = within(nav)
        .getAllByRole("link")
        .map((link) => link.textContent?.trim())
        .filter((text) => text !== "SceneSense");
      expect(labels).toEqual(["Home", "Analyze", "Learn", "History", "Profile"]);
    }
    expect(screen.getByRole("main")).toHaveTextContent("content");
  });

  it("marks the current section, including nested pages", () => {
    navigation.pathname = "/history/abc";
    render(<AppShell>content</AppShell>);
    const current = screen
      .getAllByRole("link")
      .filter((link) => link.getAttribute("aria-current") === "page");
    expect(current.map((link) => link.textContent?.trim())).toEqual(["History", "History"]);
  });
});
