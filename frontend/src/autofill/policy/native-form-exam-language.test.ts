/** Exams MRS2 lists once per language ("OPIc(영어)") against the profile's "OPIc". */
import { afterEach, expect, it } from "vitest";
import seed from "../../../../backend/src/main/resources/policies/hplace-mrs2-v5.json";
import { createEmptyProfile, type FieldValues } from "../../profile/model";
import { collectFieldsSnapshot } from "../dom/collect";
import { buildReviewPlan } from "../review/review-plan";
import {
  installExecutionPolicy,
  type ExecutionPolicy,
} from "../workflow/execution-policy";
import { buildResultModel } from "../workflow/result-model";
import { nativeFieldsAnalysis } from "../workflow/test-utils/hplace-native-workflow";
import { nativeRepeatableProfileCount } from "./native-form-row-assignment";

afterEach(() => installExecutionPolicy(document));

/** One exam row; a title makes it a row the applicant saved earlier. */
const examRow = (index: number, title = "") => {
  const name = `languageExam[${index}]`;
  return `<div class="loop" data-loop="languageExam" data-index="${index}"><div class="span"><div class="search"><label><input type="search" data-type="foreignExam"></label><div class="searchResult"></div></div><input type="hidden" name="${name}.languageExamName" value="${title}"><span class="searchResultName">${title}</span><input type="text" class="hidden" name="${name}.languageExamCode" value="${title && "900001"}"></div><div data-template="detail">${title && `<select name="${name}.gradeCode"><option value=""></option><option value="910001" selected>Intermediate High</option></select>`}<input type="hidden" name="${name}.languageExamSn"></div><button type="button" data-button="add"></button></div>`;
};

function examReview(titles: string[], exams: FieldValues[]) {
  window.history.replaceState({}, "", "/mrs2/applicant/resume/writeResume");
  document.body.innerHTML =
    seed.executionPolicy.browserPolicy.nativeForm.assetPaths
      .map((src) => `<script src="${src}"></script>`)
      .join("") +
    `<form id="frm"><div id="wrapResume"><section class="writeResume" data-code="18"><div class="subject" data-code="165" data-wrap="foreignExam">${titles.map((title, index) => examRow(index, title)).join("")}</div></section></div></form>`;
  const policy = structuredClone(
    seed.executionPolicy,
  ) as unknown as ExecutionPolicy;
  installExecutionPolicy(document, policy);
  const profile = createEmptyProfile();
  profile.languages = exams.map((values, index) => ({
    id: `exam-${index}`,
    sectionId: "languageTest",
    values,
  }));
  const { registry, request } = collectFieldsSnapshot(document);
  const names = buildReviewPlan({
    analysis: nativeFieldsAnalysis(request, policy),
    profile,
    registry,
  }).items.filter(
    (item) =>
      item.analysis?.valueBinding?.profileFieldKey ===
      "languages.languageTest.testName",
  );
  return {
    names,
    rowsNeeded: nativeRepeatableProfileCount(
      document,
      "hplace.mrs2.foreignExam.add",
      profile,
    ),
    result: buildResultModel({
      reviewItems: names,
      results: [],
      profile,
      fieldStateFor: (candidateId) => {
        const lookup = registry.lookupField(candidateId);
        return "handle" in lookup
          ? { value: titles[0], visible: true, handle: lookup.handle }
          : undefined;
      },
    }),
  };
}

it("carries each entry's own language with its exam name", () => {
  const { names } = examReview(
    ["", "", ""],
    [
      { testName: "OPIc", language: "영어" },
      { testName: "HSK", language: "중국어" },
      { testName: "JLPT" },
    ],
  );
  expect(names.map((item) => [item.profileValue, item.searchLanguage])).toEqual(
    [
      ["OPIc", "영어"],
      ["HSK", "중국어"],
      ["JLPT", undefined],
    ],
  );
});

it("recognizes a saved OPIc(영어) row as the English OPIc entry instead of adding a row", () => {
  const { names, rowsNeeded, result } = examReview(
    ["OPIc(영어)"],
    [{ testName: "OPIc", language: "영어", grade: "IH" }],
  );
  expect(rowsNeeded).toBe(1);
  expect(names).toHaveLength(1);
  expect(names[0]).toMatchObject({ disabled: true, itemIndex: 0 });
  expect(names[0].reason).toContain("이미 입력된 항목");
  expect(result.pending).toEqual([]);
  expect(result.skipped.map(({ reason }) => reason)).toEqual(["기존 값 유지"]);
});

it.each([
  ["another language", { testName: "OPIc", language: "일본어" }],
  ["no language", { testName: "OPIc" }],
])(
  "keeps a saved OPIc(영어) row apart from an OPIc entry with %s",
  (_, exam) => {
    expect(examReview(["OPIc(영어)"], [exam]).rowsNeeded).toBe(2);
  },
);
