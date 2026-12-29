import type { SectionRow } from "./completed-section-rows";

/** What a finished run shows, as the result screen knows it. */
export interface ResultSummary {
  readonly completed: number;
  readonly pending: number;
  readonly sections: readonly {
    readonly label: string;
    readonly rows: readonly SectionRow[];
  }[];
  /** Names of the fields left for the user to check. */
  readonly pendingLabels: readonly string[];
}

export interface RecordRow {
  readonly id: string;
  readonly label: string;
  readonly values: readonly string[];
  /** The page field as it was at the result; it may have left the page since. */
  readonly element?: HTMLElement;
}

/**
 * A finished run kept for the host panel. It holds real applicant values and
 * page fields, so it lives in memory only: never stored, logged or sent.
 */
export interface ResultRecord {
  readonly completed: number;
  readonly pending: number;
  readonly sections: readonly {
    readonly label: string;
    readonly rows: readonly RecordRow[];
  }[];
  readonly pendingLabels: readonly string[];
}

/** A stable text of the summary, to tell when it changed. */
export function summarySignature(summary: ResultSummary): string {
  return JSON.stringify([
    summary.completed,
    summary.pending,
    summary.sections.map(({ label, rows }) => [
      label,
      rows.map((row) => [row.id, row.label, row.values, row.candidateId]),
    ]),
    summary.pendingLabels,
  ]);
}

export function toResultRecord(
  summary: ResultSummary,
  elementFor: (candidateId: string) => HTMLElement | undefined,
): ResultRecord {
  return {
    completed: summary.completed,
    pending: summary.pending,
    sections: summary.sections.map(({ label, rows }) => ({
      label,
      rows: rows.map(({ id, label: name, values, candidateId }) => {
        const element = candidateId ? elementFor(candidateId) : undefined;
        return { id, label: name, values, ...(element ? { element } : {}) };
      }),
    })),
    pendingLabels: summary.pendingLabels,
  };
}
