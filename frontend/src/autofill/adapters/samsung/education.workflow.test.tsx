import { fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import type { Profile } from "../../../profile/model";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  mountSamsungEducation,
  samsungAnalysis,
  samsungEducationProfile,
} from "./samsung.test-fixtures";

afterEach(resetHplacePage);

const shown = (element: Element) =>
  element instanceof HTMLSelectElement
    ? element.value && element.selectedOptions[0].textContent
    : (element as HTMLInputElement).value;
const value = (selector: string) => shown(document.querySelector(selector)!);
const rows = () =>
  [...document.querySelectorAll("#educationForm tbody tr")].map((row) =>
    [...row.querySelectorAll("select, input:not(.searchHandlerText)")].map(
      shown,
    ),
  );

async function run(profile: Profile, approves = true) {
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => ({
          snapshotId: request.snapshotId,
          mode: "ADAPTER",
          analysisStatus: "COMPLETE",
          preparationPlans: [],
        }),
        analyzeFields: async (request) => samsungAnalysis(request),
      }}
    />,
  );
  if (approves)
    fireEvent.click(
      await screen.findByRole("button", { name: /줄 기입하기$/ }),
    );
  await screen.findByText("기입 결과");
}

it("fills the final education, the high school and one row per major", async () => {
  const page = mountSamsungEducation();
  await run(samsungEducationProfile());

  expect(
    ["#education", "#schl", "#grad", "#entym", "#gradym"].map(value),
  ).toEqual(["석사", "합성고(서울)", "졸업", "2012-03", "2015-02"]);
  expect(
    ["masconstnm", "masthesis"].map((n) => value(`[name="${n}"]`)),
  ).toEqual(["합성 연구", "합성 논문"]);
  const university = ["학사", "대한민국(서울)", "합성대", "졸업"];
  const period = ["2015-03", "2019-02"];
  expect(rows()).toEqual([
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

it("adds no row when the applicant already made one", async () => {
  mountSamsungEducation();
  (document.getElementById("education") as HTMLSelectElement).value = "2";
  document.querySelector<HTMLElement>(".degree")!.style.display = "";
  document.getElementById("addEducationBtn")!.click();
  await run(samsungEducationProfile(), false);

  expect(rows()).toEqual([["", "", "", "", "", "", "", "", ""]]);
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
  await run(profile);

  expect(rows()).toHaveLength(2);
  expect(rows()[0][5]).toBe("경영학");
  expect(screen.getByText(/주전공만 넣었어요/)).toBeVisible();
});

it("leaves out an entry whose degree is not one the site offers", async () => {
  mountSamsungEducation();
  const profile = samsungEducationProfile();
  profile.education[2].values.degreeLevel = "석박사통합";
  await run(profile);

  expect(rows()).toHaveLength(2);
  expect(screen.getByText(/하나로 정할 수 없어 넣지 않았어요/)).toBeVisible();
});
