import { render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Profile } from "../../../profile/model";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { checkMilitaryConfirmation } from "./confirmation";
import {
  careerlinkAnalysis,
  careerlinkProfile,
  confirmation,
  militaryStatement,
  mountPersonal,
} from "./careerlink.test-fixtures";

afterEach(resetHplacePage);

const boxes = () => [
  ...document.querySelectorAll<HTMLInputElement>(
    '#center-QITM input[type="checkbox"]',
  ),
];
const checked = () => boxes().map((box) => box.checked);
const pendingBlock = () =>
  screen.queryByRole("button", { name: "병역사항 필드로 이동" });

function applicant(gender: string, militaryStatus: string): Profile {
  const profile = careerlinkProfile();
  profile.personal.gender = gender;
  profile.military = { militaryStatus };
  return profile;
}

/** 화면을 띄우고 끝까지 실행한다. 확인 칸을 누른 횟수를 돌려준다. */
async function run(profile: Profile, prepare: () => void = () => undefined) {
  const page = mountPersonal(["englishName", "militaryConfirmation"]);
  prepare();
  let clicks = 0;
  for (const box of boxes()) box.addEventListener("click", () => clicks++);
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
        analyzeFields: async (request) => careerlinkAnalysis(request),
      }}
    />,
  );
  await screen.findByText("기입 결과");
  expect(page.forbiddenClicks()).toBe(0);
  return clicks;
}

describe("병역 확인 체크", () => {
  it.each([
    ["여성", ""],
    ["여", "비대상"],
    ["남성", "military-status:served"],
    ["남성", "군필"],
    ["남성", "만기전역"],
    ["남성", "military-status:exempt"],
    ["남성", "면제"],
  ])(
    "checks it once for gender '%s' and status '%s'",
    async (gender, status) => {
      expect(await run(applicant(gender, status))).toBe(1);

      expect(checked()).toEqual([true]);
      // 영문 이름과 확인 체크.
      expect(screen.getByRole("tab", { name: "입력 완료 2개" })).toBeVisible();
      expect(screen.getByRole("tab", { name: "확인 필요 0개" })).toBeVisible();
      expect(
        document.getElementById(
          screen
            .getByRole("tab", { name: "입력 완료 2개" })
            .getAttribute("aria-controls")!,
        ),
      ).toHaveTextContent("병역사항");
    },
  );

  it.each([
    ["남성", "military-status:not-served"],
    ["남성", "미필"],
    ["남성", "military-status:serving"],
    ["남성", "복무중"],
    ["남성", "military-status:not-applicable"],
    ["남성", "비대상"],
    ["남성", ""],
    ["", ""],
    ["논바이너리", "알 수 없는 표기"],
  ])("leaves it for gender '%s' and status '%s'", async (gender, status) => {
    expect(await run(applicant(gender, status))).toBe(0);

    expect(checked()).toEqual([false]);
    expect(pendingBlock()).not.toBeNull();
  });

  it.each([
    "면제 여부와 관계없이 여성 지원자는 별도 동의가 필요합니다",
    "병역필 또는 면제 여부와 관계없이 여성 지원자는 개인정보 수집 동의에 체크해 주세요.",
    `${militaryStatement} 허위 기재 시 합격 취소에 동의합니다.`,
    "개인정보 수집에 동의하면 체크해 주세요.",
  ])("never presses another statement: %s", async (statement) => {
    const clicks = await run(applicant("여성", "면제"), () => {
      document.querySelector("#center-QITM")!.outerHTML =
        confirmation(statement);
    });

    expect(clicks).toBe(0);
    expect(checked()).toEqual([false]);
    expect(pendingBlock()).not.toBeNull();
  });

  it("presses nothing in a block with two checkboxes", async () => {
    const clicks = await run(applicant("여성", ""), () => {
      document.querySelector("#center-QITM")!.outerHTML = confirmation(
        militaryStatement,
        "합성 문구",
      );
    });

    expect(clicks).toBe(0);
    expect(checked()).toEqual([false, false]);
  });

  it("presses nothing when the profile changed right before the click", async () => {
    mountPersonal(["militaryConfirmation"]);

    expect(
      await checkMilitaryConfirmation(
        document,
        applicant("여성", ""),
        async () => applicant("남성", "미필"),
        new AbortController().signal,
      ),
    ).toBeUndefined();
    expect(checked()).toEqual([false]);
  });

  it("leaves a box the applicant already checked", async () => {
    const clicks = await run(applicant("여성", ""), () => {
      boxes()[0].checked = true;
    });

    expect(clicks).toBe(0);
    expect(checked()).toEqual([true]);
    expect(pendingBlock()).toBeNull();
  });

  it("presses it once and reports it when the page does not keep the check", async () => {
    const clicks = await run(applicant("여성", ""), () => {
      boxes()[0].addEventListener("click", (event) => event.preventDefault());
    });

    expect(clicks).toBe(1);
    expect(checked()).toEqual([false]);
    expect(pendingBlock()).not.toBeNull();
  });
});
