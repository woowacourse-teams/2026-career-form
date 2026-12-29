import type { ResultRecord } from "../autofill/workflow/result-summary";

export type ProfilePanelMode = "profile" | "autofill" | "record";

/** How many finished runs the panel keeps to look at again. */
export const MAX_KEPT_RESULTS = 5;

/** A finished run kept in memory, newest first in the list. */
export interface KeptResult {
  readonly run: number;
  /** When the run first reached its result, in epoch milliseconds. */
  readonly at: number;
  readonly record: ResultRecord;
}

export interface ProfilePanelState {
  readonly mode: ProfilePanelMode;
  /** Counts autofill starts; a new number means a fresh workflow. */
  readonly run: number;
  /** The current run reached its result, so it can be shown again. Memory only. */
  readonly resultReady: boolean;
  /** Finished runs with something to show, newest first. Memory only. */
  readonly results: readonly KeptResult[];
  /** The kept run on screen while the mode is "record". */
  readonly recordRun?: number;
}

export interface ProfilePanelController {
  getSnapshot(): ProfilePanelState;
  subscribe(listener: () => void): () => void;
  /** From the profile, starts a fresh run. Kept results stay. */
  startAutofill(): void;
  /** Leaves the workflow or a record; a ready result is kept for `resumeResult`. */
  showProfile(): void;
  /** From the result screen: a fresh run in place of the one on screen. */
  restartAutofill(): void;
  /** Shows the current run's result again without running autofill. */
  resumeResult(): void;
  /**
   * Opens a kept run: the live result screen when it is the current run's,
   * otherwise its record. A run that is not kept opens nothing.
   */
  openResult(run: number): void;
  setResultReady(ready: boolean): void;
  /** Keeps what a run's result shows; a result with nothing in it is not kept. */
  recordResult(run: number, record: ResultRecord, at: number): void;
  /** The panel closed: back to the profile with nothing kept. */
  reset(): void;
}

function withResult(
  results: readonly KeptResult[],
  run: number,
  record: ResultRecord,
  at: number,
): readonly KeptResult[] {
  const others = results.filter((result) => result.run !== run);
  if (record.completed === 0 && record.pending === 0) return others;
  const kept = results.find((result) => result.run === run);
  return [...others, { run, at: kept?.at ?? at, record }]
    .sort((a, b) => b.run - a.run)
    .slice(0, MAX_KEPT_RESULTS);
}

export function createProfilePanelController(): ProfilePanelController {
  let state: ProfilePanelState = {
    mode: "profile",
    run: 0,
    resultReady: false,
    results: [],
  };
  const listeners = new Set<() => void>();
  const update = (patch: Partial<ProfilePanelState>) => {
    const next = { ...state, ...patch };
    if (
      next.mode === state.mode &&
      next.run === state.run &&
      next.resultReady === state.resultReady &&
      next.results === state.results &&
      next.recordRun === state.recordRun
    )
      return;
    state = next;
    for (const listener of [...listeners]) listener();
  };
  const freshRun = () =>
    update({
      mode: "autofill",
      run: state.run + 1,
      resultReady: false,
      recordRun: undefined,
    });
  return {
    getSnapshot: () => state,
    subscribe(listener) {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    startAutofill: () => {
      // A repeated request while a run is on screen keeps that run.
      if (state.mode === "autofill") return;
      freshRun();
    },
    restartAutofill: freshRun,
    showProfile: () => update({ mode: "profile", recordRun: undefined }),
    resumeResult: () => {
      if (state.resultReady) update({ mode: "autofill", recordRun: undefined });
    },
    openResult: (run) => {
      if (!state.results.some((result) => result.run === run)) return;
      if (run === state.run && state.resultReady)
        update({ mode: "autofill", recordRun: undefined });
      else update({ mode: "record", recordRun: run });
    },
    setResultReady: (resultReady) => update({ resultReady }),
    recordResult: (run, record, at) => {
      const results = withResult(state.results, run, record, at);
      const unchanged =
        results.length === state.results.length &&
        results.every((result, index) => result === state.results[index]);
      if (!unchanged) update({ results });
    },
    reset: () =>
      update({
        mode: "profile",
        resultReady: false,
        results: [],
        recordRun: undefined,
      }),
  };
}
