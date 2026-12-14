import { act, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  FORM_PHASES,
  FORM_STILL,
  FormScene,
  RESUME_PHASES,
  RESUME_STILL,
  ResumeScene,
  ROLES_PHASES,
  ROLES_STILL,
  RolesScene,
  ScenePlayer,
} from ".";

const filled = (container: HTMLElement) =>
  [...container.querySelectorAll<HTMLElement>("[data-filled='true']")].map(
    (row) => row.dataset.row,
  );

describe("ResumeScene", () => {
  it("이력서 파일에서 시작해 프로필 칸이 하나씩 채워진다", () => {
    const start = render(<ResumeScene phase={0} />);
    expect(start.container.textContent).toContain("이력서.pdf");
    expect(filled(start.container)).toEqual([]);
    start.unmount();
    const reading = render(<ResumeScene phase={1} />);
    expect(reading.container.textContent).toContain("읽는 중");
    reading.unmount();
    const partial = render(<ResumeScene phase={3} />);
    expect(filled(partial.container)).toEqual(["이름", "학력"]);
    partial.unmount();
    const done = render(<ResumeScene phase={RESUME_STILL} />);
    expect(filled(done.container)).toEqual(["이름", "학력", "경력"]);
    expect(done.container.textContent).toContain("프로필에 채워짐");
    expect(screen.getByRole("img")).toHaveAccessibleName(
      /이력서 파일을 고르면 프로필 칸이 채워지는/,
    );
  });
});

describe("FormScene", () => {
  it("자동 기입을 누르면 내가 적은 이름과 이메일이 지원서 칸에 들어간다", () => {
    const empty = render(<FormScene phase={0} name="김하늘" email="" />);
    expect(filled(empty.container)).toEqual([]);
    expect(empty.container.querySelector("[data-autofill]")).toHaveAttribute(
      "data-pressed",
      "false",
    );
    empty.unmount();
    const pressed = render(<FormScene phase={1} name="김하늘" email="" />);
    expect(pressed.container.querySelector("[data-autofill]")).toHaveAttribute(
      "data-pressed",
      "true",
    );
    pressed.unmount();
    const done = render(
      <FormScene phase={FORM_STILL} name="김하늘" email="sky@example.test" />,
    );
    expect(filled(done.container)).toEqual(["이름", "이메일"]);
    expect(done.container.textContent).toContain("김하늘");
    expect(done.container.textContent).toContain("sky@example.test");
  });
  it("아직 적지 않은 값은 예시로 보인다", () => {
    const { container } = render(
      <FormScene phase={FORM_STILL} name="" email="" />,
    );
    expect(container.textContent).toContain("홍길동");
    expect(container.textContent).toContain("name@example.com");
  });
});

describe("RolesScene", () => {
  it("직무를 고르면 그 직무의 공고만 남고 알림이 뜬다", () => {
    const all = render(<RolesScene phase={0} />);
    expect(
      all.container.querySelectorAll("[data-posting][data-dim='false']"),
    ).toHaveLength(3);
    expect(all.container.querySelector("[data-toast]")).toHaveAttribute(
      "data-shown",
      "false",
    );
    all.unmount();
    const picked = render(<RolesScene phase={2} />);
    expect(
      picked.container.querySelector("[data-chip='백엔드']"),
    ).toHaveAttribute("data-on", "true");
    expect(
      picked.container.querySelectorAll("[data-posting][data-dim='false']"),
    ).toHaveLength(1);
    picked.unmount();
    const { container } = render(<RolesScene phase={ROLES_STILL} />);
    expect(container.querySelector("[data-toast]")).toHaveAttribute(
      "data-shown",
      "true",
    );
    expect(container.querySelector("[data-toast]")).toHaveTextContent(
      "백엔드 개발자",
    );
  });
});

describe("ScenePlayer", () => {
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
  const phase = () => screen.getByTestId("probe").textContent;
  const player = () =>
    render(
      <ScenePlayer phases={ROLES_PHASES} still={ROLES_STILL} caption="설명">
        {(value) => <span data-testid="probe">{value}</span>}
      </ScenePlayer>,
    );
  beforeEach(() => {
    vi.useFakeTimers();
    reduceMotion(false);
  });
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });
  it("장면을 차례로 넘기고 일시정지하면 멈춘다", () => {
    player();
    expect(phase()).toBe("0");
    expect(screen.getByText("설명")).toBeVisible();
    act(() => void vi.advanceTimersByTime(ROLES_PHASES[0]));
    expect(phase()).toBe("1");
    fireEvent.click(screen.getByRole("button", { name: "일시정지" }));
    act(() => void vi.advanceTimersByTime(60_000));
    expect(phase()).toBe("1");
    fireEvent.click(screen.getByRole("button", { name: "계속 재생" }));
    act(() => void vi.advanceTimersByTime(ROLES_PHASES[1]));
    expect(phase()).toBe("2");
  });
  it("움직임 줄이기에서는 마지막 장면만 보이고 일시정지 버튼이 없다", () => {
    reduceMotion(true);
    player();
    expect(phase()).toBe(String(ROLES_STILL));
    act(() => void vi.advanceTimersByTime(60_000));
    expect(phase()).toBe(String(ROLES_STILL));
    expect(screen.queryByRole("button", { name: "일시정지" })).toBeNull();
  });
  it("장면 길이 목록은 멈춤 장면을 포함한다", () => {
    expect(RESUME_STILL).toBeLessThan(RESUME_PHASES.length);
    expect(FORM_STILL).toBeLessThan(FORM_PHASES.length);
    expect(ROLES_STILL).toBeLessThan(ROLES_PHASES.length);
  });
});
