export type ProfilePanelMode = "profile" | "autofill";

export interface ProfilePanelState {
  readonly mode: ProfilePanelMode;
  /** Counts autofill starts; a new number means a fresh workflow. */
  readonly run: number;
  /** The current run reached its result, so it can be shown again. Memory only. */
  readonly resultReady: boolean;
}

export interface ProfilePanelController {
  getSnapshot(): ProfilePanelState;
  subscribe(listener: () => void): () => void;
  /** From the profile, starts a fresh run and drops any kept result. */
  startAutofill(): void;
  /** Leaves the workflow; a ready result is kept for `resumeResult`. */
  showProfile(): void;
  /** From the result screen: a fresh run in place of the one on screen. */
  restartAutofill(): void;
  /** Shows the kept result again without running autofill. */
  resumeResult(): void;
  setResultReady(ready: boolean): void;
  /** The panel closed: back to the profile with nothing kept. */
  reset(): void;
}

export function createProfilePanelController(): ProfilePanelController {
  let state: ProfilePanelState = {
    mode: "profile",
    run: 0,
    resultReady: false,
  };
  const listeners = new Set<() => void>();
  const update = (patch: Partial<ProfilePanelState>) => {
    const next = { ...state, ...patch };
    if (
      next.mode === state.mode &&
      next.run === state.run &&
      next.resultReady === state.resultReady
    )
      return;
    state = next;
    for (const listener of [...listeners]) listener();
  };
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
      update({ mode: "autofill", run: state.run + 1, resultReady: false });
    },
    restartAutofill: () =>
      update({ mode: "autofill", run: state.run + 1, resultReady: false }),
    showProfile: () => update({ mode: "profile" }),
    resumeResult: () => {
      if (state.resultReady) update({ mode: "autofill" });
    },
    setResultReady: (resultReady) => update({ resultReady }),
    reset: () => update({ mode: "profile", resultReady: false }),
  };
}
