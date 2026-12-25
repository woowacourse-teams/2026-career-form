import { afterEach, expect, it } from "vitest";
import { collectFieldsSnapshot } from "../../dom/collect";
import { buildReviewPlan } from "../../review/review-plan";
import { resultFieldState } from "../../workflow/result-field-state";
import { buildResultModel } from "../../workflow/result-model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  lotteAnalysis,
  lottePersonalProfile,
  mountLottePersonal,
} from "./lotte.test-fixtures";

afterEach(resetHplacePage);

/** 병역여부 칸의 검토 항목과, 아무것도 쓰지 않았을 때 결과 화면에 나오는지. */
function military(militaryStatus: string, militaryType: string) {
  mountLottePersonal();
  const profile = lottePersonalProfile();
  Object.assign(profile.military, { militaryStatus, militaryType });
  const { request, registry } = collectFieldsSnapshot(document);
  const id = request.sections[0].fields.find(
    ({ domName }) => domName === "lotte.personal.militaryType",
  )!.candidateId;
  const { items } = buildReviewPlan({
    analysis: lotteAnalysis(request),
    profile,
    registry,
    // 어댑터는 안내 문구만 고른 칸을 빈 칸으로 본다.
    ignoreCurrentValueCandidateIds: new Set([id]),
  });
  const item = items.find(({ candidateId }) => candidateId === id)!;
  const { pending } = buildResultModel({
    reviewItems: [item],
    results: [],
    profile,
    fieldStateFor: (field) => resultFieldState(registry, document, field),
  });
  return { chosen: item.profileValue, reported: pending.length > 0 };
}

it.each([
  ["미필", "", "미필(미입대)"],
  ["면제", "", "면제"],
  ["군필", "현역병", "사병(전역(예정))"],
])("chooses 병역여부 for %s %s", (status, type, label) => {
  expect(military(status, type).chosen).toBe(label);
});

it.each([
  ["군필", ""],
  ["복무중", ""],
  ["비대상", ""],
  ["군필", "상근예비역"],
])("chooses nothing for %s %s and lists the field as pending", (status, type) => {
  expect(military(status, type)).toEqual({ chosen: undefined, reported: true });
});
