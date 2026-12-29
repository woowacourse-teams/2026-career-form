import { fireEvent, render, screen, within } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import type { Profile } from "../../profile/model";
import type { ReviewPlanItem } from "../review/review-plan";
import { SectionDetailsProvider } from "./section-details";
import { WorkflowResults } from "./WorkflowResults";

function field(id: string, key: string, value: string): ReviewPlanItem {
  return {
    candidateId: id,
    fieldLabel: id,
    profileFieldKey: key,
    itemIndex: 0,
    profileEntryId: "record-0",
    currentValue: "",
    profileValue: value,
    previewValue: value,
    status: "available",
    selected: true,
    disabled: false,
    revealed: true,
    reason: "",
  };
}
const items = [
  field("school", "education.university.schoolName", "합성대학교"),
  field("major", "education.university.majorName", "합성전공"),
];
function props(reviewItems = items) {
  return {
    reviewItems,
    results: reviewItems.map((item) => ({
      candidateId: item.candidateId,
      status: "written" as const,
    })),
    fieldStateFor: (id: string) => ({
      visible: true,
      value: reviewItems.find((item) => item.candidateId === id)!.profileValue!,
    }),
  };
}
function show(extra: Partial<Parameters<typeof WorkflowResults>[0]> = {}) {
  return render(
    <SectionDetailsProvider value>
      <WorkflowResults {...props()} {...extra} />
    </SectionDetailsProvider>,
  );
}
const rowButtons = () =>
  within(screen.getByRole("list", { name: "학력 입력 항목" })).getAllByRole(
    "button",
  );
const toggle = (name = "학력") =>
  screen.getByRole("button", {
    name: new RegExp(`^${name} 요약 (펼치기|접기)$`),
  });

it("starts collapsed and expands only from the bordered count button", () => {
  show();
  expect(toggle()).toHaveAttribute("aria-expanded", "false");
  expect(toggle()).toHaveAttribute("data-detail", "true");
  expect(screen.queryByText("합성대학교")).not.toBeVisible();
  fireEvent.click(toggle());
  expect(toggle()).toHaveAttribute("aria-expanded", "true");
  expect(screen.getByText("합성대학교")).toBeVisible();
  fireEvent.click(toggle());
  expect(toggle()).toHaveAttribute("aria-expanded", "false");
});

it("locates the section from its name whether collapsed or expanded", () => {
  const locate = vi.fn(() => true);
  show({ onLocateSection: locate });
  const name = screen.getByRole("button", { name: "학력 구역 보기" });
  fireEvent.click(name);
  expect(locate).toHaveBeenCalledWith(["school", "major"], "학력");
  expect(toggle()).toHaveAttribute("aria-expanded", "false");
  fireEvent.click(toggle());
  fireEvent.click(name);
  expect(locate).toHaveBeenCalledTimes(2);
  expect(toggle()).toHaveAttribute("aria-expanded", "true");
});

it("shows the failure notice while the section stays collapsed", () => {
  show({ onLocateSection: () => false });
  fireEvent.click(screen.getByRole("button", { name: "학력 구역 보기" }));
  expect(toggle()).toHaveAttribute("aria-expanded", "false");
  expect(screen.getByText(/이 구역으로 이동할 수 없어요/)).toBeVisible();
});

it("lists one row per written item with its name and saved value", () => {
  show();
  fireEvent.click(toggle());
  const rows = within(screen.getByRole("list", { name: "학력 입력 항목" }));
  expect(rows.getAllByRole("listitem")).toHaveLength(2);
  expect(rows.getByText("합성대학교")).toBeVisible();
  expect(rows.getByText("합성전공")).toBeVisible();
  expect(rows.queryByRole("checkbox")).toBeNull();
});

it("shows sensitive values as they are", () => {
  const sensitive = [
    field("grade", "disability.status.grade", "합성등급"),
    field("veteran", "veteran.status.number", "합성보훈번호"),
  ];
  render(
    <SectionDetailsProvider value>
      <WorkflowResults {...props(sensitive)} />
    </SectionDetailsProvider>,
  );
  for (const button of screen.getAllByRole("button", {
    name: /요약 펼치기$/,
  }))
    fireEvent.click(button);
  expect(screen.getByText("합성등급")).toBeVisible();
  expect(screen.getByText("합성보훈번호")).toBeVisible();
});

it("moves to a field from its row and leaves the field's value alone", () => {
  const input = document.createElement("input");
  input.value = "합성대학교";
  const locate = vi.fn(() => true);
  show({ onLocate: locate });
  fireEvent.click(toggle());
  expect(rowButtons()[0]).toHaveAccessibleName(/칸 보기$/);
  fireEvent.click(rowButtons()[0]!);
  expect(locate).toHaveBeenCalledWith("school");
  expect(input.value).toBe("합성대학교");
});

it("disables a row whose field cannot be reached and says so", () => {
  show({ onLocate: () => false });
  fireEvent.click(toggle());
  const row = rowButtons()[0]!;
  fireEvent.click(row);
  expect(row).toBeDisabled();
  expect(screen.getByText(/이 구역으로 이동할 수 없어요/)).toBeVisible();
  expect(rowButtons()[1]).toBeEnabled();
});

it("renders a row without a field to move to as plain text", () => {
  render(
    <SectionDetailsProvider value>
      <WorkflowResults
        reviewItems={[]}
        results={[]}
        progress={[
          {
            id: "old",
            candidateId: "reused",
            label: "학교명",
            category: "학력",
            status: "written",
          },
        ]}
        onLocate={() => true}
      />
    </SectionDetailsProvider>,
  );
  fireEvent.click(toggle());
  expect(screen.getByText("학교명")).toBeVisible();
  expect(screen.queryByRole("button", { name: /칸 보기/ })).toBeNull();
});

it("has no expand button for a section with nothing to list", () => {
  show({ operatedCategories: ["병역"] });
  expect(screen.getByText("선택·검색 확인")).toBeVisible();
  expect(screen.queryByRole("button", { name: /^병역 요약/ })).toBeNull();
});

it("collapses a section when it is checked", () => {
  show();
  fireEvent.click(toggle());
  fireEvent.click(screen.getByRole("checkbox", { name: "학력 확인했어요" }));
  expect(toggle()).toHaveAttribute("aria-expanded", "false");
  expect(screen.getByText("확인 완료")).toBeVisible();
});

it("keeps the attached file list under the same expand button", () => {
  show({ attachments: [{ fileName: "sample.pdf", fieldLabel: "이력서" }] });
  fireEvent.click(toggle("첨부 파일"));
  expect(screen.getByText("sample.pdf")).toBeVisible();
  expect(screen.getByText("이력서")).toBeVisible();
});

it("stays as before where section details are not enabled", () => {
  render(<WorkflowResults {...props()} />);
  expect(
    screen.getByRole("button", { name: "학력 요약 접기" }),
  ).toHaveAttribute("aria-expanded", "true");
  expect(screen.queryByRole("list", { name: "학력 입력 항목" })).toBeNull();
});

it("needs no profile to show values written from the plan", () => {
  const profile = undefined as Profile | undefined;
  show({ profile });
  fireEvent.click(toggle());
  expect(screen.getByText("합성전공")).toBeVisible();
});
