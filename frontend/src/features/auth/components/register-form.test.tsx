import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { authResponse, problem } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { renderWithClient } from "@/test/render";
import { RegisterForm } from "./register-form";

vi.mock("next/navigation", () => nextNavigationMock());

async function fill(user: ReturnType<typeof userEvent.setup>, password = "correct horse battery") {
  await user.type(screen.getByLabelText("Display name"), "Ada");
  await user.type(screen.getByLabelText("Email"), "ada@example.com");
  await user.type(screen.getByLabelText("Password"), password);
  await user.type(screen.getByLabelText("Confirm password"), password);
}

describe("RegisterForm", () => {
  beforeEach(() => navigation.reset());

  it("checks password length and confirmation on the client", async () => {
    const user = userEvent.setup();
    renderWithClient(<RegisterForm />);
    await user.type(screen.getByLabelText("Password"), "short");
    await user.type(screen.getByLabelText("Confirm password"), "different");
    await user.click(screen.getByRole("button", { name: "Create account" }));
    expect(await screen.findByText("Use at least 12 characters.")).toBeInTheDocument();
    expect(screen.getByText("Passwords do not match.")).toBeInTheDocument();
  });

  it("registers, signs in and goes on to add equipment", async () => {
    let registered: unknown = null;
    server.use(
      http.post("*/api/v1/auth/register", async ({ request }) => {
        registered = await request.json();
        return new HttpResponse(null, { status: 202 });
      }),
      http.post("*/api/v1/auth/login", () => HttpResponse.json(authResponse())),
    );
    const user = userEvent.setup();
    renderWithClient(<RegisterForm />);
    await fill(user);
    await user.click(screen.getByRole("button", { name: "Create account" }));

    await waitFor(() =>
      expect(navigation.router.replace).toHaveBeenCalledWith("/equipment/new?welcome=1"),
    );
    expect(registered).toEqual({
      displayName: "Ada",
      email: "ada@example.com",
      password: "correct horse battery",
    });
  });

  it("places the server's field errors on the matching fields", async () => {
    server.use(
      http.post("*/api/v1/auth/register", () =>
        problem(400, "VALIDATION_FAILED", "The request contains invalid fields.", [
          { field: "password", message: "Password must not repeat a single character." },
        ]),
      ),
    );
    const user = userEvent.setup();
    renderWithClient(<RegisterForm />);
    await fill(user, "aaaaaaaaaaaaaa");
    await user.click(screen.getByRole("button", { name: "Create account" }));

    expect(
      await screen.findByText("Password must not repeat a single character."),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("Password")).toHaveAttribute("aria-invalid", "true");
  });

  it("explains a failed sign-in after registration without confirming the account exists", async () => {
    server.use(
      http.post("*/api/v1/auth/register", () => new HttpResponse(null, { status: 202 })),
      http.post("*/api/v1/auth/login", () =>
        problem(401, "INVALID_CREDENTIALS", "The email or password is incorrect."),
      ),
    );
    const user = userEvent.setup();
    renderWithClient(<RegisterForm />);
    await fill(user);
    await user.click(screen.getByRole("button", { name: "Create account" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "If you already have an account with this email",
    );
  });
});
