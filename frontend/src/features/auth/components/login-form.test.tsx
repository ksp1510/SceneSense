import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getAccessToken } from "@/lib/api/token-store";
import { authResponse, problem } from "@/test/fixtures";
import { server } from "@/test/msw-server";
import { navigation, nextNavigationMock } from "@/test/next-navigation";
import { renderWithClient } from "@/test/render";
import { LoginForm } from "./login-form";

vi.mock("next/navigation", () => nextNavigationMock());

describe("LoginForm", () => {
  beforeEach(() => navigation.reset());

  it("validates required fields before calling the API", async () => {
    const user = userEvent.setup();
    renderWithClient(<LoginForm />);
    await user.click(screen.getByRole("button", { name: "Sign in" }));
    expect(await screen.findByText("Email is required.")).toBeInTheDocument();
    expect(screen.getByText("Password is required.")).toBeInTheDocument();
    expect(screen.getByLabelText("Email")).toHaveAttribute("aria-invalid", "true");
  });

  it("signs in, keeps the token in memory and returns to the requested page", async () => {
    navigation.search = "returnTo=%2Fhistory";
    server.use(http.post("*/api/v1/auth/login", () => HttpResponse.json(authResponse("token-x"))));
    const user = userEvent.setup();
    renderWithClient(<LoginForm />);

    await user.type(screen.getByLabelText("Email"), "ada@example.com");
    await user.type(screen.getByLabelText("Password"), "correct horse battery");
    await user.click(screen.getByRole("button", { name: "Sign in" }));

    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/history"));
    expect(getAccessToken()).toBe("token-x");
    expect(window.localStorage.length).toBe(0);
  });

  it("ignores an off-site returnTo", async () => {
    navigation.search = "returnTo=https%3A%2F%2Fevil.example";
    server.use(http.post("*/api/v1/auth/login", () => HttpResponse.json(authResponse())));
    const user = userEvent.setup();
    renderWithClient(<LoginForm />);
    await user.type(screen.getByLabelText("Email"), "ada@example.com");
    await user.type(screen.getByLabelText("Password"), "correct horse battery");
    await user.click(screen.getByRole("button", { name: "Sign in" }));
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/home"));
  });

  it("shows invalid credentials without saying which field was wrong", async () => {
    server.use(
      http.post("*/api/v1/auth/login", () =>
        problem(401, "INVALID_CREDENTIALS", "The email or password is incorrect."),
      ),
    );
    const user = userEvent.setup();
    renderWithClient(<LoginForm />);
    await user.type(screen.getByLabelText("Email"), "ada@example.com");
    await user.type(screen.getByLabelText("Password"), "wrong password!!");
    await user.click(screen.getByRole("button", { name: "Sign in" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "The email or password is incorrect.",
    );
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it("explains rate limiting using the server's message", async () => {
    server.use(
      http.post("*/api/v1/auth/login", () =>
        problem(429, "RATE_LIMITED", "Too many attempts. Try again in 60 seconds."),
      ),
    );
    const user = userEvent.setup();
    renderWithClient(<LoginForm />);
    await user.type(screen.getByLabelText("Email"), "ada@example.com");
    await user.type(screen.getByLabelText("Password"), "whatever password");
    await user.click(screen.getByRole("button", { name: "Sign in" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Try again in 60 seconds.");
  });
});
