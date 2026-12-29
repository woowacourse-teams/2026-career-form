import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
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
  const view = render(
    <InPageProfilePanel
      pageDocument={document}
      repository={createRepository()}
      apiClient={apiClient}
      controller={controller}
      closePanel={closePanel}
      openOptions={() => {}}
      logoUrl="/logo.png"
      track={track}
    />,
  );
  return { apiClient, controller, closePanel, view, track };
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
  expect(
    screen.getByText("방금 결과는 이 패널을 닫으면 사라져요."),
  ).toBeVisible();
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
