import { render, screen, within } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type {
  FieldsAnalyzeRequest,
  PreparationAnalyzeRequest,
} from "../../api/types";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { resultWaitMs } from "./search-popup";
import {
  lotteHistoryAnalysis,
  lotteHistoryPreparation,
  lotteCertificateProfile,
  lotteEducationProfile,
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
    // The education groups make each analysis pass collect about 40 fields; a
    // full education run takes 45-80 s alone in jsdom and longer beside other
    // test files, so wait for the result screen up to two minutes.
    await screen.findByText("기입 결과", {}, { timeout: 120_000 }),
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
/** 학교 영역(`univDomastic`, `hsOversea` 등) 안 입력의 값. */
const inArea = (row: Element, area: string, name: string) =>
  row.querySelector<HTMLInputElement>(`[name="${area}"] input[name="${name}"]`)!
    .value;
const univ = (row: Element, name: string) => inArea(row, "univDomastic", name);
const gpaScale = (row: Element, prefix = "univ") => {
  const select = row.querySelector<HTMLSelectElement>(
    `div[name="${prefix}Common2"] select`,
  )!;
  return select.options[select.selectedIndex].textContent;
};
const shown = (select: HTMLSelectElement) => ({
  native: select.options[select.selectedIndex].textContent,
  button: select.parentElement!.querySelector('[role="combobox"]')!
    .textContent,
});
const chosen = (row: Element, name: string) =>
  shown(
    row.querySelector<HTMLSelectElement>(
      `div.select-custom-group[name="${name}"] > select`,
    )!,
  );
const finalEducation = () =>
  shown(document.querySelector<HTMLSelectElement>("#edulvl > select#edulvlcd")!);
const highSchool = () =>
  document.querySelector<HTMLElement>("div.form-field.ancestor > fieldset")!;
const college = () =>
  document.querySelector<HTMLElement>('div[name="collage"] > fieldset')!;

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

it("writes the first three of four certificates, keeps the date and number already there and lists the fourth with the maximum", async () => {
  const profile = lotteCertificateProfile();
  profile.certifications = [
    ...profile.certifications.slice(0, 2),
    { id: "certificate-3", sectionId: "certificate", values: { name: "합성개발자(SYND)", issuer: "합성진흥원" } },
    { id: "certificate-4", sectionId: "certificate", values: { name: "합성넷째자격", issuer: "합성공단" } },
  ];
  const { page } = await run(profile, () => {
    const [first] = rows("licenseField");
    first.querySelector<HTMLInputElement>('[name="licensedate"]')!.value = "20100101";
    first.querySelector<HTMLInputElement>('[name="input_licenseno"]')!.value = "기존-번호";
  });

  expect(page.addClicks()).toEqual(["licenseField.add", "licenseField.add"]);
  expect(rows("licenseField").map((row) => value(row, "licensename"))).toEqual([
    "합성기사",
    "합성산업기사",
    "합성개발자(SYND)",
  ]);
  expect(value(rows("licenseField")[0], "licensedate")).toBe("20100101");
  expect(value(rows("licenseField")[0], "input_licenseno")).toBe("기존-번호");

  const pending = within(screen.getByRole("tabpanel", { name: /^확인 필요/ }));
  const fourth = pending.getByText("합성넷째자격").closest("article")!;
  expect(fourth).toHaveTextContent("지원서에 최대 3개까지만 넣을 수 있어 넣지 않았어요.");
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

it("adds each language test with its score and date, choosing the language whose label equals the profile language", async () => {
  const { page } = await run(lotteLanguageProfile());

  expect(page.addClicks()).toEqual(["languageField.add", "languageField.add"]);
  const [l0, l1, l2] = rows("languageField");
  expect(value(l0, "langType")).toBe("영어");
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

it("confirms a grade the site shows as 줄임말(전체 이름) and reports a grade the site does not list", async () => {
  const profile = lotteLanguageProfile();
  const [first, second] = profile.languages;
  profile.languages = [
    { ...first, values: { ...first.values, testName: "OPIc", grade: "IH" } },
    { ...second, values: { ...second.values, grade: "Lv9" } },
  ];
  const { page } = await run(profile);

  const [l0, l1] = rows("languageField");
  expect(value(l0, "testNm")).toBe("OPIc");
  expect(value(l0, "scoreVal")).toBe("IH(Intermediate High)");
  expect(value(l0, "examDate")).toBe("20240102");
  expect(value(l1, "testNm")).toBe("");
  const pending = within(screen.getByRole("region", { name: "확인 필요한 항목" }))
    .getAllByTitle("필드로 이동")
    .map((name) => name.textContent!.replace("↗", ""));
  expect(pending).toEqual(["외국어 (2)"]);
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

const noCollegeBox = () =>
  document.querySelector<HTMLInputElement>('input[name="collageEnable"]')!;
const noCollege = () => noCollegeBox().checked;
const needsCheck = () =>
  within(screen.getByRole("region", { name: "확인 필요한 항목" }));
const collegeOnlyProfile = () => {
  const profile = lotteEducationProfile();
  profile.education = [profile.education[1]];
  delete profile.education[0].values.latestEducationType;
  return profile;
};

it("checks 전문대학 해당없음 when the profile has no 전문대학 entry", async () => {
  await run(lotteUniversityProfile());

  expect(noCollege()).toBe(true);
});

it("leaves 전문대학 해당없음 alone when the applicant already filled a 전문대학 field", async () => {
  await run(lotteUniversityProfile(), () => {
    noCollegeBox().click();
    document.querySelector<HTMLInputElement>('div[name="collage"] input[name="schnmfull"]')!.value = "합성전문대";
  });

  expect(noCollege()).toBe(false);
});

it("leaves 전문대학 해당없음 alone when the profile has a 전문대학 entry", async () => {
  const profile = lotteUniversityProfile();
  profile.education = [
    { ...profile.education[0], values: { ...profile.education[0].values, schoolType: "전문대학" } },
  ];
  await run(profile, () => noCollegeBox().click());

  expect(noCollege()).toBe(false);
});

it("turns 전문대학 해당없음 off and fills 전문대학 when no other field is left to fill", async () => {
  await run(collegeOnlyProfile());

  expect(noCollege()).toBe(false);
  expect(inArea(college(), "colDomastic", "schnmfull")).toBe("합성전문대학");
  expect(inArea(college(), "colDomastic", "majornmfull")).toBe("합성기술과");
  expect(value(college(), "finishpoint")).toBe("80");
});

it("lists a 전문대학 the site cannot find under 확인 필요", async () => {
  const profile = lotteEducationProfile();
  const [, junior, university] = profile.education;
  profile.education = [
    { ...junior, values: { ...junior.values, schoolName: "없는전문대학" } },
    university,
  ];
  await run(profile);

  expect(noCollege()).toBe(false);
  expect(inArea(college(), "colDomastic", "schnmfull")).toBe("");
  expect(monthOf(college(), "entyyyymm")).toBe("201503");
  expect(needsCheck().getByText("없는전문대학")).toBeVisible();
});

it("keeps 전문대학 해당없음 and a value the applicant left there, and lists 전문대학 as not filled", async () => {
  await run(collegeOnlyProfile(), () => {
    college().querySelector<HTMLInputElement>('div[name="entyyyymm"] input')!.value = "201001";
  });

  expect(noCollege()).toBe(true);
  expect(monthOf(college(), "entyyyymm")).toBe("201001");
  expect(value(college(), "finishpoint")).toBe("");
  expect(needsCheck().getByText("전문대학")).toBeVisible();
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

it("writes 최종학력, 고등학교, 전문대학, 대학교 and 대학원 석사·박사 each from its own profile entry", async () => {
  const { page } = await run(lotteEducationProfile());

  expect(finalEducation()).toEqual({ native: "박사", button: "박사" });

  const hs = highSchool();
  expect(inArea(hs, "hsDomastic", "schnmfull")).toBe("합성고등학교");
  expect(hs.querySelector<HTMLInputElement>('[name="hsDomastic"] div[name="gradyyyymm"] input')!.value).toBe("201502");
  expect(chosen(hs, "location")).toEqual({ native: "서울특별시", button: "서울특별시" });
  // 해외 영역의 같은 이름 칸은 건드리지 않는다.
  expect(inArea(hs, "hsOversea", "schnmfull")).toBe("");
  expect(hs.querySelector<HTMLInputElement>('[name="hsOversea"] div[name="gradyyyymm"] input')!.value).toBe("");

  const col = college();
  expect(inArea(col, "colDomastic", "schnmfull")).toBe("합성전문대학");
  expect(inArea(col, "colDomastic", "majornmfull")).toBe("합성기술과");
  expect(monthOf(col, "entyyyymm")).toBe("201503");
  expect(monthOf(col, "gradyyyymm")).toBe("201702");
  expect(chosen(col, "enttypecd").native).toBe("입학");
  expect(chosen(col, "gradtypecd")).toEqual({ native: "졸업", button: "졸업" });
  expect(value(col, "creditavgpoint")).toBe("3.5");
  expect(gpaScale(col, "col")).toBe("4.5 만점");
  expect(value(col, "finishpoint")).toBe("80");
  expect(noCollege()).toBe(false);

  // 전문대학 항목은 대학교 행을 늘리지 않는다.
  expect(page.addClicks()).toEqual([]);
  const [u0] = rows("univ");
  expect(rows("univ")).toHaveLength(1);
  expect(univ(u0, "schnmfull")).toBe("합성대학교");
  expect(univ(u0, "majornmfull")).toBe("합성학과");
  expect(monthOf(u0, "entyyyymm")).toBe("201703");
  expect(chosen(u0, "enttypecd").native).toBe("편입");
  expect(value(u0, "finishpoint")).toBe("130");

  for (const [prefix, school, major, start, end, gpa, thesis] of [
    ["ms", "합성대학교", "합성공학과", "201903", "202102", "4.1", "석사"],
    ["dr", "다른대학교", "다른학과", "202103", "202508", "4.3", "박사"],
  ]) {
    const [row] = rows(prefix);
    expect(inArea(row, `${prefix}Domastic`, "schnmfull")).toBe(school);
    expect(inArea(row, `${prefix}Domastic`, "majornmfull")).toBe(major);
    expect(monthOf(row, "entyyyymm")).toBe(start);
    expect(monthOf(row, "gradyyyymm")).toBe(end);
    expect(chosen(row, "enttypecd").native).toBe("입학");
    expect(chosen(row, "gradtypecd").native).toBe("졸업");
    expect(value(row, "creditavgpoint")).toBe(gpa);
    expect(gpaScale(row, prefix)).toBe("4.5 만점");
    expect(value(row, "thesistitle")).toBe(`합성 ${thesis} 논문`);
    expect(value(row, "thesissummary")).toBe(`합성 ${thesis} 논문 내용`);
  }
  expect(page.forbiddenClicks()).toBe(0);
});

it("puts 대학교 entries in university rows and the 전문대학 entry in 전문대학 only", async () => {
  const profile = lotteEducationProfile();
  const [, junior, university] = profile.education;
  profile.education = [
    university,
    junior,
    { ...university, id: "university-3", values: { ...university.values, schoolName: "다른대학교", majorName: "다른학과" } },
  ];
  const { page } = await run(profile);

  expect(page.addClicks()).toEqual(["univ.add"]);
  const [u0, u1] = rows("univ");
  expect(rows("univ")).toHaveLength(2);
  expect(univ(u0, "schnmfull")).toBe("합성대학교");
  expect(univ(u1, "schnmfull")).toBe("다른대학교");
  expect(univ(u1, "majornmfull")).toBe("다른학과");
  expect(inArea(college(), "colDomastic", "schnmfull")).toBe("합성전문대학");
  expect(monthOf(college(), "entyyyymm")).toBe("201503");
  expect(page.forbiddenClicks()).toBe(0);
});

it.each(["고등학교", "대학원(석박사통합)", "전문대학(전문학사)"])(
  "leaves 최종학력 on its placeholder for %s, which has no option, and still writes the other education fields",
  async (level) => {
    const profile = lotteEducationProfile();
    profile.education[1].values.latestEducationType = level;
    const { page } = await run(profile);

    const placeholder = "최종학력을 선택해 주세요.";
    expect(finalEducation()).toEqual({ native: placeholder, button: placeholder });
    expect(inArea(highSchool(), "hsDomastic", "schnmfull")).toBe("합성고등학교");
    expect(inArea(college(), "colDomastic", "schnmfull")).toBe("합성전문대학");
    expect(inArea(rows("dr")[0], "drDomastic", "schnmfull")).toBe("다른대학교");
    expect(page.forbiddenClicks()).toBe(0);
  },
);

it("leaves 대학원(석사) empty when the profile has two 석사 entries for its single row", async () => {
  const profile = lotteEducationProfile();
  const master = profile.education[3];
  profile.education.push({ ...master, id: "graduate-3", values: { ...master.values, schoolName: "다른대학교" } });
  const { page } = await run(profile);

  const [ms] = rows("ms");
  expect(inArea(ms, "msDomastic", "schnmfull")).toBe("");
  expect(monthOf(ms, "entyyyymm")).toBe("");
  expect(chosen(ms, "gradtypecd").native).toBe("졸업여부");
  expect(value(ms, "thesistitle")).toBe("");
  expect(value(ms, "thesissummary")).toBe("");
  const [dr] = rows("dr");
  expect(inArea(dr, "drDomastic", "schnmfull")).toBe("다른대학교");
  expect(value(dr, "thesistitle")).toBe("합성 박사 논문");
  expect(inArea(highSchool(), "hsDomastic", "schnmfull")).toBe("합성고등학교");
  expect(page.forbiddenClicks()).toBe(0);
});

it("cancels a school search the site answers with no result without waiting out the result time", async () => {
  const profile = lotteUniversityProfile();
  profile.education = [
    { ...profile.education[0], values: { ...profile.education[0].values, schoolName: "없는대학교" } },
  ];
  const { page } = await run(profile);

  const searches = page.schoolSearches();
  expect(searches).toEqual([{ query: "없는대학교", closedBy: "취소", ms: expect.any(Number) }]);
  expect(searches[0].ms).toBeLessThan(resultWaitMs);
  const [u0] = rows("univ");
  expect(univ(u0, "schnmfull")).toBe("");
  expect(monthOf(u0, "entyyyymm")).toBe("201503");
  expect(
    getComputedStyle(document.querySelector(".ui-popup-findschool-typ05")!)
      .display,
  ).toBe("none");
  expect(page.forbiddenClicks()).toBe(0);
});

it("writes nothing in and clicks nothing inside the 대학원(석사) group the site hides", async () => {
  let clicks = 0;
  const { page } = await run(lotteEducationProfile(), () => {
    const group = document.querySelector<HTMLElement>('div.form-field[name="ms-group"]')!;
    group.style.display = "none";
    group.addEventListener("click", () => clicks++, true);
  });

  const [ms] = rows("ms");
  expect(clicks).toBe(0);
  expect(inArea(ms, "msDomastic", "schnmfull")).toBe("");
  expect(monthOf(ms, "entyyyymm")).toBe("");
  expect(chosen(ms, "enttypecd").native).toBe("입학여부");
  expect(value(ms, "thesistitle")).toBe("");
  expect(value(ms, "thesissummary")).toBe("");
  expect(inArea(rows("dr")[0], "drDomastic", "schnmfull")).toBe("다른대학교");
  expect(inArea(highSchool(), "hsDomastic", "schnmfull")).toBe("합성고등학교");
  expect(univ(rows("univ")[0], "schnmfull")).toBe("합성대학교");
  expect(page.forbiddenClicks()).toBe(0);
});
