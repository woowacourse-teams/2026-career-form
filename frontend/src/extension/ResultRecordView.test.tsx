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
  expect(screen.getByText("입력 완료 2")).toBeVisible();
  expect(screen.getByText("확인 필요 1")).toBeVisible();
  const rows = within(screen.getByRole("list", { name: "학력 입력 항목" }));
  expect(rows.getAllByRole("listitem")).toHaveLength(2);
  expect(rows.getByText("합성대학교")).toBeVisible();
  expect(rows.getByText("두번째대학교")).toBeVisible();
  expect(
    within(screen.getByRole("region", { name: "확인 필요한 항목" })).getByText(
      "이메일",
    ),
  ).toBeVisible();
  // Rows with no field kept are text, and nothing here can be checked.
  expect(screen.queryByRole("button")).toBeNull();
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
  const row = screen.getByRole("button", { name: /칸 보기$/ });
  fireEvent.click(row);
  expect(row).toBeDisabled();
  expect(screen.getByRole("status")).toHaveTextContent(
    "이 구역으로 이동할 수 없어요",
  );
  view.unmount();
});
