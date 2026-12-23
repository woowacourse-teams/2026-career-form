import { afterEach, expect, it } from "vitest";
import type { ReviewPlanItem } from "../../review/review-plan";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  lotteHistoryResultMatches,
  lotteHistoryRetained,
  lotteHistorySameExistingValue,
} from "./history-write";
import {
  lotteHistoryAnalysis,
  mountLotteHistory,
} from "./history.test-fixtures";
import {
  analyzedField,
  lotteAnalysis,
  mountLottePersonal,
} from "./lotte.test-fixtures";
import { lottePersonalSameExistingValue } from "./personal-write";

afterEach(resetHplacePage);

it("treats an 8-digit personal date written from the profile date as the same value", () => {
  mountLottePersonal();
  const { handle, analysis } = analyzedField(
    "lotte.personal.serviceStartDate",
    lotteAnalysis,
  );

  expect(
    lottePersonalSameExistingValue(handle, { analysis }, "20150302", "2015-03-02"),
  ).toBe(true);
  expect(
    lottePersonalSameExistingValue(handle, { analysis }, "20150303", "2015-03-02"),
  ).toBe(false);
});

it("treats a 6-digit history month written from the profile date as the same value", () => {
  mountLotteHistory();
  const { handle, analysis } = analyzedField(
    "lotte.university.0.entranceMonth",
    lotteHistoryAnalysis,
  );

  expect(
    lotteHistorySameExistingValue(handle, { analysis }, "201503", "2015-03-02"),
  ).toBe(true);
  expect(
    lotteHistorySameExistingValue(handle, { analysis }, "201504", "2015-03-02"),
  ).toBe(false);
});

it("treats a language row the site already shows by name as the same value without an earlier run", () => {
  mountLotteHistory();
  const { handle, analysis } = analyzedField(
    "lotte.language.0.language",
    lotteHistoryAnalysis,
  );
  const item = {
    candidateId: handle.candidateId,
    analysis,
    profileValue: "영어",
  } as ReviewPlanItem;
  handle.elements[0].closest("fieldset")!
    .querySelector<HTMLInputElement>('input[name="langType"]')!.value = "영어";

  expect(lotteHistorySameExistingValue(handle, { analysis }, "영어", "영어")).toBe(true);
  expect(lotteHistorySameExistingValue(handle, { analysis }, "일본어", "영어")).toBe(false);
  expect(lotteHistoryRetained(handle, item)).toBe(true);
});

it("treats a language grade the site shows as 줄임말(전체 이름) as the same grade, never as a similar one", () => {
  mountLotteHistory();
  const { handle, analysis } = analyzedField(
    "lotte.language.0.score",
    lotteHistoryAnalysis,
  );
  const item = {
    candidateId: handle.candidateId,
    analysis,
    profileValue: "IM1",
  } as ReviewPlanItem;
  const score = handle.elements[0]
    .closest("fieldset")!
    .querySelector<HTMLInputElement>('input[name="scoreVal"]')!;

  for (const [page, same] of [
    ["IM1(Intermediate Mid 1)", true],
    ["IM2(Intermediate Mid 2)", false],
  ] as const) {
    score.value = page;
    expect(lotteHistorySameExistingValue(handle, { analysis }, page, "IM1")).toBe(same);
    expect(lotteHistoryRetained(handle, item)).toBe(same);
    expect(lotteHistoryResultMatches(handle, item, page, "IM1")).toBe(same);
  }
});

it("reports a written history month as matching the profile date on the result screen", () => {
  mountLotteHistory();
  const { handle, analysis } = analyzedField(
    "lotte.university.0.entranceMonth",
    lotteHistoryAnalysis,
  );
  const item = { candidateId: handle.candidateId, analysis } as ReviewPlanItem;

  expect(lotteHistoryResultMatches(handle, item, "201503", "2015-03-02")).toBe(true);
  expect(lotteHistoryResultMatches(handle, item, "201504", "2015-03-02")).toBe(false);
});
