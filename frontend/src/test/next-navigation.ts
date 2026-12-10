import { vi } from "vitest";

/** Shared mock state for next/navigation. Tests set pathname/search and inspect the router. */
export const navigation = {
  pathname: "/home",
  search: "",
  router: { replace: vi.fn(), push: vi.fn(), back: vi.fn(), refresh: vi.fn(), prefetch: vi.fn() },
  reset() {
    this.pathname = "/home";
    this.search = "";
    Object.values(this.router).forEach((fn) => fn.mockReset());
  },
};

export const nextNavigationMock = () => ({
  useRouter: () => navigation.router,
  usePathname: () => navigation.pathname,
  useSearchParams: () => new URLSearchParams(navigation.search),
});
