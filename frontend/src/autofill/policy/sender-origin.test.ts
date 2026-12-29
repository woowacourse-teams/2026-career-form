import { describe, expect, it } from "vitest";

import { isSameOriginSubFrame, webOrigin } from "./sender-origin";

describe("webOrigin", () => {
  it.each([
    ["https://apply.example.test/form?id=1", "https://apply.example.test"],
    ["http://apply.example.test:8080/", "http://apply.example.test:8080"],
    ["about:blank", undefined],
    ["chrome-extension://abc/page.html", undefined],
    ["not a url", undefined],
    [undefined, undefined],
  ])("reads %j as %j", (url, origin) => {
    expect(webOrigin(url)).toBe(origin);
  });
});

describe("isSameOriginSubFrame", () => {
  const frame = {
    origin: "https://apply.example.test",
    frameId: 2,
    tab: { url: "https://apply.example.test/frameset" },
  };

  it("accepts a sub frame from the tab's own origin", () => {
    expect(isSameOriginSubFrame(frame)).toBe(true);
  });

  it.each([
    ["the top frame", { ...frame, frameId: 0 }],
    ["a frame without an id", { ...frame, frameId: undefined }],
    ["another origin", { ...frame, origin: "https://ads.example.test" }],
    ["a tab without a url", { ...frame, tab: {} }],
    ["a sender without an origin", { ...frame, origin: undefined }],
  ])("rejects %s", (_, sender) => {
    expect(isSameOriginSubFrame(sender)).toBe(false);
  });
});
