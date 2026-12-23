// @vitest-environment node
import { describe, expect, it, vi } from "vitest";
import { serveSnapshot } from "./browser.mjs";

const site = {
  respond: ({ url }) =>
    url.pathname === "/form"
      ? { body: "saved", contentType: "text/html" }
      : undefined,
  ignores: (url) => url.pathname === "/analytics",
};

async function serve() {
  let handler;
  const missed = await serveSnapshot({ route: (_, h) => (handler = h) }, site);
  const request = async (url, method = "GET") => {
    const route = {
      request: () => ({
        url: () => url,
        method: () => method,
        postData: () => null,
        headers: () => ({}),
      }),
      continue: vi.fn(),
      fulfill: vi.fn(),
      abort: vi.fn(),
    };
    await handler(route);
    return route;
  };
  return { missed, request };
}

describe("serveSnapshot", () => {
  it("answers a saved request from the snapshot", async () => {
    const { missed, request } = await serve();
    const route = await request("https://jobs.example.com/form?step=2");
    expect(route.fulfill).toHaveBeenCalledWith(
      expect.objectContaining({ status: 200, body: "saved" }),
    );
    expect(missed).toEqual([]);
  });

  it("blocks and reports a request the snapshot does not have", async () => {
    const { missed, request } = await serve();
    const route = await request("https://jobs.example.com/save?name=a", "POST");
    expect(route.abort).toHaveBeenCalled();
    expect(route.continue).not.toHaveBeenCalled();
    expect(missed).toEqual(["POST /save"]);
  });

  it("blocks an unrelated request without reporting it", async () => {
    const { missed, request } = await serve();
    const route = await request("https://stats.example.com/analytics");
    expect(route.abort).toHaveBeenCalled();
    expect(missed).toEqual([]);
  });

  it("lets only the local server through", async () => {
    const { request } = await serve();
    const local = await request("http://localhost:8080/api/v1/fields/analyze");
    expect(local.continue).toHaveBeenCalled();
    const lookalike = await request("http://localhost.example.com/api");
    expect(lookalike.continue).not.toHaveBeenCalled();
  });
});
