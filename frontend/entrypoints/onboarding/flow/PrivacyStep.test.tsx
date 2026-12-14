import { createRef } from "react";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { PrivacyStep } from "./PrivacyStep";
import { PRIVACY_PHASES, PRIVACY_STILL, PrivacyScene } from "./scenes";

const scene = () => screen.getByRole("img");
const chapter = () => scene().getAttribute("data-chapter");

function reduceMotion(matches: boolean) {
  vi.stubGlobal(
    "matchMedia",
    vi.fn().mockImplementation((query: string) => ({
      matches: matches && query.includes("prefers-reduced-motion"),
      media: query,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      addListener: vi.fn(),
      removeListener: vi.fn(),
    })),
  );
}

beforeEach(() => {
  vi.useFakeTimers();
  reduceMotion(false);
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

function renderStep() {
  const onNext = vi.fn();
  render(
    <PrivacyStep heading={createRef<HTMLHeadingElement>()} onNext={onNext} />,
  );
  return { onNext };
}

it("프로필 저장, 자동 기입, 이력서 가져오기 순서로 세 장면을 되풀이한다", () => {
  renderStep();
  expect(chapter()).toBe("0");
  expect(scene()).toHaveAccessibleName(/프로필이 브라우저 안에 있고/);
  expect(scene().querySelector("[data-idle]")).toHaveTextContent(
    "보내는 것 없음",
  );
  act(() => void vi.advanceTimersByTime(PRIVACY_PHASES[0]));
  expect(chapter()).toBe("1");
  expect(scene().querySelector("[data-packet]")).toHaveTextContent(
    "지원서 칸 구조",
  );
  expect(scene().querySelector("[data-kept]")).toHaveTextContent(
    "프로필 값은 그대로",
  );
  act(() => void vi.advanceTimersByTime(PRIVACY_PHASES[1]));
  expect(chapter()).toBe("2");
  expect(scene().querySelector("[data-packet]")).toHaveTextContent(
    "이력서 글자",
  );
  expect(scene()).toHaveTextContent("변환 뒤 저장 안 함");
  act(() => void vi.advanceTimersByTime(PRIVACY_PHASES[2]));
  expect(chapter()).toBe("0");
});

it("서버로 가는 것을 조건 없이 부정하지 않고 경우마다 나눠 말한다", () => {
  renderStep();
  const list = screen.getByRole("list", { name: "개인정보 안내" });
  expect(list).toHaveTextContent("프로필은 이 브라우저에만 저장돼요");
  expect(list).toHaveTextContent("자동 기입할 때는 지원서 칸의 구조만 보내요");
  expect(list).toHaveTextContent("이력서 파일로 가져올 때만 글자를 보내요");
  expect(
    screen.getByText(/알림을 받을 주소와 고른 직무는 서버에/),
  ).toBeVisible();
  expect(document.body.textContent).not.toMatch(/절대|어떤 정보도/);
});

it("일시정지하면 장면이 멈추고 다시 누르면 이어진다", () => {
  renderStep();
  fireEvent.click(screen.getByRole("button", { name: "일시정지" }));
  act(() => void vi.advanceTimersByTime(PRIVACY_PHASES[0] * 3));
  expect(chapter()).toBe("0");
  fireEvent.click(screen.getByRole("button", { name: "계속 재생" }));
  act(() => void vi.advanceTimersByTime(PRIVACY_PHASES[0]));
  expect(chapter()).toBe("1");
});

it("움직임 줄이기에서는 한 장면만 보이고 일시정지 버튼이 없다", () => {
  reduceMotion(true);
  renderStep();
  expect(chapter()).toBe(String(PRIVACY_STILL));
  act(() => void vi.advanceTimersByTime(20_000));
  expect(chapter()).toBe(String(PRIVACY_STILL));
  expect(screen.queryByRole("button", { name: "일시정지" })).toBeNull();
});

it("다음을 누르면 다음 단계로 넘긴다", () => {
  const { onNext } = renderStep();
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  expect(onNext).toHaveBeenCalledTimes(1);
});

it("모르는 장면 번호는 첫 장면으로 그린다", () => {
  render(<PrivacyScene phase={9} />);
  expect(screen.getByRole("img")).toHaveAccessibleName(
    /프로필이 브라우저 안에 있고/,
  );
});
