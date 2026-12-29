// @vitest-environment node
import { createHash } from "node:crypto";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { serveSnapshot } from "../browser.mjs";
import { snapshotReader } from "../snapshot.mjs";
import { hplaceV1 } from "./hplace-v1.mjs";

const ROAD = "서울특별시 중구 합성로 1";

describe("hplaceV1 address search", () => {
  let root;
  beforeEach(() => {
    root = mkdtempSync(join(tmpdir(), "replay-hplace-"));
    const shared = join(root, "hplace-v1", "shared");
    mkdirSync(join(shared, "assets"), { recursive: true });
    mkdirSync(join(shared, "searches"));
    writeFileSync(join(shared, "assets", "index.json"), "{}");
    const key = createHash("sha1").update(`address\n${ROAD}`).digest("hex");
    writeFileSync(
      join(shared, "searches", `address-${key.slice(0, 16)}.json`),
      '{"results":{}}',
    );
  });
  afterEach(() => rmSync(root, { recursive: true, force: true }));

  async function search(keyword) {
    let handler;
    const missed = await serveSnapshot(
      { route: (_, handle) => (handler = handle) },
      hplaceV1("wonik", 1)(snapshotReader(root)),
    );
    let answer;
    const query = new URLSearchParams({ confmKey: "site-key", keyword });
    await handler({
      request: () => ({
        url: () =>
          `https://business.juso.go.kr/addrlink/addrLinkApi.do?${query}`,
        method: () => "GET",
        postData: () => null,
        headers: () => ({}),
      }),
      fulfill: ({ body }) => (answer = body.toString()),
      abort: () => undefined,
    });
    return { answer, missed };
  }

  it("answers a saved search by its text, whatever the key is", async () => {
    expect(await search(ROAD)).toEqual({
      answer: '{"results":{}}',
      missed: [],
    });
  });

  it("reports an unsaved search without the key or the address", async () => {
    expect(await search(`${ROAD}1`)).toEqual({
      answer: undefined,
      missed: ["GET /addrlink/addrLinkApi.do"],
    });
  });
});
