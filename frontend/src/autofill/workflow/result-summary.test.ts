import { expect, it } from "vitest";
import {
  summarySignature,
  toResultRecord,
  type ResultSummary,
} from "./result-summary";

const summary: ResultSummary = {
  completed: 2,
  pending: 1,
  sections: [
    {
      label: "학력",
      rows: [
        { id: "a", label: "학교명", values: ["합성대학교"], candidateId: "c1" },
        { id: "b", label: "전공명", values: [] },
      ],
    },
  ],
  pendingLabels: ["이메일"],
};

it("keeps counts, sections, rows and pending names, with each row's field", () => {
  const input = document.createElement("input");
  const record = toResultRecord(summary, (id) =>
    id === "c1" ? input : undefined,
  );
  expect(record).toEqual({
    completed: 2,
    pending: 1,
    sections: [
      {
        label: "학력",
        rows: [
          { id: "a", label: "학교명", values: ["합성대학교"], element: input },
          { id: "b", label: "전공명", values: [] },
        ],
      },
    ],
    pendingLabels: ["이메일"],
  });
  expect(record.sections[0]!.rows[0]!.element).toBe(input);
});

it("leaves a row without a field when the page no longer has it", () => {
  const record = toResultRecord(summary, () => undefined);
  expect(record.sections[0]!.rows[0]).not.toHaveProperty("element");
});

it("changes its signature only when what is shown changes", () => {
  const same = { ...summary, sections: [...summary.sections] };
  expect(summarySignature(same)).toBe(summarySignature(summary));
  expect(summarySignature({ ...summary, pending: 2 })).not.toBe(
    summarySignature(summary),
  );
  expect(summarySignature({ ...summary, pendingLabels: [] })).not.toBe(
    summarySignature(summary),
  );
});
