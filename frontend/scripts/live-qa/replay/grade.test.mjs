// @vitest-environment node
import { describe, expect, it } from "vitest";
import { BLANK, grade } from "./grade.mjs";

const expected = {
  school: "한양대학교",
  careers: { length: 2, 0: { end: "202402" } },
};
const screen = {
  school: "한양대학교",
  careers: [{ end: "202402", company: "테스트상사" }, { end: "" }],
};

describe("grade", () => {
  it("compares the cells the answer names and lists the others", () => {
    expect(grade({ expected }, screen)).toEqual({
      total: 3,
      wrong: [],
      known: [],
      fixed: [],
      unanswered: [
        { path: "careers.0.company", value: "테스트상사" },
        { path: "careers.1.end", value: "" },
      ],
      unused: [],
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
    expect(grade({ expected: { major: "" } }, { school: "" }).wrong).toEqual([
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

describe("cells left blank", () => {
  const form = {
    이름: "김가상",
    취미: "",
    희망연봉: { off: "잠김", value: "" },
    이메일: { off: "잠김", value: "fake@example.com" },
    논문: { off: "숨김", value: "" },
    경력: [{ 회사: "테스트상사", 연봉: "" }],
    대학원: { 학교: "", 전공: "" },
    자격증: [],
    openDialogs: 0,
  };
  const answer = { 이름: "김가상", 경력: { 0: { 회사: "테스트상사" } } };
  const blank = {
    취미: BLANK.notInProfile,
    "경력.연봉": BLANK.notInProfile,
    대학원: BLANK.notGiven,
    자격증: BLANK.notGiven,
  };

  it("asks for an answer or a reason for every visible, unlocked cell", () => {
    expect(grade({ expected: answer }, form).unanswered).toEqual([
      { path: "취미", value: "" },
      { path: "경력.0.연봉", value: "" },
      { path: "대학원.학교", value: "" },
      { path: "대학원.전공", value: "" },
      { path: "자격증", value: "" },
    ]);
    expect(grade({ expected: answer, blank }, form)).toMatchObject({
      wrong: [],
      unanswered: [],
      unused: [],
    });
  });

  it("fails a reason whose cell holds a value", () => {
    const written = { ...form, 대학원: { 학교: "한양대학교", 전공: "" } };
    expect(grade({ expected: answer, blank }, written).wrong).toEqual([
      { path: "대학원.학교", expected: "", actual: "한양대학교", ok: false },
    ]);
  });

  it("does not let one reason cover a group that is partly filled", () => {
    expect(
      grade(
        { expected: answer, blank: { ...blank, 경력: BLANK.notInProfile } },
        form,
      ).wrong,
    ).toMatchObject([{ path: "경력.0.회사", actual: "테스트상사" }]);
  });

  it("points out a reason whose cell is not on the screen or has an answer", () => {
    const stale = {
      ...blank,
      논문: BLANK.notGiven,
      특기: BLANK.notInProfile,
      이름: BLANK.notReplayed,
    };
    expect(grade({ expected: answer, blank: stale }, form).unused).toEqual([
      "논문",
      "특기",
      "이름",
    ]);
  });

  it("accepts a reason on a locked cell", () => {
    const locked = { ...blank, 희망연봉: BLANK.notReplayed };
    expect(grade({ expected: answer, blank: locked }, form).unused).toEqual([]);
  });

  it("rejects a reason outside the agreed list and a screen without cells", () => {
    expect(() =>
      grade({ expected: answer, blank: { 취미: "이번 범위가 아님" } }, form),
    ).toThrow("취미");
    expect(() => grade({ expected: {} }, { openDialogs: 0 })).toThrow(
      "읽은 줄이 없음",
    );
  });
});
