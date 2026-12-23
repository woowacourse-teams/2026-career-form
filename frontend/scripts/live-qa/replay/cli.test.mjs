// @vitest-environment node
import { spawnSync } from "node:child_process";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const cli = resolve("scripts/live-qa/replay/cli.mjs");
const run = (...args) =>
  spawnSync(process.execPath, [cli, ...args], {
    encoding: "utf8",
    env: { ...process.env, SITE_SNAPSHOTS: "" },
  });

describe("replay cli", () => {
  it("asks for the snapshots", () => {
    const result = run();
    expect(result.status).toBe(2);
    expect(result.stderr).toContain("--snapshots");
  });

  it("rejects an unknown suite instead of passing with nothing run", () => {
    const result = run("--snapshots", ".", "--suite", "lotte-histroy");
    expect(result.status).toBe(2);
    expect(result.stderr).toContain("lotte-histroy");
  });
});
