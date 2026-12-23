import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  activityShapes,
  entries,
  mountApplication,
  pageShapes,
  type CareerlinkPage,
  type PageOptions,
  type PageShape,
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

function start(
  options: PageOptions = {},
  stored: Profile = profile(),
  shape: PageShape = { LCNS_INFO, CARR_INFO },
  prepare: (page: CareerlinkPage) => void = () => undefined,
) {
  const page = mountApplication(shape, options);
  prepare(page);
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

const waiting = () =>
  screen.queryByRole("status", { name: "이어서 채울 항목" });

it("shows what is left and the empty required field, then opens the next entry after the user saves", async () => {
  const { page } = start(
    { personal: ["koreanName"] },
    {
      ...profile(),
      careers: [
        entries.career({ department: "" }),
        entries.career({ companyName: "다음회사", department: "" }),
      ],
    },
  );
  fireEvent.click(await appears(() => button("4줄 기입하기")));
  await appears(waiting);

  expect(waiting()).toHaveTextContent("막힌 항목 2개 남음");
  expect(waiting()).toHaveTextContent("빈 필수 칸: 근무부서");
  expect(screen.getByRole("tab", { name: "확인 필요 2개" })).toBeVisible();
  expect(screen.getByRole("tab", { name: "입력 완료 2개" })).toBeVisible();

  page.userFills("department", "직접");
  page.userSaves();
  await appears(() => screen.queryByText("막힌 항목 1개 남음"));
  expect(page.dialog()).not.toBeNull();
  expect(screen.getByRole("tab", { name: "입력 완료 3개" })).toBeVisible();

  page.userCloses();
  await appears(() => (waiting() ? null : page));
  expect(screen.getByRole("tab", { name: "확인 필요 1개" })).toBeVisible();
  expect(screen.getByRole("region", { name: "경력사항" })).toHaveTextContent(
    "다음회사",
  );
});

it("opens nothing more when the panel closes while the user fills a blocked entry", async () => {
  const { page, unmount } = start({ personal: ["koreanName"] });
  fireEvent.click(await appears(() => button("4줄 기입하기")));
  await appears(waiting);
  const { add } = page.counts;
  unmount();
  page.userCloses();
  await vi.advanceTimersByTimeAsync(30_000);

  expect(page.counts.add).toBe(add);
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
  // 기본정보 6칸과 병역 하위 1칸, 저장한 자격 2줄과 경력 1줄. 열어 둔 경력.
  expect(screen.getByRole("tab", { name: "입력 완료 10개" })).toBeVisible();
  // 열어 둔 경력, 프로필에 없는 병역 하위 5칸과 주소 2칸.
  expect(screen.getByRole("tab", { name: "확인 필요 8개" })).toBeVisible();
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

const { EXPC_INFO, LANG_USE_INFO } = activityShapes;

it("keeps the panel and opens the next entry after a language-use row was saved", async () => {
  const { page } = start(
    { personal: ["koreanName"] },
    {
      ...careerlinkProfile(),
      languages: [entries.languageSkill()],
      projects: [entries.project()],
    },
    { LANG_USE_INFO, EXPC_INFO },
  );
  fireEvent.click(await appears(() => button("2줄 기입하기")));
  await appears(waiting);
  page.userFills("writing", "3");
  page.userFills("reading", "3");
  page.userSaves();
  await appears(() => screen.queryByText("막힌 항목 1개 남음"));

  expect(page.rows("LANG_USE_INFO")).toHaveLength(1);
  expect(page.dialog()).toHaveTextContent("활동구분");
});

it("shows the result on a page that already has a language-use row", async () => {
  const { page } = start(
    { personal: ["koreanName"] },
    careerlinkProfile(),
    { LANG_USE_INFO },
    (page) => page.userAddsRow("LANG_USE_INFO", { language: "영어" }),
  );
  await appears(result);

  expect(page.rows("LANG_USE_INFO")).toHaveLength(1);
  expect(screen.getByRole("tab", { name: "확인 필요 0개" })).toBeVisible();
});

it("stops reading the page once the result is gone", async () => {
  const { unmount } = start({ personal: ["entryPath"] }, careerlinkProfile());
  await appears(result);
  const settle = () =>
    act(async () => void (await vi.advanceTimersByTimeAsync(1000)));
  /** 고친 일이 새로 잡은 예약 수. 남은 예약은 먼저 끝낸다. */
  const scheduledBy = async (edit: () => void) => {
    await settle();
    const before = vi.getTimerCount();
    edit();
    await Promise.resolve();
    return vi.getTimerCount() - before;
  };
  const typed = () =>
    document.body.dispatchEvent(new Event("input", { bubbles: true }));
  const redrawn = () =>
    document.getElementById("root")!.append(document.createElement("i"));

  expect(await scheduledBy(typed)).toBe(1);
  expect(await scheduledBy(redrawn)).toBe(1);
  await settle();
  unmount();
  expect(await scheduledBy(typed)).toBe(0);
  expect(await scheduledBy(redrawn)).toBe(0);
});
