import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import {
  buildResultDiagnostics,
  emitResultDiagnostics,
} from "../generic/result-diagnostics";
import type { ReviewPlanItem } from "../review/review-plan";
import { WorkflowResults } from "./WorkflowResults";
import { buildResultModel, profileGroups } from "./result-model";

afterEach(cleanup);

const blocked = (
  id: string,
  fieldLabel: string,
  extra: Partial<ReviewPlanItem> = {},
): ReviewPlanItem => ({
  candidateId: id,
  fieldLabel,
  currentValue: "",
  previewValue: "",
  status: "unavailable",
  selected: false,
  disabled: true,
  revealed: true,
  reason: "",
  genericGrade: "BLOCKED",
  ...extra,
});
const reviewItems = [
  blocked("a", "메모"),
  blocked("b", "비고"),
  blocked("c", "휴대폰", { profileFieldKey: "contact.contact.phoneNumber" }),
  blocked("p", "이름", {
    profileFieldKey: "personal.personal.koreanGivenName",
    profileValue: "값",
  }),
];

describe("fields with no saved value", () => {
  it("are not listed anywhere on the results screen", () => {
    render(<WorkflowResults reviewItems={reviewItems} results={[]} />);
    expect(screen.getByLabelText("확인 필요 1개")).toBeVisible();
    expect(document.querySelector("details")).toBeNull();
    expect(
      screen.queryByText(/프로필에 없는 항목|프로필 미입력|프로필 채우기/),
    ).toBeNull();
    for (const label of ["메모", "비고", "휴대폰"])
      expect(screen.queryByText(label)).toBeNull();
  });

  it("leave only the empty message when nothing is pending", () => {
    render(
      <WorkflowResults reviewItems={reviewItems.slice(0, 2)} results={[]} />,
    );
    expect(screen.getByText("확인할 항목이 없어요.")).toBeInTheDocument();
    expect(screen.getByLabelText("확인 필요 0개")).toBeVisible();
    expect(document.querySelector("details")).toBeNull();
  });
});

describe("result diagnostics", () => {
  it("still counts the fields the results panel no longer lists", () => {
    render(<WorkflowResults reviewItems={reviewItems} results={[]} />);
    const model = buildResultModel({ reviewItems, results: [] });
    const counts = buildResultDiagnostics(model, profileGroups(model));
    expect(counts).toEqual({
      completed: 0,
      pending: 1,
      notInProfile: 2,
      profileUnset: 1,
    });
    const tab = (state: string) =>
      document
        .querySelector(`[data-state=${state}]`)!
        .getAttribute("data-count");
    expect(tab("pending")).toBe(String(counts.pending));
    expect(tab("completed")).toBe(String(counts.completed));
  });

  it("logs nothing unless the local diagnostics gate is on", () => {
    const info = vi.spyOn(console, "info").mockImplementation(() => undefined);
    const model = buildResultModel({ reviewItems, results: [] });
    emitResultDiagnostics(model, profileGroups(model));
    expect(info).not.toHaveBeenCalled();
    info.mockRestore();
  });
});
