import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

import {
  createApiClient,
  createRepository,
} from "../autofill-demo/AutofillOverlay.test-fixtures";
import { InPageProfilePanel } from "./InPageProfilePanel";
import { createProfilePanelController } from "./profile-panel-controller";

const MARK = "[data-career-form-unfilled-highlight]";

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  document.body.replaceChildren();
});

function setup(pageValue = "existing@example.test") {
  // A saved email that differs from the page's stays to check; an empty
  // field is written and lands under 입력 완료.
  document.body.innerHTML = `<form><section><h3>지원 정보</h3>
    <label>이메일<input name="email" value="${pageValue}"></label>
  </section></form>`;
  vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(
    function (this: HTMLElement) {
      return this.tagName === "INPUT"
        ? new DOMRect(40, 100, 300, 30)
        : new DOMRect(0, 0, 0, 0);
    },
  );
  const apiClient = createApiClient();
  const controller = createProfilePanelController();
  const closePanel = vi.fn();
  const track = vi.fn();
  const repository = createRepository();
  const panel = (
    <InPageProfilePanel
      pageDocument={document}
      repository={repository}
      apiClient={apiClient}
      controller={controller}
      closePanel={closePanel}
      openOptions={() => {}}
      logoUrl="/logo.png"
      track={track}
    />
  );
  const view = render(panel);
  return { apiClient, controller, closePanel, view, track, repository, panel };
}
const result = () =>
  screen.findByRole("tab", { name: /확인 필요/ }, { timeout: 5_000 });
const start = (name = "자동 기입") =>
  fireEvent.click(screen.getByRole("button", { name }));
// The result has no 돌아가기 of its own; the panel's title row goes back.
const back = () =>
  fireEvent.click(screen.getByRole("button", { name: "수동 복사로 돌아가기" }));

it("돌아간 뒤 방금 결과를 분석 없이 다시 보이고 페이지 표시도 되돌린다", async () => {
  const { apiClient } = setup();
  expect(
    screen.queryByRole("button", { name: "방금 결과 다시 보기" }),
  ).toBeNull();
  start();
  await result();
  await waitFor(() => expect(document.querySelectorAll(MARK)).toHaveLength(1));
  expect(apiClient.analyzeFields).toHaveBeenCalledTimes(1);
  // In the panel the result keeps one action: the title row already goes back.
  expect(screen.queryByRole("button", { name: "돌아가기" })).toBeNull();

  back();
  const resume = await screen.findByRole("button", {
    name: "방금 결과 다시 보기",
  });
  // The kept result is a card carrying its counts, apart from the run button.
  expect(resume).toHaveAccessibleDescription(/입력 완료 \d+ · 확인 필요 \d+/);
  expect(screen.getByRole("button", { name: "다시 자동 기입" })).toBeVisible();
  // Focus returns to the first of the two, the way back to the result.
  expect(resume).toHaveFocus();
  expect(screen.getByText("결과는 이 패널을 닫으면 사라져요")).toBeVisible();
  // Out of view, the result leaves no mark on the page.
  await waitFor(() => expect(document.querySelectorAll(MARK)).toHaveLength(0));
  expect(screen.queryByRole("tab", { name: /확인 필요/ })).toBeNull();

  fireEvent.click(resume);
  expect(await result()).toBeVisible();
  await waitFor(() => expect(document.querySelectorAll(MARK)).toHaveLength(1));
  expect(apiClient.analyzeFields).toHaveBeenCalledTimes(1);
  expect(
    screen.queryByRole("button", { name: "방금 결과 다시 보기" }),
  ).toBeNull();
});

it("다시 자동 기입은 결과를 버리고 처음부터 분석한다", async () => {
  const { apiClient, controller } = setup();
  start();
  await result();
  back();
  await screen.findByRole("button", { name: "방금 결과 다시 보기" });
  start("다시 자동 기입");
  await waitFor(() => expect(apiClient.analyzeFields).toHaveBeenCalledTimes(2));
  await result();
  expect(controller.getSnapshot()).toMatchObject({ mode: "autofill", run: 2 });
});

it("결과가 나오기 전에 돌아가면 다시 볼 결과를 두지 않는다", async () => {
  const { apiClient, controller } = setup();
  vi.mocked(apiClient.analyzeFields).mockImplementation(
    () => new Promise(() => {}),
  );
  start();
  await waitFor(() => expect(controller.getSnapshot().mode).toBe("autofill"));
  fireEvent.click(
    await screen.findByRole("button", { name: "수동 복사로 돌아가기" }),
  );
  expect(
    await screen.findByRole("button", { name: "자동 기입" }),
  ).toBeVisible();
  expect(
    screen.queryByRole("button", { name: "방금 결과 다시 보기" }),
  ).toBeNull();
  expect(screen.queryByRole("region", { name: "지원서 자동 기입" })).toBeNull();
});

it("패널을 닫으면 결과를 버리고 저장소에 남기지 않는다", async () => {
  const setItem = vi.spyOn(Storage.prototype, "setItem");
  const { controller, closePanel, view } = setup();
  start();
  await result();
  back();
  await screen.findByRole("button", { name: "방금 결과 다시 보기" });
  fireEvent.click(screen.getByRole("button", { name: "닫기" }));
  expect(closePanel).toHaveBeenCalledOnce();
  expect(controller.getSnapshot()).toMatchObject({
    mode: "profile",
    resultReady: false,
  });
  view.unmount();
  expect(document.querySelectorAll(MARK)).toHaveLength(0);
  expect(setItem).not.toHaveBeenCalled();
});

it("다시 보면 나가기 전에 체크한 구역 확인이 그대로다", async () => {
  setup("");
  start();
  await result();
  fireEvent.click(screen.getByRole("tab", { name: /입력 완료/ }));
  const box = () => screen.getByRole("checkbox", { name: /확인했어요$/ });
  fireEvent.click(box());
  expect(box()).toBeChecked();
  back();
  fireEvent.click(
    await screen.findByRole("button", { name: "방금 결과 다시 보기" }),
  );
  await result();
  expect(box()).toBeChecked();
  expect(screen.getByText("1 / 1개 구역 확인")).toBeVisible();
});

it("결과 화면의 다시 자동 기입도 처음부터 새로 실행한다", async () => {
  const { apiClient, controller, track } = setup();
  start();
  await result();
  start("다시 자동 기입");
  expect(
    track.mock.calls.filter(([event]) => event === "autofill_start_clicked"),
  ).toHaveLength(2);
  await waitFor(() => expect(apiClient.analyzeFields).toHaveBeenCalledTimes(2));
  await result();
  expect(controller.getSnapshot()).toMatchObject({
    mode: "autofill",
    run: 2,
    resultReady: true,
  });
});

it("결과가 없을 때 자동 기입 버튼 아래에 하는 일을 한 줄로 알린다", () => {
  setup();
  expect(
    screen.getByText("이 페이지의 입력칸을 내 프로필 값으로 채워요."),
  ).toBeVisible();
});

it("패널에서는 접힌 구역 아래에 입력한 항목을 나열한다", async () => {
  setup("");
  start();
  await result();
  fireEvent.click(screen.getByRole("tab", { name: /입력 완료/ }));
  const toggle = await screen.findByRole("button", { name: /요약 펼치기$/ });
  expect(toggle).toHaveAttribute("data-detail", "true");
  fireEvent.click(toggle);
  expect(screen.getByRole("list", { name: /입력 항목$/ })).toBeVisible();
});

const cards = () =>
  within(screen.getByRole("list", { name: "기입 결과" })).getAllByRole(
    "button",
  );
/** Runs autofill to its result and returns to the first screen. */
async function runAndGoBack(first: boolean) {
  start(first ? "자동 기입" : "다시 자동 기입");
  await result();
  back();
  await screen.findByRole("list", { name: "기입 결과" });
}

/**
 * After a first run that filled the empty field, a second run finds nothing
 * to enter or check: it is not kept, so the first run is the only card and,
 * its screen gone, opens as a record.
 */
function earlierCard() {
  expect(cards()).toHaveLength(1);
  expect(cards()[0]).toHaveAccessibleName(/^\d{2}:\d{2} 결과 다시 보기$/);
  return cards()[0]!;
}

it("자동 기입할 때마다 결과 카드가 최신순으로 쌓인다", async () => {
  const { apiClient } = setup();
  await runAndGoBack(true);
  await runAndGoBack(false);
  expect(apiClient.analyzeFields).toHaveBeenCalledTimes(2);
  const [latest, earlier] = cards();
  expect(cards()).toHaveLength(2);
  expect(latest).toHaveAccessibleName("방금 결과 다시 보기");
  expect(earlier).toHaveAccessibleName(/^\d{2}:\d{2} 결과 다시 보기$/);
  expect(earlier).toHaveAccessibleDescription(/입력 완료 \d+ · 확인 필요 \d+/);
  expect(screen.getByText("결과는 이 패널을 닫으면 사라져요")).toBeVisible();

  // The latest opens its result screen as it was, without a new analysis.
  fireEvent.click(latest!);
  expect(await result()).toBeVisible();
  expect(apiClient.analyzeFields).toHaveBeenCalledTimes(2);
});

it("결과 카드는 다섯 개까지만 남긴다", async () => {
  const { controller } = setup();
  await runAndGoBack(true);
  for (let index = 0; index < 5; index++) await runAndGoBack(false);
  expect(cards()).toHaveLength(5);
  expect(controller.getSnapshot().results.map(({ run }) => run)).toEqual([
    6, 5, 4, 3, 2,
  ]);
}, 20_000);

it("앞선 결과는 체크 없는 기록으로 열리고 줄을 누르면 그 칸으로 간다", async () => {
  const { apiClient } = setup("");
  await runAndGoBack(true);
  await runAndGoBack(false);
  fireEvent.click(earlierCard());
  const record = within(
    await screen.findByRole("region", { name: "지난 기입 결과" }),
  );
  expect(record.getByRole("heading", { level: 2 })).toHaveTextContent(
    /^\d{2}:\d{2} 결과$/,
  );
  // It reads like the result screen: the two counts, then the sections.
  expect(record.getByRole("tab", { name: "입력 완료 1개" })).toHaveAttribute(
    "aria-selected",
    "true",
  );
  expect(record.getByRole("tab", { name: "확인 필요 0개" })).toBeVisible();
  expect(record.queryByRole("checkbox")).toBeNull();
  // The opening card is gone, so the record holds the focus and the title.
  expect(screen.getByRole("region", { name: "지난 기입 결과" })).toHaveFocus();
  expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent(
    "기입 결과",
  );
  expect(apiClient.analyzeFields).toHaveBeenCalledTimes(2);

  const input = document.querySelector<HTMLInputElement>("input")!;
  const value = input.value;
  fireEvent.click(record.getByRole("button", { name: /요약 펼치기$/ }));
  const row = record.getByRole("button", { name: /칸 보기$/ });
  fireEvent.click(row);
  expect(input.style.getPropertyValue("outline")).not.toBe("");
  expect(input.value).toBe(value);
  expect(row).toBeEnabled();

  // Back on the first screen the record leaves no mark on the page.
  back();
  await screen.findByRole("list", { name: "기입 결과" });
  expect(cards()[0]).toHaveFocus();
  expect(input.style.getPropertyValue("outline")).toBe("");
});

it("기록의 칸이 페이지에서 사라졌으면 줄을 끄고 안내한다", async () => {
  setup("");
  await runAndGoBack(true);
  await runAndGoBack(false);
  fireEvent.click(earlierCard());
  const record = within(
    await screen.findByRole("region", { name: "지난 기입 결과" }),
  );
  document.querySelector("input")!.remove();
  fireEvent.click(record.getByRole("button", { name: /요약 펼치기$/ }));
  const row = record.getByRole("button", { name: /칸 보기$/ });
  fireEvent.click(row);
  expect(row).toBeDisabled();
  expect(record.getByRole("status")).toHaveTextContent(
    "이 구역으로 이동할 수 없어요",
  );
});

it("새 실행이 결과 없이 끝나면 앞선 결과는 기록 카드로 남는다", async () => {
  const { apiClient } = setup();
  await runAndGoBack(true);
  vi.mocked(apiClient.analyzeFields).mockRejectedValue(new Error("down"));
  start("다시 자동 기입");
  await waitFor(() => expect(apiClient.analyzeFields).toHaveBeenCalledTimes(2));
  fireEvent.click(
    await screen.findByRole("button", { name: "수동 복사로 돌아가기" }),
  );
  await screen.findByRole("list", { name: "기입 결과" });
  expect(cards()).toHaveLength(1);
  expect(cards()[0]).toHaveAccessibleName(/^\d{2}:\d{2} 결과 다시 보기$/);
  fireEvent.click(cards()[0]!);
  expect(
    await screen.findByRole("region", { name: "지난 기입 결과" }),
  ).toBeVisible();
});

it("결과를 여러 번 쌓아도 저장소와 추적 이벤트에 남기지 않는다", async () => {
  const setItem = vi.spyOn(Storage.prototype, "setItem");
  const { controller, track, view, repository, panel } = setup("");
  await runAndGoBack(true);
  await runAndGoBack(false);
  fireEvent.click(earlierCard());
  await screen.findByRole("region", { name: "지난 기입 결과" });
  const kept = JSON.stringify(
    controller
      .getSnapshot()
      .results.flatMap(({ record }) =>
        record.sections.flatMap(({ rows }) =>
          rows.flatMap(({ values }) => values),
        ),
      ),
  );
  expect(JSON.parse(kept).length).toBeGreaterThan(0);
  for (const value of JSON.parse(kept) as string[])
    expect(JSON.stringify(track.mock.calls)).not.toContain(value);
  // Names of what was entered stay out of analytics too.
  const names = controller
    .getSnapshot()
    .results.flatMap(({ record }) =>
      record.sections.flatMap(({ rows }) => rows.map(({ label }) => label)),
    );
  for (const name of names)
    expect(JSON.stringify(track.mock.calls)).not.toContain(name);
  expect(setItem).not.toHaveBeenCalled();
  expect(repository.save).not.toHaveBeenCalled();
  expect(repository.saveLayout).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole("button", { name: "닫기" }));
  expect(controller.getSnapshot().results).toEqual([]);
  // Opened again, the panel shows no card.
  view.unmount();
  const reopened = render(panel);
  expect(screen.queryByRole("list", { name: "기입 결과" })).toBeNull();
  expect(
    await screen.findByRole("button", { name: "자동 기입" }),
  ).toBeVisible();
  reopened.unmount();
  expect(setItem).not.toHaveBeenCalled();
  expect(repository.save).not.toHaveBeenCalled();
});
