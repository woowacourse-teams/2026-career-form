import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import {
  APPLY_STILL,
  ApplyScene,
  EXTRACT_STILL,
  ExtractScene,
  FILL_STILL,
  FillScene,
} from ".";

const field = (container: HTMLElement, label: string) =>
  container.querySelector<HTMLElement>(`[data-field="${label}"]`)
    ?.textContent ?? "";
const panel = (container: HTMLElement) =>
  container.querySelector<HTMLElement>("[data-panel]");

describe("FillScene", () => {
  it("빈 Greeting 양식과 페이지의 Career Form 버튼에서 시작한다", () => {
    const { container } = render(<FillScene phase={0} />);
    expect(container.textContent).toContain("[신입] 백엔드 개발자 채용");
    expect(container.textContent).toContain("기본정보");
    expect(container.textContent).toContain("제출하기");
    expect(field(container, "이름")).toBe("");
    expect(container.querySelector('[data-cursor="launcher"]')).not.toBeNull();
    expect(panel(container)).toHaveAttribute("data-open", "false");
  });
  it("버튼을 누르면 패널이 열리고 자동 기입을 누르면 칸이 하나씩 채워진다", () => {
    const opened = render(<FillScene phase={3} />);
    expect(panel(opened.container)).toHaveAttribute("data-open", "true");
    expect(
      within(panel(opened.container)!).getByText("자동 기입", {
        selector: "[data-cursor='autofill']",
      }),
    ).toBeInTheDocument();
    opened.unmount();
    const filling = render(<FillScene phase={8} />);
    expect(field(filling.container, "이름")).toBe("김하늘");
    expect(field(filling.container, "영문이름")).toBe("Kim Haneul");
    expect(field(filling.container, "성별")).toBe("선택");
    expect(filling.container.textContent).toContain("지원서를 채우고 있어요");
    expect(filling.container.textContent).toContain("50%");
  });
  it("다 채우면 패널에 확인 필요와 입력 완료가 보인다", () => {
    const { container } = render(<FillScene phase={FILL_STILL} />);
    expect(field(container, "생년월일")).toBe("2000-02-23");
    expect(within(panel(container)!).getByText("확인 필요")).toBeTruthy();
    expect(within(panel(container)!).getByText("입력 완료")).toBeTruthy();
    expect(panel(container)!.textContent).toContain("사진");
  });
});

const filled = (container: HTMLElement) =>
  [...container.querySelectorAll<HTMLElement>("[data-filled='true']")].map(
    (row) => row.dataset.row,
  );

describe("ExtractScene", () => {
  it("글에서 찾은 말이 프로필 칸으로 하나씩 옮겨 간다", () => {
    const { container, rerender } = render(<ExtractScene phase={0} />);
    expect(screen.getByRole("img")).toHaveAccessibleName(
      /글에서 이름과 학교, 경력을 찾아 프로필 칸에 넣는/,
    );
    expect(filled(container)).toEqual([]);
    rerender(<ExtractScene phase={2} />);
    expect(filled(container)).toEqual(["이름", "학교"]);
    rerender(<ExtractScene phase={EXTRACT_STILL} />);
    expect(filled(container)).toEqual([
      "이름",
      "학교",
      "전공",
      "회사",
      "직무",
      "자격증",
    ]);
  });
});

describe("ApplyScene", () => {
  it("아이콘을 누르면 패널이 열리고 자동 기입을 누르면 칸이 채워진다", () => {
    const { container, rerender } = render(<ApplyScene phase={2} />);
    const target = (name: string) =>
      container.querySelector(`[data-cursor="${name}"]`);
    expect(target("icon")).toHaveAttribute("data-pressed", "true");
    expect(target("icon")).toHaveAttribute("data-open", "false");
    rerender(<ApplyScene phase={5} />);
    expect(target("icon")).toHaveAttribute("data-open", "true");
    expect(target("fill")).toHaveAttribute("data-pressed", "true");
    expect(filled(container)).toEqual([]);
    rerender(<ApplyScene phase={APPLY_STILL} />);
    expect(filled(container)).toEqual(["이름", "학교", "경력"]);
  });
});
