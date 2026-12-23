// @vitest-environment node
import { createHash } from "node:crypto";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { snapshotReader } from "./snapshot.mjs";

describe("snapshotReader", () => {
  let root;
  beforeEach(() => {
    root = mkdtempSync(join(tmpdir(), "replay-snapshot-"));
    mkdirSync(join(root, "assets"));
    mkdirSync(join(root, "searches"));
  });
  afterEach(() => rmSync(root, { recursive: true, force: true }));

  it("answers a saved asset by its path and nothing else", () => {
    writeFileSync(join(root, "assets", "a.js"), "run()");
    writeFileSync(
      join(root, "assets", "index.json"),
      JSON.stringify({ "/js/a.js": { f: "a.js", ct: "text/javascript" } }),
    );
    const assets = snapshotReader(root).assets("assets");
    expect(assets("/js/a.js")).toEqual({
      body: Buffer.from("run()"),
      contentType: "text/javascript",
    });
    expect(assets("/js/b.js")).toBeUndefined();
  });

  it("answers a search only when the kind and the whole body match", () => {
    const key = createHash("sha1").update("school\nname=a").digest("hex");
    writeFileSync(
      join(root, "searches", `school-${key.slice(0, 16)}.json`),
      "[1]",
    );
    const { search } = snapshotReader(root);
    expect(search(["searches"], "school", "name=a").body.toString()).toBe(
      "[1]",
    );
    expect(search(["searches"], "school", "name=ab")).toBeUndefined();
    expect(search(["searches"], "major", "name=a")).toBeUndefined();
  });
});
