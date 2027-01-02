import { screen, within } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  mountSamsungEducation,
  samsungEducationProfile,
} from "./samsung.test-fixtures";
import { rows, runSamsung, value } from "./samsung.test-run";

afterEach(resetHplacePage);

it("fills the final education, the high school and one row per major", async () => {
  const page = mountSamsungEducation();
  await runSamsung(samsungEducationProfile());

  expect(
    ["#education", "#schl", "#grad", "#entym", "#gradym"].map(value),
  ).toEqual(["석사", "합성고(서울)", "졸업", "2012-03", "2015-02"]);
  expect(
    ["masconstnm", "masthesis"].map((n) => value(`[name="${n}"]`)),
  ).toEqual(["합성 연구", "합성 논문"]);
  const university = ["학사", "대한민국(서울)", "합성대", "졸업"];
  const period = ["2015-03", "2019-02"];
  expect(rows("#educationForm")).toEqual([
    [...university, "상경", "경영학", ...period, "주전공"],
    [...university, "전산/컴퓨터", "컴퓨터공학", ...period, "복수전공"],
    // 목록에 없는 학교, 계열을 모르는 전공, 받지 않는 4월 입학은 비운다.
    [
      "석사",
      "대한민국(서울)",
      "",
      "졸업",
      "",
      "없는계열학",
      "",
      "2021-02",
      "주전공",
    ],
  ]);
  // 학교명, 전공계열, 입학년월과 전공 소개서
  expect(screen.getByLabelText("확인 필요 4개")).toBeVisible();
  for (const label of [
    "학교명 (3)",
    "전공계열 (3)",
    "입학년월 (3)",
    "전공 소개서",
  ])
    expect(
      within(
        screen.getByRole("region", { name: "확인 필요한 항목" }),
      ).getByText(label),
    ).toBeVisible();
  expect(page.forbiddenClicks()).toBe(0);
});

it.each(["졸업", ""])(
  "answers the pass month of a qualification entry whose status is %j",
  async (completionStatus) => {
    const page = mountSamsungEducation();
    const profile = samsungEducationProfile();
    profile.education[0].values = {
      academicProcess: "대입 검정고시",
      qualificationPassDate: "2014-08-26",
      completionStatus,
    };
    await runSamsung(profile);

    expect(["#grad", "#entym"].map(value)).toEqual(["검정고시", "2014-08"]);
    expect(document.getElementById("modalConfirmTemplate")).not.toBeVisible();
    expect(page.forbiddenClicks()).toBe(0);
  },
);

it("leaves the pass month to the applicant when the profile has none", async () => {
  const page = mountSamsungEducation();
  const profile = samsungEducationProfile();
  profile.education[0].values = { academicProcess: "대입 검정고시" };
  await runSamsung(profile);

  expect(["#grad", "#entym"].map(value)).toEqual(["검정고시", ""]);
  // 취소하면 사이트가 졸업으로 바꾸므로 창을 닫지 않는다.
  expect(document.getElementById("modalConfirmTemplate")).toBeVisible();
  expect(
    within(screen.getByRole("region", { name: "확인 필요한 항목" })).getByText(
      "자격취득월",
    ),
  ).toBeVisible();
  expect(page.forbiddenClicks()).toBe(0);
});

it("keeps the graduation status of a high school entry", async () => {
  mountSamsungEducation();
  const profile = samsungEducationProfile();
  profile.education[0].values.academicProcess = "고등학교";
  await runSamsung(profile);

  expect(value("#grad")).toBe("졸업");
});

it("adds no row when the applicant already made one", async () => {
  mountSamsungEducation();
  (document.getElementById("education") as HTMLSelectElement).value = "2";
  document.querySelector<HTMLElement>(".degree")!.style.display = "";
  document.getElementById("addEducationBtn")!.click();
  await runSamsung(samsungEducationProfile(), false);

  expect(rows("#educationForm")).toEqual([
    ["", "", "", "", "", "", "", "", ""],
  ]);
  expect(screen.getByText(/이미 줄이 있어 추가하지 않았어요/)).toBeVisible();
});

it("keeps the main major when the double major has no name", async () => {
  mountSamsungEducation();
  const profile = samsungEducationProfile();
  Object.assign(profile.education[1].values, {
    additionalMajorName: "",
    // 부전공을 없음으로 바꿔도 먼저 적은 이름은 프로필에 남는다.
    minorName: "합성부전공",
  });
  await runSamsung(profile);

  expect(rows("#educationForm")).toHaveLength(2);
  expect(rows("#educationForm")[0][5]).toBe("경영학");
  expect(screen.getByText(/주전공만 넣었어요/)).toBeVisible();
});

it("leaves out an entry whose degree is not one the site offers", async () => {
  mountSamsungEducation();
  const profile = samsungEducationProfile();
  profile.education[2].values.degreeLevel = "석박사통합";
  await runSamsung(profile);

  expect(rows("#educationForm")).toHaveLength(2);
  expect(screen.getByText(/하나로 정할 수 없어 넣지 않았어요/)).toBeVisible();
});
