// @vitest-environment node
import { describe, expect, it } from "vitest";
import { grade } from "./grade.mjs";

const expected = {
  school: "한양대학교",
  careers: { length: 2, 0: { end: "202402" } },
};
const screen = {
  school: "한양대학교",
  careers: [{ end: "202402", company: "테스트상사" }, { end: "" }],
};

describe("grade", () => {
  it("compares only the cells the answer names", () => {
    expect(grade({ expected }, screen)).toEqual({
      total: 3,
      wrong: [],
      known: [],
      fixed: [],
    });
  });

  it("reports a wrong cell with its answer and the screen value", () => {
    const wrong = { ...screen, careers: [{ end: "202401" }] };
    expect(grade({ expected }, wrong).wrong).toEqual([
      {
        path: "careers.0.end",
        expected: "202402",
        actual: "202401",
        ok: false,
      },
      { path: "careers.length", expected: 2, actual: 1, ok: false },
    ]);
  });

  it("reads a missing cell as null, never as an empty answer", () => {
    expect(grade({ expected: { major: "" } }, {}).wrong).toEqual([
      { path: "major", expected: "", actual: null, ok: false },
    ]);
  });

  it("does not count a known bug as wrong", () => {
    const result = grade(
      { expected, known: { school: "#584" } },
      { ...screen, school: "" },
    );
    expect(result.wrong).toEqual([]);
    expect(result.known).toMatchObject([{ path: "school", issue: "#584" }]);
  });

  it("points out a known bug that is fixed", () => {
    const result = grade({ expected, known: { school: "#584" } }, screen);
    expect(result.fixed).toMatchObject([{ path: "school", issue: "#584" }]);
  });

  it("rejects a known bug on a cell the answer does not name", () => {
    expect(() => grade({ expected, known: { schol: "#584" } }, screen)).toThrow(
      "schol",
    );
  });
});
