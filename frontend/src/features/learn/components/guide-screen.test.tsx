import { screen, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { describe, expect, it } from "vitest";
import { problem, testGuide } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { GuideScreen } from "./guide-screen";

describe("GuideScreen", () => {
  it("shows the sections, the draft notice and the sources", async () => {
    server.use(http.get("*/api/v1/knowledge/guides/aperture", () => HttpResponse.json(testGuide)));
    renderWithClient(<GuideScreen slug="aperture" />);

    expect(await screen.findByRole("heading", { level: 1, name: "Aperture" })).toBeInTheDocument();
    expect(screen.getByText(/Not yet reviewed/)).toBeInTheDocument();
    const section = screen.getByRole("heading", {
      level: 2,
      name: "What the f-number means",
    }).parentElement!;
    expect(section).toHaveAttribute("id", "f-number");
    expect(within(section).getByText("A small number means a wide opening.")).toBeInTheDocument();
    expect(within(section).getAllByRole("listitem")).toHaveLength(2);
    expect(
      within(screen.getByRole("navigation", { name: "In this guide" })).getByRole("link"),
    ).toHaveAttribute("href", "#f-number");

    const source = screen.getByRole("link", { name: /F-number, Wikipedia/ });
    expect(source).toHaveAttribute("href", "https://en.wikipedia.org/wiki/F-number");
    expect(source).toHaveAttribute("target", "_blank");
    expect(screen.getByText(/Written for SceneSense, version 2/)).toBeInTheDocument();
  });

  it("says when a guide isn't available", async () => {
    server.use(
      http.get("*/api/v1/knowledge/guides/missing", () =>
        problem(404, "RESOURCE_NOT_FOUND", "Guide not found."),
      ),
    );
    renderWithClient(<GuideScreen slug="missing" />);
    expect(await screen.findByRole("alert")).toHaveTextContent("This guide isn't available.");
    expect(screen.getByRole("link", { name: "Learning Centre" })).toHaveAttribute("href", "/learn");
  });

  it("needs a slug", () => {
    renderWithClient(<GuideScreen slug="" />);
    expect(screen.getByRole("alert")).toHaveTextContent("This guide isn't available.");
  });
});
