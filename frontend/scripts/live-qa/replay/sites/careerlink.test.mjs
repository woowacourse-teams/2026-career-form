// @vitest-environment node
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { snapshotReader } from "../snapshot.mjs";
import { careerlink } from "./careerlink.mjs";

describe("careerlink", () => {
  let root;
  const write = (path, content) => {
    mkdirSync(dirname(join(root, path)), { recursive: true });
    writeFileSync(join(root, path), content);
  };
  beforeEach(() => {
    root = mkdtempSync(join(tmpdir(), "replay-careerlink-"));
    write("careerlink/acme/definition.json", JSON.stringify({ editYn: "Y" }));
    write(
      "careerlink/acme/assets/page.json",
      JSON.stringify({
        u: "https://acme.careerlink.kr/jobs/apply?coNo=1",
        s: 200,
        h: [{ name: "content-type", value: "text/html" }],
        b: Buffer.from('{"grpCoNo":"CO1"}').toString("base64"),
      }),
    );
    mkdirSync(join(root, "careerlink/shared/assets"), { recursive: true });
    write("careerlink/shared/lists/_v1_hisc_list_.json", '{"code":"0000"}');
    write("careerlink/shared/lists.json", "[]");
  });
  afterEach(() => rmSync(root, { recursive: true, force: true }));

  const site = () => careerlink("acme")(snapshotReader(root));
  const api = (path, body = "{}") => ({
    url: new URL(`https://api.inhr.co.kr${path}`),
    method: "POST",
    body,
  });
  const data = (answer) => JSON.parse(answer.body).data;

  it("passes the login with a cookie named after the company group", async () => {
    const cookies = [];
    await site().prepare({
      addCookies: async (added) => cookies.push(...added),
    });
    expect(cookies).toEqual([
      expect.objectContaining({
        name: "CAREERLINK_SITE_CO1",
        domain: "acme.careerlink.kr",
      }),
    ]);
  });

  it("sends the rows a dialog saved back with the application", () => {
    const acme = site();
    expect(data(acme.respond(api("/v1/apply/detail")))).toEqual({
      editYn: "Y",
    });
    const rows = { univInfoList: { 0: [{ formCd: "UNIV_NM" }] } };
    acme.respond(api("/v1/apply/univ/save", JSON.stringify(rows)));
    expect(data(acme.respond(api("/v1/apply/detail")))).toEqual({
      editYn: "Y",
      ...rows,
    });
  });

  it("answers no temporary save or submission", () => {
    const acme = site();
    expect(acme.respond(api("/v1/apply/temp/save"))).toBeUndefined();
    expect(acme.respond(api("/v1/apply/final/save"))).toBeUndefined();
  });

  it("answers a list only for the saved request body", () => {
    const acme = site();
    expect(acme.respond(api("/v1/hisc/list")).body).toBe('{"code":"0000"}');
    expect(acme.respond(api("/v1/hisc/list", '{"srch":"a"}'))).toBeUndefined();
  });
});
