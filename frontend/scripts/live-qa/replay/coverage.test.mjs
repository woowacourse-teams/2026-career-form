// @vitest-environment node
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { afterEach, beforeEach, expect, it } from "vitest";
import { missing } from "./coverage.mjs";
import { snapshotReader } from "./snapshot.mjs";

let root;
const write = (file, value) =>
  writeFileSync(join(root, file), JSON.stringify(value));
const table = () => [
  {
    name: "exam",
    scope: "FULL",
    file: "searches/exam.json",
    count: 2,
    match: "nm",
    queries: { TOE: "searches/toe.json" },
  },
  {
    name: "grade",
    scope: "BY_PARENT",
    parents: [{ list: "exam", code: "cd" }],
    files: {
      A: { file: "searches/grade-a.json", count: 1 },
      B: { file: "searches/grade-b.json", count: 0 },
    },
  },
  {
    name: "address",
    scope: "QUERIES",
    reason: "외부 검색이라 전체 목록이 없음",
    queries: { 가나로: "searches/address.json" },
  },
];
const check = () => missing(snapshotReader(root), []);

beforeEach(() => {
  root = mkdtempSync(join(tmpdir(), "replay-coverage-"));
  mkdirSync(join(root, "searches"));
  write("searches/exam.json", [
    { cd: "A", nm: "TOEIC" },
    { cd: "B", nm: "HSK" },
  ]);
  write("searches/toe.json", [{ cd: "A", nm: "TOEIC" }]);
  write("searches/grade-a.json", [{ nm: "1급" }]);
  write("searches/grade-b.json", []);
  // 주소 검색은 JSON이 아닌 응답을 준다.
  writeFileSync(join(root, "searches/address.json"), "callback()");
  write("lists.json", table());
});
afterEach(() => rmSync(root, { recursive: true, force: true }));

it("finds nothing missing in a complete snapshot", () => {
  expect(check()).toEqual([]);
});

it("names a list whose file is gone or has a different number of items", () => {
  rmSync(join(root, "searches/exam.json"));
  write("searches/grade-a.json", []);
  expect(check()).toEqual([
    "exam: 파일 없음 (searches/exam.json)",
    "grade A: 항목이 1개가 아니라 0개",
  ]);
});

it("counts the items inside a whole response kept for each parent value", () => {
  const lists = table();
  const grade = lists[1];
  grade.at = "data.list";
  grade.files.A = { file: "searches/grade-a.json", key: "A", count: 1 };
  delete grade.files.B;
  grade.parents = [{ values: ["A"] }];
  write("lists.json", lists);
  rmSync(join(root, "searches/grade-b.json"));
  const saved = (list) =>
    write("searches/grade-a.json", { A: JSON.stringify({ data: { list } }) });
  saved([{ nm: "1급" }]);
  expect(check()).toEqual([]);
  saved([]);
  expect(check()).toEqual(["grade A: 항목이 1개가 아니라 0개"]);
});

it("names a parent value without its own list", () => {
  const lists = table();
  delete lists[1].files.B;
  write("lists.json", lists);
  rmSync(join(root, "searches/grade-b.json"));
  expect(check()).toEqual(["grade: B의 목록이 없음"]);
});

it("names a search whose real response differs from the filtered list", () => {
  write("searches/toe.json", [{ cd: "B", nm: "HSK" }]);
  expect(check()).toEqual([
    "exam TOE: 전체 목록을 거른 결과가 실제 응답과 다름",
  ]);
});

it("accepts extra items only when the site also finds words the names lack", () => {
  const lists = table();
  lists[0].queries = { 토익: "searches/toe.json" };
  write("lists.json", lists);
  const differs = ["exam 토익: 전체 목록을 거른 결과가 실제 응답과 다름"];
  expect(check()).toEqual(differs);
  lists[0].hiddenWords = true;
  write("lists.json", lists);
  expect(check()).toEqual([]);
  lists[0].queries = { HSK: "searches/toe.json" };
  write("lists.json", lists);
  expect(check()).toEqual([
    "exam HSK: 전체 목록을 거른 결과가 실제 응답과 다름",
  ]);
});

it("asks why a list has only searches and names files outside the table", () => {
  const lists = table();
  delete lists[2].reason;
  write("lists.json", lists);
  write("searches/extra.json", []);
  expect(check()).toEqual([
    "address: 전체 목록을 받지 못한 이유가 없음",
    "searches/extra.json: 목록표에 없는 파일",
  ]);
});
