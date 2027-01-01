import { screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  mountSamsungCareer,
  samsungCareerProfile,
} from "./samsung.test-fixtures";
import { rows, runSamsung, value } from "./samsung.test-run";

afterEach(resetHplacePage);

const military = () =>
  [
    "#militaryDropdown",
    "#etscdDeropdown",
    "#milcdDropdown",
    "#rankcdDropdown",
    "#milstartdt",
    "#milenddt",
    "#milreason",
  ].map(value);
const careers = () => rows("#careersForm");

it("fills the military service and one row per career", async () => {
  const page = mountSamsungCareer();
  await runSamsung(samsungCareerProfile());

  expect(military()).toEqual([
    "복무완료/복무중",
    "만기제대",
    "해병",
    "병장",
    "2018-03-05",
    "2019-10-04",
    "",
  ]);
  expect(careers()).toEqual([
    [
      "(주)합성전자",
      "아니요",
      "2020-01",
      "2021-02",
      "",
      "합성팀",
      "",
      "합성 업무",
    ],
  ]);
  // 주요활동사항, 소재지, 직무
  expect(screen.getByLabelText("확인 필요 3개")).toBeVisible();
  expect(page.forbiddenClicks()).toBe(0);
});

it("types a company the site does not list and keeps the end date the site sets", async () => {
  mountSamsungCareer();
  const profile = samsungCareerProfile();
  Object.assign(profile.military, {
    militaryStatus: "military-status:serving",
    dischargeType: "",
  });
  Object.assign(profile.careers[0].values, {
    companyName: "없는회사",
    employmentStatus: "재직중",
    endDate: "",
    responsibilities: "가".repeat(21),
  });
  await runSamsung(profile);

  expect(value("#etscdDeropdown")).toBe("군복무중");
  expect(careers()).toEqual([
    ["[기타]없는회사", "예", "2020-01", "2027-01", "", "합성팀", "", ""],
  ]);
  expect(screen.getByLabelText("확인 필요 4개")).toBeVisible();
});

it("chooses no company when two share the name", async () => {
  mountSamsungCareer();
  const profile = samsungCareerProfile();
  profile.careers[0].values.companyName = "겹침상사";
  await runSamsung(profile);

  expect(careers()[0][0]).toBe("");
  expect(screen.getByText("근무처 (1)")).toBeVisible();
});

it("fills only the reason of an exempted person", async () => {
  mountSamsungCareer();
  const profile = samsungCareerProfile();
  profile.military = {
    militaryStatus: "military-status:exempt",
    exemptionReason: "합성 사유",
  };
  profile.careers = [];
  await runSamsung(profile, false);

  expect(military()).toEqual(["면제", "", "", "", "", "", "합성 사유"]);
});

it("changes neither a chosen military status nor a row the applicant made", async () => {
  mountSamsungCareer();
  (document.getElementById("militaryDropdown") as HTMLSelectElement).value =
    "2";
  document.getElementById("addCareersBtn")!.click();
  await runSamsung(samsungCareerProfile(), false);

  expect(value("#militaryDropdown")).toBe("미필");
  expect(careers()).toEqual([["", "", "", "", "", "", "", ""]]);
  expect(screen.getByText(/이미 줄이 있어 추가하지 않았어요/)).toBeVisible();
});
