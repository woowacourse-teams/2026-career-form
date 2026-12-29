import {
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

import type { ResultRecord } from "../autofill/workflow/result-summary";
import { ResultRecordView } from "./ResultRecordView";

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  document.body.replaceChildren();
});

function field(): HTMLInputElement {
  const input = document.createElement("input");
  document.body.append(input);
  input.getBoundingClientRect = () => new DOMRect(40, 100, 300, 30);
  input.scrollIntoView = vi.fn();
  return input;
}

const expandAll = () =>
  screen
    .getAllByRole("button", { name: /요약 펼치기$/ })
    .forEach((toggle) => fireEvent.click(toggle));

function show(record: ResultRecord) {
  return render(
    <ResultRecordView
      at={new Date(2026, 0, 2, 9, 5).getTime()}
      record={record}
      pageDocument={document}
    />,
  );
}

it("shows when it ended, its counts, each item's values and what was left", () => {
  show({
    completed: 2,
    pending: 1,
    sections: [
      {
        label: "학력",
        rows: [
          { id: "a", label: "학교명", values: ["합성대학교", "두번째대학교"] },
          { id: "b", label: "전공명", values: [] },
        ],
      },
    ],
    pendingLabels: ["이메일"],
  });
  expect(screen.getByRole("heading", { level: 2 })).toHaveTextContent(
    "09:05 결과",
  );
  // What is left to check comes first, as on the result screen.
  expect(screen.getByRole("tab", { name: "확인 필요 1개" })).toHaveAttribute(
    "aria-selected",
    "true",
  );
  expect(
    within(screen.getByRole("list", { name: "확인 필요한 항목" })).getByText(
      "이메일",
    ),
  ).toBeVisible();
  fireEvent.click(screen.getByRole("tab", { name: "입력 완료 2개" }));
  // Values stay out of sight until the section is expanded.
  expect(screen.getByText("합성대학교")).not.toBeVisible();
  expandAll();
  const rows = within(screen.getByRole("list", { name: "학력 입력 항목" }));
  expect(rows.getAllByRole("listitem")).toHaveLength(2);
  expect(rows.getByText("합성대학교")).toBeVisible();
  expect(rows.getByText("두번째대학교")).toBeVisible();
  // Rows with no field kept are text, and nothing here can be checked.
  expect(screen.queryByRole("button", { name: /칸 보기$/ })).toBeNull();
  expect(screen.getByRole("button", { name: "학력 구역 보기" })).toBeDisabled();
  expect(screen.queryByRole("checkbox")).toBeNull();
});

it("moves to the section's first field from its name", () => {
  const input = field();
  show({
    completed: 1,
    pending: 0,
    sections: [
      {
        label: "학력",
        rows: [{ id: "a", label: "학교명", values: ["합성"], element: input }],
      },
    ],
    pendingLabels: [],
  });
  fireEvent.click(screen.getByRole("button", { name: "학력 구역 보기" }));
  expect(input.style.getPropertyValue("outline")).not.toBe("");
});

it("turns a row off and says so once its field has left the page", () => {
  const input = field();
  const view = show({
    completed: 1,
    pending: 0,
    sections: [
      {
        label: "학력",
        rows: [{ id: "a", label: "학교명", values: ["합성"], element: input }],
      },
    ],
    pendingLabels: [],
  });
  input.remove();
  expandAll();
  const row = screen.getByRole("button", { name: /칸 보기$/ });
  fireEvent.click(row);
  expect(row).toBeDisabled();
  expect(screen.getByRole("status")).toHaveTextContent(
    "이 구역으로 이동할 수 없어요",
  );
  view.unmount();
});

it("takes the focus when it opens", () => {
  show({ completed: 1, pending: 0, sections: [], pendingLabels: [] });
  expect(screen.getByRole("region", { name: "지난 기입 결과" })).toHaveFocus();
});

it("moves to the section's next field when its first one has left the page", () => {
  const gone = field();
  const kept = field();
  show({
    completed: 2,
    pending: 0,
    sections: [
      {
        label: "학력",
        rows: [
          { id: "a", label: "학교명", values: ["합성"], element: gone },
          { id: "b", label: "전공명", values: ["합성"], element: kept },
        ],
      },
    ],
    pendingLabels: [],
  });
  gone.remove();
  const name = screen.getByRole("button", { name: "학력 구역 보기" });
  fireEvent.click(name);
  expect(kept.style.getPropertyValue("outline")).not.toBe("");
  expect(name).toBeEnabled();
  expect(screen.queryByRole("status")).toBeNull();
});
