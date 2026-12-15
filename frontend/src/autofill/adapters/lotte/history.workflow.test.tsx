import { render, screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type {
  FieldsAnalyzeRequest,
  PreparationAnalyzeRequest,
} from "../../api/types";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  lotteHistoryAnalysis,
  lotteHistoryPreparation,
  lotteCertificateProfile,
  lotteHistoryProfile,
  lotteLanguageProfile,
  lotteUniversityProfile,
  mountLotteHistory,
} from "./history.test-fixtures";

afterEach(resetHplacePage);

async function run(profile: Profile, before?: () => void) {
  const page = mountLotteHistory();
  before?.();
  const fields: FieldsAnalyzeRequest[] = [];
  const preparations: PreparationAnalyzeRequest[] = [];
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => {
          preparations.push(request);
          return lotteHistoryPreparation(request);
        },
        analyzeFields: async (request) => {
          fields.push(request);
          return lotteHistoryAnalysis(request);
        },
      }}
    />,
  );
  expect(
    await screen.findByText("기입 결과", {}, { timeout: 20_000 }),
  ).toBeVisible();
  return { page, fields, preparations };
}

const rows = (name: string) => [
  ...document.querySelectorAll<HTMLElement>(
    `fieldset.form-field-body[name="${name}"]`,
  ),
];
const value = (row: Element, name: string) =>
  row.querySelector<HTMLInputElement | HTMLTextAreaElement>(
    `[name="${name}"]:is(input, textarea)`,
  )!.value;
const monthOf = (row: Element, name: string) =>
  row.querySelector<HTMLInputElement>(`div[name="${name}"] input`)!.value;
const univ = (row: Element, name: string) =>
  row.querySelector<HTMLInputElement>(`[name="univDomastic"] input[name="${name}"]`)!
    .value;
const gpaScale = (row: Element) => {
  const select = row.querySelector<HTMLSelectElement>(
    'div[name="univCommon2"] select',
  )!;
  return select.options[select.selectedIndex].textContent;
};
const chosen = (row: Element, name: string) => {
  const select = row.querySelector<HTMLSelectElement>(
    `div.select-custom-group[name="${name}"] > select`,
  )!;
  return {
    native: select.options[select.selectedIndex].textContent,
    button: select.parentElement!.querySelector('[role="combobox"]')!
      .textContent,
  };
};

it("turns each section on, adds one row per profile entry and writes every mapped field", async () => {
  const { page, fields, preparations } = await run(lotteHistoryProfile());

  expect(page.addClicks()).toEqual([
    "career.enable",
    "career.add",
    "project.enable",
  ]);
  expect(
    preparations[0].sections[0].actionCandidates.map((a) => a.domName),
  ).toEqual([
    "lotte.university.add",
    "lotte.language.add",
    "lotte.certificate.add",
    "lotte.career.add",
    "lotte.project.add",
  ]);
  const sent = fields.at(-1)!.sections[0];
  expect(sent.sectionId).toBe("lotte-history");
  expect(sent.fields.map((f) => f.domName)).toContain(
    "lotte.career.1.companyName",
  );

  const [c0, c1] = rows("career");
  expect(value(c0, "compnm")).toBe("합성상사");
  expect(chosen(c0, "inofficecd")).toEqual({ native: "퇴직", button: "퇴직" });
  expect(value(c0, "workstayyyymm")).toBe("201903");
  expect(value(c0, "workendyyyymm")).toBe("202102");
  expect(value(c0, "changereason")).toBe("합성 이직");
  expect(chosen(c0, "hiretypecd").native).toBe("정규직");
  expect(value(c0, "deptnm")).toBe("합성팀");
  expect(value(c0, "detaildesc")).toBe("합성 업무 내용");
  // 최종직위는 직급·직책 중 어느 칸인지 정할 수 없어 비워 둔다.
  expect(value(c0, "jobgreadnm")).toBe("");
  expect(value(c0, "jobrespnm")).toBe("");
  expect(value(c0, "yearsalary")).toBe("");

  expect(value(c1, "compnm")).toBe("합성기업");
  expect(chosen(c1, "inofficecd").native).toBe("재직");
  expect(chosen(c1, "hiretypecd").native).toBe("계약직");
  expect(value(c1, "workendyyyymm")).toBe("");

  const [p0] = rows("project");
  expect(rows("project")).toHaveLength(1);
  expect(value(p0, "projectnm")).toBe("합성 프로젝트");
  expect(value(p0, "performdesc")).toBe("합성 활동");
  expect(value(p0, "projectorgnm")).toBe("합성기관");
  expect(value(p0, "workstayyyymm")).toBe("202001");
  expect(value(p0, "workendyyyymm")).toBe("202006");
  expect(value(p0, "role")).toBe("합성역할");
  expect(page.forbiddenClicks()).toBe(0);
});

it("adds a university row per entry and picks the exact school and major in the search window", async () => {
  const { page } = await run(lotteUniversityProfile());

  expect(page.addClicks()).toEqual(["univ.add"]);
  const [u0, u1] = rows("univ");
  expect(univ(u0, "schnmfull")).toBe("합성대학교");
  expect(univ(u0, "majornmfull")).toBe("합성학과");
  expect(monthOf(u0, "entyyyymm")).toBe("201503");
  expect(monthOf(u0, "gradyyyymm")).toBe("201902");
  expect(chosen(u0, "enttypecd").native).toBe("입학");
  expect(chosen(u0, "gradtypecd")).toEqual({ native: "졸업", button: "졸업" });
  expect(value(u0, "creditavgpoint")).toBe("3.8");
  expect(gpaScale(u0)).toBe("4.5 만점");
  expect(value(u0, "finishpoint")).toBe("130");

  // 전공이 목록에 없으면 학교만 남기고 창을 닫는다.
  expect(univ(u1, "schnmfull")).toBe("다른대학교");
  expect(univ(u1, "majornmfull")).toBe("");
  expect(chosen(u1, "enttypecd").native).toBe("편입");
  expect(chosen(u1, "gradtypecd").native).toBe("졸업예정");
  expect(monthOf(u1, "entyyyymm")).toBe("201903");
  expect(monthOf(u1, "gradyyyymm")).toBe("");
  expect(
    getComputedStyle(document.querySelector(".ui-popup-findschool-typ05")!)
      .display,
  ).toBe("none");
  expect(page.forbiddenClicks()).toBe(0);
});

it("leaves the school empty when no listed school has exactly the profile name", async () => {
  const profile = lotteUniversityProfile();
  profile.education = [
    {
      ...profile.education[0],
      values: { ...profile.education[0].values, schoolName: "합성" },
    },
  ];
  const { page } = await run(profile);

  const [u0] = rows("univ");
  expect(page.schoolQueries()).toContain("합성");
  expect(univ(u0, "schnmfull")).toBe("");
  expect(univ(u0, "majornmfull")).toBe("");
  expect(monthOf(u0, "entyyyymm")).toBe("201503");
  expect(
    getComputedStyle(document.querySelector(".ui-popup-findschool-typ05")!)
      .display,
  ).toBe("none");
});

it("writes no profile major under a school the applicant chose differently", async () => {
  const profile = lotteUniversityProfile();
  profile.education = [profile.education[0]];
  const { page } = await run(profile, () => {
    rows("univ")[0].querySelector<HTMLInputElement>(
      '[name="univDomastic"] input[name="schnmfull"]',
    )!.value = "다른대학교";
  });

  const [u0] = rows("univ");
  expect(univ(u0, "schnmfull")).toBe("다른대학교");
  expect(univ(u0, "majornmfull")).toBe("");
  expect(page.schoolQueries()).toEqual([]);
  expect(monthOf(u0, "entyyyymm")).toBe("201503");
});

it("adds each certificate with its approved issuer and leaves one whose issuer is not listed empty", async () => {
  const { page } = await run(lotteCertificateProfile());

  expect(page.addClicks()).toEqual(["licenseField.add", "licenseField.add"]);
  const [c0, c1, c2] = rows("licenseField");
  expect(value(c0, "licensename")).toBe("합성기사");
  expect(value(c0, "licenseorgnm")).toBe("합성공단");
  expect(value(c0, "licensedate")).toBe("20200501");
  expect(value(c0, "input_licenseno")).toBe("SYN-0001");
  expect(value(c1, "licensename")).toBe("합성산업기사");
  expect(value(c1, "licenseorgnm")).toBe("다른공단");
  // 일자 없는 취득일은 8자리 날짜로 만들 수 없어 쓰지 않는다.
  expect(value(c1, "licensedate")).toBe("");
  // 프로필 발행기관이 목록에 없으면 다른 기관을 고르지 않고 비워 둔다.
  expect(value(c2, "licensename")).toBe("");
  expect(value(c2, "licenseorgnm")).toBe("");
  expect(
    getComputedStyle(document.querySelector(".ui-popup-find-certificate")!)
      .display,
  ).toBe("none");
  expect(page.forbiddenClicks()).toBe(0);
});

it("picks the listed certificate whose name only swaps the part in parentheses and whose issuer lists the profile issuer", async () => {
  const profile = lotteCertificateProfile();
  profile.certifications = [
    { id: "certificate-1", sectionId: "certificate", values: { name: "SYND(합성개발자)", issuer: "합성진흥원" } },
  ];
  const { page } = await run(profile);

  const [c0] = rows("licenseField");
  expect(value(c0, "licensename")).toBe("합성개발자(SYND)");
  expect(value(c0, "licenseorgnm")).toBe("합성진흥원(옛합성원, 구합성원)");
  expect(page.forbiddenClicks()).toBe(0);
});

it("adds each language test with its score and date, choosing the only language that lists the test", async () => {
  const { page } = await run(lotteLanguageProfile());

  expect(page.addClicks()).toEqual(["languageField.add", "languageField.add"]);
  const [l0, l1, l2] = rows("languageField");
  expect(value(l0, "langType")).toBe("EN");
  expect(value(l0, "testNm")).toBe("합성시험A");
  expect(value(l0, "scoreVal")).toBe("900");
  expect(value(l0, "examDate")).toBe("20240102");
  // 점수 선택 칸 시험. 일자 없는 취득일은 쓰지 않는다.
  expect(value(l1, "testNm")).toBe("합성말하기");
  expect(value(l1, "scoreVal")).toBe("Lv2");
  expect(value(l1, "examDate")).toBe("");
  // 성적조회가 필요한 시험은 쓰지 않고 창을 닫는다.
  expect(value(l2, "testNm")).toBe("");
  expect(
    getComputedStyle(
      document.querySelector("#langTypeSel")!.closest(".popup-container")!,
    ).display,
  ).toBe("none");
  expect(page.forbiddenClicks()).toBe(0);
});

it("closes the language window and leaves the row empty when the site rejects the score", async () => {
  const profile = lotteLanguageProfile();
  profile.languages = [
    { ...profile.languages[0], values: { ...profile.languages[0].values, grade: "9999" } },
  ];
  const { page } = await run(profile);

  const [l0] = rows("languageField");
  expect(value(l0, "testNm")).toBe("");
  expect(
    getComputedStyle(
      document.querySelector("#langTypeSel")!.closest(".popup-container")!,
    ).display,
  ).toBe("none");
  expect(page.forbiddenClicks()).toBe(0);
});

const noCollege = () =>
  document.querySelector<HTMLInputElement>('input[name="collageEnable"]')!.checked;

it("checks 전문대학 해당없음 when the profile has no 전문대학 entry", async () => {
  await run(lotteUniversityProfile());

  expect(noCollege()).toBe(true);
});

it("leaves 전문대학 해당없음 alone when the applicant already filled a 전문대학 field", async () => {
  await run(lotteUniversityProfile(), () => {
    document.querySelector<HTMLInputElement>('div[name="collage"] input[name="schnmfull"]')!.value = "합성전문대";
  });

  expect(noCollege()).toBe(false);
});

it("leaves 전문대학 해당없음 alone when the profile has a 전문대학 entry", async () => {
  const profile = lotteUniversityProfile();
  profile.education = [
    { ...profile.education[0], values: { ...profile.education[0].values, schoolType: "전문대학" } },
  ];
  await run(profile);

  expect(noCollege()).toBe(false);
});

it("leaves sections off when the profile has no career or project", async () => {
  const profile = lotteHistoryProfile();
  profile.careers = [];
  profile.projects = [];
  const { page } = await run(profile);

  expect(page.addClicks()).toEqual([]);
  for (const button of document.querySelectorAll<HTMLElement>(
    'button[name="enableBtn"]',
  ))
    expect(button.style.display).toBe("");
});

it("skips an unmatched employment type and an over-long reason but writes the rest of the row", async () => {
  const profile = lotteHistoryProfile();
  profile.careers = [
    {
      ...profile.careers[0],
      values: {
        ...profile.careers[0].values,
        employmentType: "아르바이트",
        terminationReason: "합성".repeat(11),
      },
    },
  ];
  await run(profile);

  const [c0] = rows("career");
  expect(chosen(c0, "hiretypecd").native).toBe("hiretypecd");
  expect(value(c0, "changereason")).toBe("");
  expect(value(c0, "compnm")).toBe("합성상사");
  expect(value(c0, "detaildesc")).toBe("합성 업무 내용");
});
