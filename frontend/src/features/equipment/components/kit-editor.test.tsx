import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  problem,
  testCameras,
  testCatalogueDetail,
  testCompactLens,
  testGenericProfiles,
  testKit,
  testLensesForBody,
  testManufacturers,
} from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { renderWithClient } from "@/test/render";
import { kitSchema } from "../schemas";
import { KitEditor } from "./kit-editor";

let saved: { method: string; url: string; body: unknown }[];

beforeEach(() => {
  saved = [];
  server.use(
    http.get("*/api/v1/manufacturers", () => HttpResponse.json(testManufacturers)),
    http.get("*/api/v1/cameras", ({ request }) => {
      const url = new URL(request.url);
      const type = url.searchParams.get("type");
      return HttpResponse.json(
        url.searchParams.get("manufacturer") === "CANON"
          ? testCameras.filter((c) => !type || c.type === type)
          : [],
      );
    }),
    http.get("*/api/v1/cameras/:id", ({ params }) =>
      HttpResponse.json(testCatalogueDetail(String(params.id), "Mock M1 specifications")),
    ),
    http.get("*/api/v1/lenses", ({ request }) =>
      HttpResponse.json(
        new URL(request.url).searchParams.get("cameraId") === "mock-compact"
          ? testCompactLens
          : testLensesForBody,
      ),
    ),
    http.get("*/api/v1/lenses/:id", ({ params }) =>
      HttpResponse.json(testCatalogueDetail(String(params.id), `Mock ${params.id} specifications`)),
    ),
    http.get("*/api/v1/equipment/generic-profiles", () => HttpResponse.json(testGenericProfiles)),
    http.post("*/api/v1/equipment", async ({ request }) => {
      const body = await request.json();
      saved.push({ method: "POST", url: request.url, body });
      return HttpResponse.json({ ...testKit, id: "new-kit" }, { status: 201 });
    }),
    http.put("*/api/v1/equipment/:id", async ({ request }) => {
      const body = await request.json();
      saved.push({ method: "PUT", url: request.url, body });
      return HttpResponse.json(testKit);
    }),
    http.get("*/api/v1/equipment", () => HttpResponse.json([])),
  );
});

async function chooseMaker(user: ReturnType<typeof userEvent.setup>, id: string) {
  const name = testManufacturers.find((m) => m.id === id)?.name ?? id;
  await screen.findByRole("option", { name });
  await user.selectOptions(screen.getByLabelText("Manufacturer"), id);
}

describe("KitEditor", () => {
  it("builds a kit from the catalogue, with a lens the catalogue doesn't list", async () => {
    const user = userEvent.setup();
    const onSaved = vi.fn();
    renderWithClient(<KitEditor onSaved={onSaved} />);

    await chooseMaker(user, "CANON");
    const body = await screen.findByRole("radio", { name: /Mockmaker M1/ });
    expect(within(body.closest("label") as HTMLElement).getByText("Verified")).toBeInTheDocument();
    await user.click(body);
    expect(await screen.findByRole("link", { name: /Mock M1 specifications/ })).toHaveAttribute(
      "href",
      "https://example.com/mock-body",
    );

    // Lenses that fit, with crop mode said; a chosen lens shows its source.
    const zoom = await screen.findByRole("checkbox", { name: /24-105mm/ });
    expect(screen.getByText(/the camera crops the frame for this lens/)).toBeInTheDocument();
    await user.click(zoom);
    expect(
      await screen.findByRole("link", { name: /Mock mock-zoom specifications/ }),
    ).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Add a lens that isn't listed" }));
    await user.type(screen.getByLabelText("Lens name (optional)"), "Old 50");
    await user.type(screen.getByLabelText("Shortest focal length (mm)"), "50");
    await user.type(screen.getByLabelText("Longest focal length (mm)"), "50");
    await user.type(screen.getByLabelText("Widest aperture, short end (f/)"), "1.8");
    await user.type(screen.getByLabelText("Widest aperture, long end (f/)"), "1.8");
    await user.type(screen.getByLabelText("Narrowest aperture (f/)"), "1.4");
    await user.click(screen.getByRole("button", { name: "Add this lens" }));
    expect(await screen.findByText("Narrowest aperture must be 2 to 64.")).toBeInTheDocument();
    await user.clear(screen.getByLabelText("Narrowest aperture (f/)"));
    await user.type(screen.getByLabelText("Narrowest aperture (f/)"), "22");
    await user.click(screen.getByRole("button", { name: "Add this lens" }));
    expect(await screen.findByRole("list", { name: "Your own lenses" })).toHaveTextContent(
      "Old 50",
    );

    // No name yet: asked for, nothing sent.
    await user.click(screen.getByRole("button", { name: "Save equipment" }));
    expect(await screen.findByText("Give this kit a name.")).toBeInTheDocument();
    expect(saved).toHaveLength(0);

    await user.type(screen.getByLabelText("Name for this kit"), "Travel kit");
    await user.click(screen.getByRole("button", { name: "Save equipment" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(saved[0].body).toEqual({
      nickname: "Travel kit",
      camera: { catalogueId: "mock-body" },
      lenses: [
        { catalogueId: "mock-zoom" },
        {
          userEntered: {
            name: "Old 50",
            focalLengthMinimumMm: 50,
            focalLengthMaximumMm: 50,
            maximumApertureWide: 1.8,
            maximumApertureTele: 1.8,
            minimumAperture: 22,
            stabilisation: { presence: "UNKNOWN", ratedStops: null },
          },
        },
      ],
    });
  });

  it("chooses a compact's built-in lens for the user", async () => {
    const user = userEvent.setup();
    renderWithClient(<KitEditor onSaved={vi.fn()} />);
    await chooseMaker(user, "CANON");
    await user.click(await screen.findByRole("radio", { name: /Mockmaker C1/ }));
    expect(await screen.findByText(/Built-in lens:/)).toHaveTextContent("C1 built-in lens");
    await user.type(screen.getByLabelText("Name for this kit"), "Pocket");
    await user.click(screen.getByRole("button", { name: "Save equipment" }));
    await waitFor(() =>
      expect(saved[0]?.body).toEqual({
        nickname: "Pocket",
        camera: { catalogueId: "mock-compact" },
        lenses: [{ catalogueId: "mock-compact-lens" }],
      }),
    );
  });

  it("says when the catalogue has nothing yet, and offers the user's own gear", async () => {
    const user = userEvent.setup();
    renderWithClient(<KitEditor onSaved={vi.fn()} />);
    await chooseMaker(user, "SONY");
    expect(await screen.findByRole("status")).toHaveTextContent(
      /No Sony cameras are available yet/,
    );

    await user.click(screen.getByRole("button", { name: /Not listed\? Enter your own/ }));
    expect(await screen.findByLabelText("Shortest focal length (mm)")).toHaveValue("18");
    await user.click(screen.getByRole("button", { name: "Use this camera and lens" }));
    expect(await screen.findByText(/Your camera with your lens/)).toBeInTheDocument();
    await user.type(screen.getByLabelText("Name for this kit"), "Own gear");
    await user.click(screen.getByRole("button", { name: "Save equipment" }));
    await waitFor(() => expect(saved).toHaveLength(1));
    const body = saved[0].body as { camera: { userEntered: unknown }; lenses: unknown[] };
    expect(body.camera.userEntered).toMatchObject({ sensorFormat: "APS_C", isoMinimum: 200 });
    expect(body.lenses).toHaveLength(1);
  });

  it("shows a duplicate name on the name, and other failures for the form", async () => {
    const user = userEvent.setup();
    server.use(
      http.post("*/api/v1/equipment", () =>
        problem(409, "CONFLICT", 'You already have equipment called "Travel kit".'),
      ),
    );
    renderWithClient(<KitEditor onSaved={vi.fn()} />);
    await chooseMaker(user, "CANON");
    await user.click(await screen.findByRole("radio", { name: /Mockmaker M1/ }));
    await user.click(await screen.findByRole("checkbox", { name: /24-105mm/ }));
    await user.type(screen.getByLabelText("Name for this kit"), "Travel kit");
    await user.click(screen.getByRole("button", { name: "Save equipment" }));
    expect(await screen.findByLabelText("Name for this kit")).toHaveAccessibleDescription(
      'You already have equipment called "Travel kit".',
    );

    server.use(
      http.post("*/api/v1/equipment", () =>
        problem(409, "CONFLICT", "You can save up to 10 kits. Delete one to add another."),
      ),
    );
    await user.click(screen.getByRole("button", { name: "Save equipment" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("You can save up to 10 kits.");
  });

  it("edits a saved kit and saves it back", async () => {
    const user = userEvent.setup();
    const onSaved = vi.fn();
    renderWithClient(<KitEditor kit={kitSchema.parse(testKit)} onSaved={onSaved} />);
    expect(await screen.findByRole("checkbox", { name: /24-105mm/ })).toBeChecked();
    expect(screen.getByRole("list", { name: "Your own lenses" })).toHaveTextContent("Old 50");
    const name = screen.getByLabelText("Name for this kit");
    await user.clear(name);
    await user.type(name, "Renamed");
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(saved[0].method).toBe("PUT");
    expect(saved[0].url).toMatch(/\/api\/v1\/equipment\/kit-1$/);
    expect(saved[0].body).toMatchObject({
      nickname: "Renamed",
      camera: { catalogueId: "mock-body" },
    });
  });
});
