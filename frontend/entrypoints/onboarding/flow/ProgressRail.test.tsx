import { fireEvent, render, screen, within } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { ProgressRail } from "./ProgressRail";

const rail = () => screen.getByRole("navigation", { name: "진행 상황" });

it("단계마다 버튼을 두고 누른 단계 이름을 알린다", () => {
  const onSelect = vi.fn();
  render(<ProgressRail step="email" onSelect={onSelect} />);
  const buttons = within(rail()).getAllByRole("button");
  expect(buttons.map((button) => button.getAttribute("aria-label"))).toEqual([
    "1단계 개인정보, 완료",
    "2단계 이름, 완료",
    "3단계 이메일, 지금 단계",
    "4단계 직무 선택",
    "5단계 알림 안내",
    "6단계 사용법",
  ]);
  fireEvent.click(screen.getByRole("button", { name: "5단계 알림 안내" }));
  expect(onSelect).toHaveBeenCalledWith("alerts");
  fireEvent.click(screen.getByRole("button", { name: "2단계 이름, 완료" }));
  expect(onSelect).toHaveBeenLastCalledWith("name");
});

it("완료한 단계는 숫자 대신 원 가운데에 놓인 체크 그림을 보인다", () => {
  render(<ProgressRail step="roles" onSelect={vi.fn()} />);
  const done = screen.getByRole("button", { name: "2단계 이름, 완료" });
  const check = done.querySelector("svg");
  expect(check).not.toBeNull();
  expect(check).toHaveAttribute("aria-hidden", "true");
  // A square viewBox whose path is centred on it, so the grid-centred dot
  // shows the mark at its middle without an offset.
  expect(check).toHaveAttribute("viewBox", "0 0 16 16");
  expect(check!.querySelector("path")).toHaveAttribute(
    "d",
    "M3.5 8.25 6.75 11.5 12.5 4.5",
  );
  const current = screen.getByRole("button", {
    name: "4단계 직무 선택, 지금 단계",
  });
  expect(current.querySelector("svg")).toBeNull();
  expect(current).toHaveTextContent("4직무 선택");
});

it("이동 중에는 단계 버튼을 누를 수 없다", () => {
  render(<ProgressRail step="name" onSelect={vi.fn()} disabled />);
  for (const button of within(rail()).getAllByRole("button"))
    expect(button).toBeDisabled();
});
