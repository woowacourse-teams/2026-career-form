import { expect, it } from "vitest";
import { majorKey, majorQuery } from "./major-names";

it.each([
  ["소프트웨어공학과", "소프트웨어공학", "소프트웨어공학"],
  ["응용소프트웨어 전공", "응용소프트웨어", "응용소프트웨어"],
  ["응용소프트웨어전공", "응용소프트웨어", "응용소프트웨어"],
  ["컴퓨터공학부", "컴퓨터공학", "컴퓨터공학"],
  ["과", "과", "과"],
])("derives the major key and query of %s", (name, key, query) => {
  expect(majorKey(name)).toBe(key);
  expect(majorQuery(name)).toBe(query);
});
