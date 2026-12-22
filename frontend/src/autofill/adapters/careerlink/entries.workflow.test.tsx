import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  entries,
  mountApplication,
  pageShapes,
  type PageOptions,
} from "./application.test-fixtures";
import {
  careerlinkAnalysis,
  careerlinkProfile,
} from "./careerlink.test-fixtures";

beforeEach(() => void vi.useFakeTimers());
afterEach(() => {
  vi.useRealTimers();
  resetHplacePage();
});

/** 화면과 확장의 대기를 가짜 시계로 넘기며 요소가 나타나기를 기다린다. */
async function appears<T>(find: () => T | null): Promise<T> {
  for (let step = 0; step < 4000; step++) {
    const found = find();
    if (found) return found;
    await act(async () => void (await vi.advanceTimersByTimeAsync(25)));
  }
  throw new Error("화면에 나타나지 않았습니다");
}
const button = (name: string) => screen.queryByRole("button", { name });
const result = () => screen.queryByText("기입 결과");

const profile = (): Profile => ({
  ...careerlinkProfile(),
  certifications: [
    entries.certificate(),
    entries.certificate({ name: "모의기사" }),
  ],
  careers: [
    entries.career({ department: "" }),
    entries.career({ companyName: "다음회사" }),
  ],
});
const { LCNS_INFO, CARR_INFO } = pageShapes.datesFirst;

function start(options: PageOptions = {}, stored: Profile = profile()) {
  const page = mountApplication({ LCNS_INFO, CARR_INFO }, options);
  const load = vi.fn(async () => stored);
  const view = render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load }}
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
  return { page, load, ...view };
}

it.each([
  ["after writing the basic fields", ["englishName", "gender"]],
  ["when no basic field can be written", ["koreanName"]],
] as [string, NonNullable<PageOptions["personal"]>][])(
  "asks for the rows of each section before opening a dialog %s",
  async (_case, personal) => {
    const { page } = start({ personal });
    const approve = await appears(() => button("4줄 기입하기"));

    const plan = screen.getByRole("list", { name: "추가할 줄" });
    expect(
      within(plan)
        .getAllByRole("listitem")
        .map((row) => row.textContent),
    ).toEqual(["추가 자격사항2줄", "경력사항2줄"]);
    expect(result()).toBeNull();
    expect(page.counts.add).toBe(0);

    fireEvent.click(approve);
    await appears(result);
    expect(page.rows("LCNS_INFO")).toHaveLength(2);
    expect(page.forbiddenClicks()).toBe(0);
  },
);

it("lists the open entry and the entries left in 확인 필요 and counts the saved rows", async () => {
  start({ personal: ["koreanName"] });
  fireEvent.click(await appears(() => button("4줄 기입하기")));
  await appears(result);

  expect(screen.getByRole("tab", { name: "확인 필요 2개" })).toBeVisible();
  expect(screen.getByRole("tab", { name: "입력 완료 2개" })).toBeVisible();
  const issues = screen.getByRole("region", { name: "경력사항" });
  expect(issues).toHaveTextContent("모의회사");
  expect(issues).toHaveTextContent("빈 필수 칸: 근무부서");
  expect(issues).toHaveTextContent("다음회사");
});

it("keeps the written basic fields under 입력 완료 while a dialog stays open", async () => {
  const stored = profile();
  stored.military = { militaryStatus: "군필", militaryRank: "병장" };
  const options: PageOptions = {
    personal: [
      "englishName",
      "hanjaName",
      "birthDate",
      "gender",
      "militaryDetails",
      "address",
    ],
  };
  const { page } = start(options, stored);
  fireEvent.click(await appears(() => button("4줄 기입하기")));
  await appears(result);

  expect(page.dialog()).not.toBeNull();
  // 기본정보 6칸과 병역 하위 1칸, 저장한 자격 2줄. 열어 둔 경력과 남은 경력.
  expect(screen.getByRole("tab", { name: "입력 완료 9개" })).toBeVisible();
  expect(screen.getByRole("tab", { name: "확인 필요 2개" })).toBeVisible();
});

it("adds no row when the user declines", async () => {
  const { page } = start({ personal: ["koreanName"] });
  fireEvent.click(await appears(() => button("줄 추가하지 않기")));
  await appears(result);

  expect(page.counts.add).toBe(0);
});

it("opens no dialog when the profile changed after the approval screen", async () => {
  const { page, load } = start({ personal: ["koreanName"] });
  const approve = await appears(() => button("4줄 기입하기"));
  load.mockResolvedValue({ ...profile(), careers: [] });
  fireEvent.click(approve);
  await appears(() => screen.queryByText("자동 기입을 멈췄어요"));

  expect(page.counts.add).toBe(0);
});

it("stops before the next entry when the panel closes", async () => {
  const { page, unmount } = start({ personal: ["koreanName"] });
  fireEvent.click(await appears(() => button("4줄 기입하기")));
  await appears(() => (page.rows("LCNS_INFO").length === 1 ? page : null));
  unmount();
  await vi.advanceTimersByTimeAsync(30_000);

  expect(page.counts.add).toBe(1);
  expect(page.rows("LCNS_INFO")).toHaveLength(1);
});
