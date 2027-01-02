import { act, screen } from "@testing-library/react";
import { hydrateRoot } from "react-dom/client";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { PUBLIC_PAGES } from "../scripts/site-pages.mjs";
import { SiteApp } from "./SiteApp";
import { renderPage } from "./entry-server";
import { HANDOFF_QUERY } from "./landing/handoff";

const STORE_LINK = 'a[href^="https://chromewebstore.google.com/"]';

beforeEach(() => vi.spyOn(window, "scrollTo").mockImplementation(() => {}));
afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  window.history.replaceState(null, "", "/");
  document.body.replaceChildren();
});

/** Opens the prerendered page the way main.tsx does, reporting mismatches. */
async function hydrate(path: string) {
  const root = document.createElement("div");
  root.innerHTML = renderPage(path);
  document.body.append(root);
  const mismatch = vi.fn();
  const error = vi.spyOn(console, "error").mockImplementation(() => {});
  const app = await act(async () =>
    hydrateRoot(root, <SiteApp path={path} />, {
      onRecoverableError: mismatch,
    }),
  );
  return { root, app, mismatch, error };
}

it.each(PUBLIC_PAGES)("hydrates %s without a mismatch", async (path) => {
  const { root, app, mismatch, error } = await hydrate(path);
  expect(root.querySelector("h1")).not.toBeNull();
  expect(mismatch).not.toHaveBeenCalled();
  expect(error).not.toHaveBeenCalled();
  await act(async () => app.unmount());
});

it("turns the prerendered install links into sharing on a phone", async () => {
  vi.stubGlobal(
    "matchMedia",
    vi.fn((query: string) => ({
      matches: query === HANDOFF_QUERY || query.includes("max-width: 700px"),
      addEventListener: () => {},
      removeEventListener: () => {},
    })),
  );
  const { root, app, mismatch } = await hydrate("/");
  expect(mismatch).not.toHaveBeenCalled();
  expect(root.querySelector(STORE_LINK)).toBeNull();
  expect(screen.getAllByRole("button", { name: "공유하기" })).not.toHaveLength(
    0,
  );
  await act(async () => app.unmount());
});

it("carries the campaign of the address into the prerendered links", async () => {
  window.history.replaceState(null, "", "/?utm_source=threads");
  const { root, app, mismatch } = await hydrate("/");
  const links = [...root.querySelectorAll<HTMLAnchorElement>(STORE_LINK)];
  expect(links.length).toBeGreaterThan(0);
  for (const link of links)
    expect(new URL(link.href).searchParams.get("utm_source")).toBe("threads");
  expect(mismatch).not.toHaveBeenCalled();
  await act(async () => app.unmount());
});
