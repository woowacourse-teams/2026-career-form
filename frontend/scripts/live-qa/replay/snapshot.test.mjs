// @vitest-environment node
import { createHash } from "node:crypto";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { gzipSync } from "node:zlib";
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

  it("reads the content type from the file name when the index has only names", () => {
    writeFileSync(join(root, "assets", "a.css"), "p{}");
    writeFileSync(
      join(root, "assets", "index.json"),
      JSON.stringify({ "/css/a.css": "a.css" }),
    );
    expect(snapshotReader(root).assets("assets")("/css/a.css")).toEqual({
      body: Buffer.from("p{}"),
      contentType: "text/css",
    });
  });

  it("answers a recorded response by its address, the company folder first", () => {
    const record = (directory, name, u, body) =>
      writeFileSync(
        join(root, directory, `${name}.json`),
        JSON.stringify({
          u,
          s: 200,
          h: [{ name: "content-type", value: "text/javascript" }],
          b: Buffer.from(body).toString("base64"),
        }),
      );
    mkdirSync(join(root, "own"));
    record("assets", "a", "https://{company}.example.com/a.js", "shared()");
    record("assets", "b", "https://{company}.example.com/b.js", "shared()");
    record("own", "b", "https://acme.example.com/b.js?v=1", "own()");
    const responses = snapshotReader(root).responses(
      "acme",
      ["own"],
      ["assets"],
    );
    expect(responses(new URL("https://acme.example.com/a.js"))).toEqual({
      body: Buffer.from("shared()"),
      contentType: "text/javascript",
    });
    expect(
      responses(new URL("https://acme.example.com/b.js?v=2")).body.toString(),
    ).toBe("own()");
    expect(
      responses(new URL("https://other.example.com/a.js")),
    ).toBeUndefined();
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

  describe("list", () => {
    const write = (file, value) =>
      writeFileSync(join(root, file), JSON.stringify(value));
    const answer = (name, word) => {
      const found = snapshotReader(root).list([], name, word);
      return found && JSON.parse(found.body);
    };
    beforeEach(() => {
      write("schools.json", [
        { nm: "가나대" },
        { nm: "ABC대" },
        { nm: "가다" },
      ]);
      write("saved.json", [{ nm: "저장한 응답" }]);
      write("exams.json", { total: 2, rows: [{ nm: "TOEIC" }, { nm: "HSK" }] });
      write("lists.json", [
        {
          name: "school",
          scope: "FULL",
          file: "schools.json",
          match: "nm",
          queries: { 가나: "saved.json" },
        },
        {
          name: "exam",
          scope: "FULL",
          file: "exams.json",
          at: "rows",
          match: "nm",
        },
        {
          name: "address",
          scope: "QUERIES",
          reason: "전체 목록이 없음",
          queries: { 가나로: "saved.json" },
        },
      ]);
    });

    it("answers with the saved response when the word was saved", () => {
      expect(answer("school", "가나")).toEqual([{ nm: "저장한 응답" }]);
      expect(answer("address", "가나로")).toEqual([{ nm: "저장한 응답" }]);
    });

    it("filters the full list for any other word, ignoring letter case", () => {
      expect(answer("school", "가")).toEqual([
        { nm: "가나대" },
        { nm: "가다" },
      ]);
      expect(answer("school", "abc")).toEqual([{ nm: "ABC대" }]);
      expect(answer("school", "없는대")).toEqual([]);
      expect(answer("exam", "toe")).toEqual({
        total: 2,
        rows: [{ nm: "TOEIC" }],
      });
    });

    it("answers a list that depends on another value by that value", () => {
      write("grades.json", { A: '[{"nm":"1급"}]', "": "[]" });
      write("grade-b.json", []);
      write("lists.json", [
        {
          name: "grade",
          scope: "BY_PARENT",
          files: {
            A: { file: "grades.json", key: "A" },
            "": { file: "grades.json", key: "" },
            B: { file: "grade-b.json" },
          },
        },
      ]);
      expect(answer("grade", "A")).toEqual([{ nm: "1급" }]);
      expect(answer("grade", "B")).toEqual([]);
      expect(answer("grade", "")).toEqual([]);
      expect(answer("grade", "C")).toBeUndefined();
    });

    it("reads a compressed list, a nested array, a case-sensitive site and a limit", () => {
      writeFileSync(
        join(root, "companies.json.gz"),
        gzipSync(
          JSON.stringify({
            code: "0000",
            data: {
              rows: [
                { nm: "LG" },
                { nm: "LG전자" },
                { nm: "lg사" },
                { nm: "gs" },
              ],
            },
          }),
        ),
      );
      write("words.json", { 가: '[{"nm":"가나"}]' });
      const company = {
        name: "company",
        scope: "FULL",
        file: "companies.json.gz",
        at: "data.rows",
        match: "nm",
        caseSensitive: true,
      };
      write("lists.json", [
        company,
        { ...company, name: "first", limit: 1 },
        { ...company, name: "prefix", caseSensitive: false, prefixFirst: true },
        {
          name: "saved",
          scope: "QUERIES",
          reason: "한 번에 100개만 준다",
          queries: { 가: { file: "words.json", key: "가" } },
        },
      ]);
      expect(answer("company", "LG")).toEqual({
        code: "0000",
        data: { rows: [{ nm: "LG" }, { nm: "LG전자" }] },
      });
      expect(answer("first", "LG").data.rows).toEqual([{ nm: "LG" }]);
      expect(answer("prefix", "전자").data.rows).toEqual([{ nm: "LG전자" }]);
      expect(answer("prefix", "g").data.rows).toEqual([
        { nm: "gs" },
        { nm: "LG" },
        { nm: "LG전자" },
        { nm: "lg사" },
      ]);
      expect(answer("saved", "가")).toEqual([{ nm: "가나" }]);
    });

    it("does not call a word unknown when the site also finds words the names lack", () => {
      write("lists.json", [
        {
          name: "exam",
          scope: "FULL",
          file: "schools.json",
          match: "nm",
          hiddenWords: true,
        },
      ]);
      expect(answer("exam", "가다")).toEqual([{ nm: "가다" }]);
      expect(answer("exam", "에이비씨")).toBeUndefined();
    });

    it("has no answer without a full list", () => {
      expect(answer("address", "다라로")).toBeUndefined();
      expect(answer("major", "가")).toBeUndefined();
    });
  });
});
