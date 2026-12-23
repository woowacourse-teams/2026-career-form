import { useEffect, useMemo, useRef, useState } from "react";
import type { Profile } from "../../profile/model";
import type { EntryReport, WorkflowAdapter } from "../adapters/workflow";
import type { Stage } from "./workflow-model";

type Phase =
  | { status: "waiting" }
  | { status: "filling"; total: number; done: number; section?: string }
  | { status: "finished"; report: EntryReport };

/**
 * Pages that register rows in their own dialogs. Once the basic fields are
 * done, and before the result is shown, the user approves how many rows will
 * be added; every way to the result passes through this step.
 */
export function useEntryRows({
  stage,
  adapter,
  pageDocument,
  profile,
}: {
  stage: Stage;
  adapter: WorkflowAdapter;
  pageDocument: Document;
  profile?: Profile;
}) {
  const [phase, setPhase] = useState<Phase>({ status: "waiting" });
  const controller = useRef<AbortController>(undefined);
  useEffect(() => () => controller.current?.abort(), []);
  const waiting = phase.status === "waiting";
  const plan = useMemo(
    () =>
      stage === "result" && waiting && profile
        ? adapter.planEntries?.(pageDocument, profile)
        : undefined,
    [stage, waiting, profile, pageDocument],
  );
  const asking = !!plan && plan.sections.length > 0;

  const fill = async () => {
    if (!asking || !profile || !adapter.fillEntries) return;
    const run = new AbortController();
    controller.current = run;
    const { total } = plan;
    setPhase({ status: "filling", total, done: 0 });
    const reports = adapter.fillEntries(
      pageDocument,
      profile,
      run.signal,
      (done, section) =>
        !run.signal.aborted &&
        setPhase({ status: "filling", total, done, section }),
    );
    for await (const report of reports) {
      if (run.signal.aborted) return;
      setPhase({ status: "finished", report });
    }
  };

  const shownStage: Stage =
    stage !== "result"
      ? stage
      : asking
        ? "entry-review"
        : phase.status === "filling"
          ? "writing"
          : stage;
  return {
    stage: shownStage,
    plan: asking ? plan : undefined,
    progress: phase.status === "filling" ? phase : undefined,
    report:
      phase.status === "finished"
        ? phase.report
        : plan && { saved: [], issues: plan.issues },
    fill,
    decline: () =>
      setPhase({
        status: "finished",
        report: { saved: [], issues: plan?.issues ?? [] },
      }),
  };
}
