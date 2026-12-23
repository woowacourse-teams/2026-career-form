import { afterEach, expect, it } from "vitest";
import {
  createEmptyProfile,
  type Profile,
  type RepeatedProfileCategoryId,
} from "../../../profile/model";
import { collectFieldsSnapshot } from "../../dom/collect";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { getWorkflowAdapter } from "../workflow";
import { mountLotteHistory } from "./history.test-fixtures";
import { lotteProfileAssignment, lotteProfileCount } from "./profile-rows";

afterEach(resetHplacePage);

function profileWith(
  category: RepeatedProfileCategoryId,
  sectionId: string,
  values: Record<string, string>[],
): Profile {
  const profile = createEmptyProfile();
  profile[category] = values.map((entry, index) => ({
    id: `${sectionId}-${index + 1}`,
    sectionId,
    values: entry,
  }));
  return profile;
}

/** 화면의 추가 버튼으로 묶음의 행을 `count`개로 만든다. */
function showRows(rowName: string, count: number): void {
  const rows = () =>
    document.querySelectorAll<HTMLElement>(
      `fieldset.form-field-body[name="${rowName}"]`,
    );
  rows()[0]
    .closest(".ui-form-section")
    ?.querySelector<HTMLButtonElement>('button[name="enableBtn"]')
    ?.click();
  while (rows().length < count)
    rows()
      [rows().length - 1].querySelector<HTMLButtonElement>(
        'button[name="addBtn"]',
      )!
      .click();
}

/** 행마다 `key` 칸이 받을 프로필 항목의 순번, 또는 연결하지 않는 이유. */
function assigned(group: string, key: string, profile: Profile) {
  const { registry, request } = collectFieldsSnapshot(document);
  return request.sections
    .flatMap((section) => section.fields)
    .filter(({ domName }) =>
      new RegExp(`^lotte\\.${group}\\.\\d+\\.${key}$`).test(domName ?? ""),
    )
    .map(({ candidateId }) => {
      const lookup = registry.lookupField(candidateId);
      if (!("handle" in lookup)) throw new Error(`no handle: ${candidateId}`);
      return lotteProfileAssignment(lookup.handle, profile);
    });
}

const plan = (profile: Profile) =>
  getWorkflowAdapter(document).planEntries?.(document, profile);

it.each([
  {
    group: "university",
    rowName: "univ",
    category: "education",
    sectionId: "university",
    key: "entranceMonth",
    title: "schoolName",
    section: "대학교",
    max: 3,
  },
  {
    group: "language",
    rowName: "languageField",
    category: "languages",
    sectionId: "languageTest",
    key: "testName",
    title: "testName",
    section: "공인외국어시험",
    max: 3,
  },
  {
    group: "certificate",
    rowName: "licenseField",
    category: "certifications",
    sectionId: "certificate",
    key: "name",
    title: "name",
    section: "자격증/면허증",
    max: 3,
  },
  {
    group: "career",
    rowName: "career",
    category: "careers",
    sectionId: "career",
    key: "companyName",
    title: "companyName",
    section: "직장경력",
    max: 10,
  },
  {
    group: "project",
    rowName: "project",
    category: "projects",
    sectionId: "project",
    key: "name",
    title: "projectName",
    section: "프로젝트",
    max: 10,
  },
] as const)(
  "gives the $group rows the first $max profile entries and reports the one past the maximum",
  ({ group, rowName, category, sectionId, key, title, section, max }) => {
    mountLotteHistory();
    const profile = profileWith(
      category,
      sectionId,
      Array.from({ length: max + 1 }, (_, i) => ({ [title]: `합성 ${i + 1}` })),
    );

    expect(lotteProfileCount(`lotte.${group}.add`, profile)).toBe(max);
    showRows(rowName, max);
    expect(assigned(group, key, profile)).toEqual(
      Array.from({ length: max }, (_, i) => i),
    );
    expect(plan(profile)).toEqual({
      sections: [],
      total: 0,
      issues: [
        {
          section,
          entry: `합성 ${max + 1}`,
          reason: `지원서에 최대 ${max}개까지만 넣을 수 있어 넣지 않았어요.`,
        },
      ],
    });
  },
);

it("counts only 대학교 entries toward the 대학교 maximum", () => {
  mountLotteHistory();
  const profile = profileWith("education", "university", [
    { schoolName: "합성 1" },
    { schoolName: "합성전문대학", schoolType: "전문대학" },
    { schoolName: "합성 2" },
    { schoolName: "합성 3" },
  ]);

  showRows("univ", 3);
  expect(assigned("university", "entranceMonth", profile)).toEqual([0, 2, 3]);
  expect(plan(profile)?.issues).toEqual([]);
});

it("reports nothing past the maximum for a group the page does not show", () => {
  mountLotteHistory();
  const careers = Array.from({ length: 11 }, () => ({ companyName: "합성" }));

  expect(plan(profileWith("careers", "career", careers))?.issues).toEqual([]);
});

it("does not call certificates 학력 when the page has fewer rows than entries", () => {
  mountLotteHistory();
  const profile = profileWith("certifications", "certificate", [
    { name: "합성 1" },
    { name: "합성 2" },
  ]);

  expect(assigned("certificate", "name", profile)).toEqual([
    {
      reason:
        "반복 입력 행과 저장된 프로필 항목의 개수가 달라 안전하게 연결할 수 없습니다.",
    },
  ]);
});

it("still leaves the single 석사 row to the user when the profile has two 석사 entries", () => {
  mountLotteHistory();
  const profile = profileWith("education", "graduateSchool", [
    { schoolName: "합성 1", degreeLevel: "석사" },
    { schoolName: "합성 2", degreeLevel: "석사" },
  ]);

  expect(assigned("master", "thesisTitle", profile)).toEqual([
    {
      reason: "같은 학력 항목이 여러 개라 한 칸에 안전하게 연결할 수 없습니다.",
    },
  ]);
  expect(plan(profile)?.issues).toEqual([]);
});
