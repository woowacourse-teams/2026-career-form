import { createRef } from "react";
import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { expect, it, vi } from "vitest";
import type { PushStateView } from "../../../src/job-postings/push-messages";
import { AlertsGuideStep, GUIDE_INTERVAL_MS } from "./AlertsGuideStep";
import { createPushClient, registeredState } from "./test-support";

function renderStep(state: PushStateView = registeredState) {
  const client = createPushClient(state);
  const track = vi.fn();
  const onBack = vi.fn();
  const onNext = vi.fn();
  render(
    <AlertsGuideStep
      client={client}
      track={track}
      heading={createRef<HTMLHeadingElement>()}
      onBack={onBack}
      onNext={onNext}
    />,
  );
  return { client, track, onBack, onNext };
}
const testButton = () =>
  screen.findByRole("button", { name: "테스트 알림 보내기" });
const title = () => screen.getByRole("heading", { level: 1 });
const guide = () => screen.getByRole("list", { name: "알림 안내 단계" });
const item = (name: RegExp) => within(guide()).getByRole("button", { name });

it("새 공고 알림 안내로 시작하고 세 단계를 옆에 보인다", () => {
  renderStep();
  expect(title()).toHaveTextContent("새 공고가 뜨면 알려드려요");
  expect(
    within(guide())
      .getAllByRole("button")
      .map((button) => button.textContent),
  ).toEqual(["01새 공고 알림", "02마감 알림", "03지원 완료"]);
  expect(item(/새 공고 알림/)).toHaveAttribute("aria-current", "step");
});

it("안내와 그림이 실제 알림과 버튼 이름을 쓴다", () => {
  renderStep();
  // Step 1 pictures a new-posting notification, not a deadline reminder.
  expect(screen.getByText("하늘상사 · 백엔드 개발자")).toBeInTheDocument();
  expect(screen.getByText(/^접수 /)).toBeInTheDocument();
  expect(screen.queryByText(/지금 바로 지원하기/)).toBeNull();
  fireEvent.click(item(/마감 알림/));
  expect(
    screen.getByText(/새 공고 목록의 ‘저장’이나 알림의 ‘마감 알림 저장’/),
  ).toBeInTheDocument();
  expect(screen.getByText("✓ 저장됨")).toBeInTheDocument();
  fireEvent.click(item(/지원 완료/));
  expect(
    screen.getByText(
      /‘지원 완료’를 누르면 남은 알림이 취소되고 지원 완료 탭으로/,
    ),
  ).toBeInTheDocument();
  expect(screen.queryByText(/지원 완료로 표시/)).toBeNull();
});

it("옆의 번호나 글을 누르면 그 단계로 바로 이동한다", () => {
  renderStep();
  fireEvent.click(item(/지원 완료/));
  expect(title()).toHaveTextContent("지원을 마치면 알림이 멈춰요");
  expect(item(/지원 완료/)).toHaveAttribute("aria-current", "step");
  expect(item(/새 공고 알림/)).not.toHaveAttribute("aria-current");
  expect(
    screen.getByText("지원을 마쳤어요", { exact: false }),
  ).toBeInTheDocument();
  fireEvent.click(item(/마감 알림/));
  expect(title()).toHaveTextContent("마감 전에 다시 알려드려요");
});

it("다음은 바로 다음 온보딩 단계로, 이전은 앞 단계로 간다", () => {
  const { onBack, onNext } = renderStep();
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  expect(onNext).toHaveBeenCalledTimes(1);
  expect(title()).toHaveTextContent("새 공고가 뜨면 알려드려요");
  fireEvent.click(screen.getByRole("button", { name: "이전" }));
  expect(onBack).toHaveBeenCalledTimes(1);
});

it("시간이 지나면 다음 안내로 넘어가고 끝에서 처음으로 돌아온다", () => {
  vi.useFakeTimers();
  try {
    renderStep();
    const turn = () =>
      act(() => void vi.advanceTimersByTime(GUIDE_INTERVAL_MS));
    turn();
    expect(title()).toHaveTextContent("마감 전에 다시 알려드려요");
    turn();
    expect(title()).toHaveTextContent("지원을 마치면 알림이 멈춰요");
    turn();
    expect(title()).toHaveTextContent("새 공고가 뜨면 알려드려요");
  } finally {
    vi.useRealTimers();
  }
});

it("안내를 직접 고르면 그 안내에 머문다", () => {
  vi.useFakeTimers();
  try {
    renderStep();
    fireEvent.click(item(/지원 완료/));
    act(() => void vi.advanceTimersByTime(GUIDE_INTERVAL_MS * 3));
    expect(title()).toHaveTextContent("지원을 마치면 알림이 멈춰요");
  } finally {
    vi.useRealTimers();
  }
});

it("키보드로 단계 안에 들어오면 저절로 넘어가지 않는다", () => {
  vi.useFakeTimers();
  try {
    renderStep();
    fireEvent.focus(screen.getByRole("button", { name: "다음" }));
    act(() => void vi.advanceTimersByTime(GUIDE_INTERVAL_MS * 2));
    expect(title()).toHaveTextContent("새 공고가 뜨면 알려드려요");
  } finally {
    vi.useRealTimers();
  }
});

it("포인터를 안내 위에 두는 동안 멈추고 떼면 다시 넘어간다", () => {
  vi.useFakeTimers();
  try {
    renderStep();
    const area = guide().parentElement!;
    fireEvent.mouseEnter(area);
    act(() => void vi.advanceTimersByTime(GUIDE_INTERVAL_MS * 2));
    expect(title()).toHaveTextContent("새 공고가 뜨면 알려드려요");
    fireEvent.mouseLeave(area);
    act(() => void vi.advanceTimersByTime(GUIDE_INTERVAL_MS));
    expect(title()).toHaveTextContent("마감 전에 다시 알려드려요");
  } finally {
    vi.useRealTimers();
  }
});

it("움직임 줄이기 설정이면 저절로 넘어가지 않는다", () => {
  vi.stubGlobal("matchMedia", (query: string) => ({
    matches: query.includes("prefers-reduced-motion"),
    media: query,
    addEventListener: () => {},
    removeEventListener: () => {},
  }));
  vi.useFakeTimers();
  try {
    renderStep();
    act(() => void vi.advanceTimersByTime(GUIDE_INTERVAL_MS * 2));
    expect(title()).toHaveTextContent("새 공고가 뜨면 알려드려요");
  } finally {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  }
});

it("테스트 알림을 보내고 보였는지 응답을 기록한다", async () => {
  const { client, track } = renderStep();
  expect(
    screen.getByText(
      "테스트 알림은 이 컴퓨터 화면 구석에 Chrome 알림으로 떠요.",
    ),
  ).toBeVisible();
  await waitFor(async () => expect(await testButton()).toBeEnabled());
  fireEvent.click(await testButton());
  await waitFor(() => expect(client.test).toHaveBeenCalledTimes(1));
  expect(track).toHaveBeenCalledWith("notification_test_sent", {
    surface: "extension_onboarding",
  });
  fireEvent.click(await screen.findByRole("button", { name: "보였어요" }));
  await waitFor(() =>
    expect(client.record).toHaveBeenCalledWith("seen", "test"),
  );
  expect(track).toHaveBeenCalledWith("notification_visibility_answered", {
    surface: "extension_onboarding",
    answer: "seen",
  });
  expect(await screen.findByText("알림 표시가 확인됐어요.")).toBeVisible();
});

it("알림이 안 보였다고 답하면 확인할 설정과 다시 테스트를 보인다", async () => {
  renderStep();
  await waitFor(async () => expect(await testButton()).toBeEnabled());
  fireEvent.click(await testButton());
  fireEvent.click(await screen.findByRole("button", { name: "안 보였어요" }));
  expect(await screen.findByText("알림이 보이지 않을 때")).toBeVisible();
  expect(screen.getByRole("button", { name: "다시 테스트" })).toBeVisible();
});

it("알림이 꺼져 있으면 테스트 대신 다시 켜는 곳을 알린다", async () => {
  renderStep({ ...registeredState, enabled: false });
  expect(
    await screen.findByText(
      "알림이 꺼져 있어요. 직무 선택 단계에서 다시 켤 수 있어요.",
    ),
  ).toBeVisible();
  expect(
    screen.queryByRole("button", { name: "테스트 알림 보내기" }),
  ).toBeNull();
});
