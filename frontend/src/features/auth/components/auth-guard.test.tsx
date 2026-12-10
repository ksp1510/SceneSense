import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { setAccessToken } from "@/lib/api/token-store";
import { authResponse, problem, testUser } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { renderWithClient } from "@/test/render";
import { AuthGuard } from "./auth-guard";

vi.mock("next/navigation", () => nextNavigationMock());

describe("AuthGuard", () => {
  beforeEach(() => navigation.reset());

  it("restores the session from the refresh cookie and shows the page", async () => {
    server.use(http.post("*/api/v1/auth/refresh", () => HttpResponse.json(authResponse())));
    renderWithClient(<AuthGuard>secret page</AuthGuard>);
    expect(screen.getByRole("status")).toHaveTextContent("Restoring your session");
    expect(await screen.findByText("secret page")).toBeInTheDocument();
  });

  it("uses the in-memory token when present", async () => {
    setAccessToken("token-a");
    server.use(http.get("*/api/v1/users/me", () => HttpResponse.json(testUser)));
    renderWithClient(<AuthGuard>secret page</AuthGuard>);
    expect(await screen.findByText("secret page")).toBeInTheDocument();
  });

  it("redirects signed-out visitors to sign in, remembering where they were", async () => {
    navigation.pathname = "/history";
    server.use(
      http.post("*/api/v1/auth/refresh", () => problem(401, "TOKEN_INVALID", "Sign in again.")),
    );
    renderWithClient(<AuthGuard>secret page</AuthGuard>);
    await waitFor(() =>
      expect(navigation.router.replace).toHaveBeenCalledWith("/login?returnTo=%2Fhistory"),
    );
    expect(screen.queryByText("secret page")).not.toBeInTheDocument();
  });

  it("offers a retry when the API is unreachable instead of signing the user out", async () => {
    let fail = true;
    server.use(
      http.post("*/api/v1/auth/refresh", () =>
        fail ? HttpResponse.error() : HttpResponse.json(authResponse()),
      ),
    );
    const user = userEvent.setup();
    renderWithClient(<AuthGuard>secret page</AuthGuard>);

    expect(
      await screen.findByText("Can't reach SceneSense", {}, { timeout: 5000 }),
    ).toBeInTheDocument();
    expect(navigation.router.replace).not.toHaveBeenCalled();

    fail = false;
    await user.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("secret page")).toBeInTheDocument();
  });
});
