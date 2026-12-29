// @vitest-environment node
// 정답표에 빠진 선택지가 있는지 본다. 저장본 없이 모든 PR에서 돈다.
import { describe, expect, it } from "vitest";
import { PROFILE_CATEGORIES } from "../../../../src/profile/field-definitions";
import { none } from "./decision.mjs";
import {
  forms,
  gaps,
  mismatches,
  profileChoices,
  unexpected,
} from "./decisions.mjs";

const choices = profileChoices(PROFILE_CATEGORIES);

it.each(Object.values(forms).map((form) => [form.title, form]))(
  "%s: 프로필의 모든 선택지에 정답이 있다",
  (_title, form) => {
    expect(gaps(form, choices)).toEqual([]);
  },
);

describe("정답표 검사", () => {
  const branch = "military.military.militaryBranch";

  it("정답이 없는 프로필 선택지의 이름을 알린다", () => {
    const form = structuredClone(forms.lotte);
    delete form.fields[branch].answers.해병대;
    expect(gaps(form, choices)).toEqual([
      `롯데: ${branch} 해병대의 정답이 없음`,
    ]);
  });

  it("저장본에 없는 정답과 목록, 정답표에 없는 목록을 알린다", () => {
    const form = {
      fields: {
        [branch]: {
          site: "군별",
          answers: { 해병대: "해병", 전투경찰: none("선택지 없음") },
        },
      },
      others: { "본인이 고르는 칸": ["지원경로", "희망지역"] },
    };
    const sites = new Map([
      ["회사", { 군별: ["해병대"], 지원경로: ["지인"], 계급: ["병장"] }],
    ]);
    expect(mismatches(form, sites)).toEqual([
      `회사 ${branch}: 군별에 해병이 없음`,
      "회사 계급: 정답표에 없는 목록 (병장)",
      "희망지역: 저장본 어디에도 없는 목록",
    ]);
  });

  it("알려진 버그는 넘기고, 고쳐진 버그는 지우라고 알린다", () => {
    const form = {
      known: { "#1": [`${branch} 해병대`, `${branch} 의무경찰`] },
    };
    const wrong = ["해병대", "해양경찰"].map((label) => ({
      key: branch,
      label,
      text: `${label} 틀림`,
    }));
    expect(unexpected(form, wrong)).toEqual([
      "해양경찰 틀림",
      `고쳐짐 #1 ${branch} 의무경찰: 정답표의 known에서 지운다`,
    ]);
  });
});
