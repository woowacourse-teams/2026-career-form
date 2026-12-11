import { traceTrigger } from "../debug/write-trace";
import type { InteractionDecisionProvider } from "../api/interaction-types";
import type { CandidateRegistry } from "../dom/candidate-registry";
import { executeCalendarSelection } from "../interaction/calendar-executor";
import { executeDayCalendarSelection } from "../interaction/day-calendar-executor";
import { canonicalCalendarMonthValue } from "../interaction/calendar-unit";
import { canonicalDayCalendarValue } from "../interaction/day-calendar-value";
import {
  dialogDateApprovalValid,
  dialogDateButtonValue,
  dialogDateParts,
  dialogDateShown,
  executeDialogDateSelection,
} from "../interaction/dialog-date-picker";
import {
  createCalendarApproval,
  revalidateCalendarApproval,
} from "../review/calendar-approval";
import {
  createDayCalendarApproval,
  revalidateDayCalendarApproval,
} from "../review/day-calendar-approval";
import { recordObservedCalendarUnit } from "../interaction/calendar-unit";
import {
  calendarUnitProbeSurfaceFor,
  probeCalendarUnit,
} from "../interaction/calendar-unit-probe";
import type { ReviewPlanItem } from "../review/review-plan";
import { skipped, written, type ApprovedWriteResult } from "./write-result";

export type CalendarWriteEffect = "continue" | "stop";

export type ApprovedCalendarWriteExecution = ApprovedWriteResult & {
  effect: CalendarWriteEffect;
};

export interface ExecuteApprovedCalendarWriteArgs {
  item: ReviewPlanItem;
  registry: CandidateRegistry;
  interactionDecisionProvider?: InteractionDecisionProvider;
  assertCurrent?: () => boolean;
  beforeMutation?: () => Promise<boolean>;
  signal?: AbortSignal;
}

const STALE = "지원서 필드 상태가 변경되었거나 입력할 수 없습니다.";
const CONFLICT = "입력 직전 지원서에 다른 값이 있어 기존 값을 보존했습니다.";

function stop(
  candidateId: string,
  code: NonNullable<
    Extract<ApprovedWriteResult, { status: "skipped" }>["code"]
  >,
  reason: string,
): ApprovedCalendarWriteExecution {
  return {
    ...skipped(candidateId, "needs-verification", code, reason),
    effect: "stop",
  };
}

function current(args: ExecuteApprovedCalendarWriteArgs): boolean {
  return !args.signal?.aborted && args.assertCurrent?.() !== false;
}

function approvedTarget(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): HTMLInputElement | undefined {
  const approval = item.calendarApproval;
  const direct = item.analysis?.valueBinding;
  if (
    !approval ||
    approval.unit !== "month" ||
    item.analysis?.candidateId !== item.candidateId ||
    item.analysis.writePlan?.command !== "SELECT_DATE" ||
    direct?.type !== "DIRECT" ||
    !item.profileValue ||
    item.profileValue !== approval.targetYearMonth ||
    item.profileFieldKey !== approval.profileFieldKey ||
    item.profileEntryId !== approval.profileEntryId ||
    item.itemIndex !== approval.itemIndex
  )
    return undefined;
  if (direct.profileFieldKey !== approval.profileFieldKey) return undefined;
  const lookup = registry.lookupField(item.candidateId);
  if (
    lookup.status !== "blocked" ||
    lookup.reason !== "readonly" ||
    lookup.handle.kind !== "field" ||
    lookup.handle.elements.length !== 1 ||
    lookup.handle.elements[0] !== approval.target ||
    !(approval.target instanceof HTMLInputElement)
  )
    return undefined;
  return approval.target;
}

async function mayMutate(
  args: ExecuteApprovedCalendarWriteArgs,
): Promise<boolean> {
  if (!current(args)) return false;
  try {
    if (args.beforeMutation && !(await args.beforeMutation())) return false;
  } catch {
    return false;
  }
  return current(args);
}

function approvedDayTarget(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): HTMLInputElement | undefined {
  const approval = item.dayCalendarApproval;
  const direct = item.analysis?.valueBinding;
  if (
    !approval ||
    approval.unit !== "day" ||
    item.calendarApproval ||
    item.analysis?.candidateId !== item.candidateId ||
    item.analysis.writePlan?.command !== "SELECT_DATE" ||
    direct?.type !== "DIRECT" ||
    direct.profileFieldKey !== approval.profileFieldKey ||
    !item.profileValue ||
    item.profileValue !== approval.displayValue ||
    item.profileFieldKey !== approval.profileFieldKey ||
    item.profileEntryId !== approval.profileEntryId ||
    item.itemIndex !== approval.itemIndex
  )
    return undefined;
  const lookup = registry.lookupField(item.candidateId);
  if (
    lookup.status !== "blocked" ||
    lookup.reason !== "readonly" ||
    lookup.handle.kind !== "field" ||
    lookup.handle.elements.length !== 1 ||
    lookup.handle.elements[0] !== approval.target
  )
    return undefined;
  return approval.target;
}

function approvedDialogTarget(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): HTMLButtonElement | undefined {
  const approval = item.dialogDateApproval;
  const direct = item.analysis?.valueBinding;
  if (
    !approval ||
    item.calendarApproval ||
    item.dayCalendarApproval ||
    item.analysis?.candidateId !== item.candidateId ||
    item.analysis.writePlan?.command !== "SELECT_DATE" ||
    direct?.type !== "DIRECT" ||
    direct.profileFieldKey !== approval.profileFieldKey ||
    item.profileValue !== approval.originalDate ||
    item.profileFieldKey !== approval.profileFieldKey ||
    item.profileEntryId !== approval.profileEntryId ||
    item.itemIndex !== approval.itemIndex ||
    !dialogDateApprovalValid(approval)
  )
    return undefined;
  const lookup = registry.lookupField(item.candidateId);
  if (
    lookup.status !== "ready" ||
    lookup.handle.elements.length !== 0 ||
    lookup.handle.customElements?.length !== 1 ||
    lookup.handle.customElements[0] !== approval.target
  )
    return undefined;
  return approval.target;
}

function dialogValueRetained(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): boolean {
  const target = approvedDialogTarget(item, registry);
  const parts = dialogDateParts(item.dialogDateApproval!.originalDate);
  return !!target && !!parts && !!dialogDateShown(target, parts);
}

async function executeApprovedDialogDateWrite(
  args: ExecuteApprovedCalendarWriteArgs,
): Promise<ApprovedCalendarWriteExecution> {
  const { item, registry } = args;
  const target = approvedDialogTarget(item, registry);
  if (!target)
    return stop(
      item.candidateId,
      "NOT_APPROVED",
      "달력 버튼, 프로필 연결 또는 별도 승인을 확인할 수 없습니다.",
    );
  const approval = item.dialogDateApproval!;
  const valid = () => approvedDialogTarget(item, registry) === target;
  if (!current(args)) return stop(item.candidateId, "STALE_TARGET", STALE);
  if (dialogDateButtonValue(target)) {
    if (dialogValueRetained(item, registry))
      return {
        candidateId: item.candidateId,
        status: "skipped",
        outcome: "unchanged",
        code: "ALREADY_MATCHED",
        reason: "이미 같은 값이 입력되어 변경하지 않았습니다.",
        effect: "continue",
      };
    return stop(item.candidateId, "CONFLICT", CONFLICT);
  }
  if (!(await mayMutate(args)) || !valid())
    return stop(item.candidateId, "STALE_TARGET", STALE);
  try {
    const execution = await executeDialogDateSelection({
      target,
      targetDate: approval.originalDate,
      ...(args.signal ? { signal: args.signal } : {}),
      assertCurrent: () =>
        current(args) && item.selected && !item.disabled && valid(),
    });
    if (execution.status !== "completed") {
      traceTrigger(item.candidateId, { interactionReason: execution.reason });
      return stop(
        item.candidateId,
        "RETAINED_VALUE_UNCONFIRMED",
        `달력 선택 결과를 확인할 수 없어 후속 자동 기입을 중단했습니다. (${execution.reason})`,
      );
    }
  } catch {
    return stop(
      item.candidateId,
      "EXECUTION_FAILED",
      "달력 선택 중 페이지 동작 오류가 발생했습니다.",
    );
  }
  if (!current(args) || !dialogValueRetained(item, registry))
    return stop(
      item.candidateId,
      "RETAINED_VALUE_UNCONFIRMED",
      "달력 선택 후 값 또는 대상 상태를 확인할 수 없어 후속 자동 기입을 중단했습니다.",
    );
  return { ...written(item.candidateId), effect: "continue" };
}

function dayValueRetained(
  target: HTMLInputElement,
  approval: NonNullable<ReviewPlanItem["dayCalendarApproval"]>,
): boolean {
  // Without a declared notation the widget may pick any supported one;
  // the exact day is still required.
  return (
    canonicalDayCalendarValue(target.value, approval.targetFormat) ===
    approval.targetDate
  );
}

/**
 * Re-reads an approved calendar target after the page has settled and
 * confirms it is still the same connected input holding the approved date.
 */
export function calendarValueSettled(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): boolean {
  if (item.dialogDateApproval) return dialogValueRetained(item, registry);
  if (item.calendarUnitProbe) {
    const resolved = resolvedProbes.get(item);
    return !!resolved && calendarValueSettled(resolved, registry);
  }
  if (item.dayCalendarApproval) {
    const target = approvedDayTarget(item, registry);
    return (
      !!target &&
      target.isConnected &&
      revalidateDayCalendarApproval(item.dayCalendarApproval).status ===
        "valid" &&
      dayValueRetained(target, item.dayCalendarApproval)
    );
  }
  const target = approvedTarget(item, registry);
  return (
    !!target &&
    target.isConnected &&
    revalidateCalendarApproval(item.calendarApproval!).status === "valid" &&
    canonicalCalendarMonthValue(target, target.value) ===
      item.calendarApproval!.targetYearMonth
  );
}

async function executeApprovedDayCalendarWrite(
  args: ExecuteApprovedCalendarWriteArgs,
): Promise<ApprovedCalendarWriteExecution> {
  const { item } = args;
  const target = approvedDayTarget(item, args.registry);
  if (!target)
    return stop(
      item.candidateId,
      "NOT_APPROVED",
      "달력 대상, 프로필 연결 또는 별도 승인을 확인할 수 없습니다.",
    );
  const approval = item.dayCalendarApproval!;
  const valid = () =>
    revalidateDayCalendarApproval(approval).status === "valid";
  const retained = () => dayValueRetained(target, approval);
  if (!valid() || !current(args))
    return stop(item.candidateId, "STALE_TARGET", STALE);

  if (target.value) {
    if (retained())
      return {
        candidateId: item.candidateId,
        status: "skipped",
        outcome: "unchanged",
        code: "ALREADY_MATCHED",
        reason: "이미 같은 값이 입력되어 변경하지 않았습니다.",
        effect: "continue",
      };
    return stop(item.candidateId, "CONFLICT", CONFLICT);
  }

  if (!(await mayMutate(args)) || !valid())
    return stop(item.candidateId, "STALE_TARGET", STALE);

  try {
    const execution = await executeDayCalendarSelection({
      target,
      targetDate: approval.targetDate,
      ...(approval.targetFormat ? { targetFormat: approval.targetFormat } : {}),
      signal: args.signal,
      assertCurrent: () =>
        current(args) &&
        item.selected &&
        !item.disabled &&
        approvedDayTarget(item, args.registry) === target &&
        valid(),
      interactionDecisionProvider: args.interactionDecisionProvider,
      canonicalFieldKey: approval.profileFieldKey ?? "calendar-day",
    });
    if (execution.status !== "completed") {
      traceTrigger(item.candidateId, { interactionReason: execution.reason });
      return stop(
        item.candidateId,
        "RETAINED_VALUE_UNCONFIRMED",
        `달력 선택 결과를 확인할 수 없어 후속 자동 기입을 중단했습니다. (${execution.reason})`,
      );
    }
  } catch {
    return stop(
      item.candidateId,
      "EXECUTION_FAILED",
      "달력 선택 중 페이지 동작 오류가 발생했습니다.",
    );
  }

  if (!current(args) || !valid() || !retained())
    return stop(
      item.candidateId,
      "RETAINED_VALUE_UNCONFIRMED",
      "달력 선택 후 값 또는 대상 상태를 확인할 수 없어 후속 자동 기입을 중단했습니다.",
    );
  return { ...written(item.candidateId), effect: "continue" };
}

/** The month or day item a probed calendar resolved to, for settle checks. */
const resolvedProbes = new WeakMap<ReviewPlanItem, ReviewPlanItem>();

function approvedProbeTarget(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): HTMLInputElement | undefined {
  const probe = item.calendarUnitProbe;
  const direct = item.analysis?.valueBinding;
  if (
    !probe ||
    item.calendarApproval ||
    item.dayCalendarApproval ||
    item.dialogDateApproval ||
    item.analysis?.candidateId !== item.candidateId ||
    item.analysis.writePlan?.command !== "SELECT_DATE" ||
    direct?.type !== "DIRECT" ||
    direct.profileFieldKey !== probe.profileFieldKey ||
    item.profileValue !== probe.originalDate ||
    item.profileFieldKey !== probe.profileFieldKey ||
    item.profileEntryId !== probe.profileEntryId ||
    item.itemIndex !== probe.itemIndex
  )
    return undefined;
  const lookup = registry.lookupField(item.candidateId);
  if (
    lookup.status !== "blocked" ||
    lookup.reason !== "readonly" ||
    lookup.handle.kind !== "field" ||
    lookup.handle.elements.length !== 1 ||
    lookup.handle.elements[0] !== probe.target
  )
    return undefined;
  // The opener and field group approved at review must still be the ones shown.
  const surface = calendarUnitProbeSurfaceFor(probe.target);
  return surface?.opener === probe.opener && surface.popup === probe.popup
    ? probe.target
    : undefined;
}

/**
 * Opens the calendar once to read whether it is a month list or a day grid,
 * closes it, then runs the matching approved month or day selection. Nothing
 * is selected while the unit is unknown.
 */
async function executeProbedCalendarWrite(
  args: ExecuteApprovedCalendarWriteArgs,
): Promise<ApprovedCalendarWriteExecution> {
  const { item, registry } = args;
  const target = approvedProbeTarget(item, registry);
  if (!target)
    return stop(
      item.candidateId,
      "NOT_APPROVED",
      "달력 대상, 프로필 연결 또는 별도 승인을 확인할 수 없습니다.",
    );
  const probe = item.calendarUnitProbe!;
  if (!current(args)) return stop(item.candidateId, "STALE_TARGET", STALE);
  if (target.value) {
    const sameDay =
      canonicalDayCalendarValue(target.value, undefined) === probe.originalDate;
    const sameMonth =
      canonicalCalendarMonthValue(target, target.value) ===
      probe.originalDate.slice(0, 7);
    if (sameDay || sameMonth)
      return {
        candidateId: item.candidateId,
        status: "skipped",
        outcome: "unchanged",
        code: "ALREADY_MATCHED",
        reason: "이미 같은 값이 입력되어 변경하지 않았습니다.",
        effect: "continue",
      };
    return stop(item.candidateId, "CONFLICT", CONFLICT);
  }
  if (
    !(await mayMutate(args)) ||
    approvedProbeTarget(item, registry) !== target
  )
    return stop(item.candidateId, "STALE_TARGET", STALE);

  let unit: "month" | "day" | undefined;
  try {
    unit = await probeCalendarUnit({
      surface: { target, opener: probe.opener, popup: probe.popup },
      running: () => current(args) && item.selected && !item.disabled,
    });
  } catch {
    return stop(
      item.candidateId,
      "EXECUTION_FAILED",
      "달력을 여는 중 페이지 동작 오류가 발생했습니다.",
    );
  }
  if (!current(args)) return stop(item.candidateId, "STALE_TARGET", STALE);
  if (!unit || target.value)
    return stop(
      item.candidateId,
      "UNSUPPORTED_CONTROL",
      "달력을 열어 연월 또는 연월일 단위를 확인할 수 없어 후속 자동 기입을 중단했습니다.",
    );

  recordObservedCalendarUnit(target, unit);
  let resolved: ReviewPlanItem;
  try {
    const identity = {
      target,
      originalDate: probe.originalDate,
      ...(probe.profileFieldKey
        ? { profileFieldKey: probe.profileFieldKey }
        : {}),
      ...(probe.profileEntryId ? { profileEntryId: probe.profileEntryId } : {}),
      ...(probe.itemIndex !== undefined ? { itemIndex: probe.itemIndex } : {}),
      repeatRow: probe.repeatRow,
    };
    if (unit === "day") {
      const dayCalendarApproval = createDayCalendarApproval(identity);
      resolved = {
        ...item,
        calendarUnitProbe: undefined,
        dayCalendarApproval,
        profileValue: dayCalendarApproval.displayValue,
      };
    } else {
      const targetYearMonth = probe.originalDate.slice(0, 7);
      const calendarApproval = createCalendarApproval({
        ...identity,
        targetYearMonth,
      });
      resolved = {
        ...item,
        calendarUnitProbe: undefined,
        calendarApproval,
        profileValue: targetYearMonth,
      };
    }
  } catch {
    return stop(
      item.candidateId,
      "UNSUPPORTED_CONTROL",
      unit === "day"
        ? "연월일 달력을 확인했지만 대상과 소유권을 확인할 수 없어 후속 자동 기입을 중단했습니다."
        : "월 달력을 확인했지만 대상과 소유권을 확인할 수 없어 후속 자동 기입을 중단했습니다.",
    );
  }
  delete resolved.calendarUnitProbe;
  resolvedProbes.set(item, resolved);
  return executeApprovedCalendarWrite({ ...args, item: resolved });
}

export async function executeApprovedCalendarWrite(
  args: ExecuteApprovedCalendarWriteArgs,
): Promise<ApprovedCalendarWriteExecution> {
  const { item } = args;
  if (!item.selected || item.disabled || item.status === "unavailable")
    return stop(
      item.candidateId,
      "NOT_APPROVED",
      "달력 입력이 승인되지 않았습니다.",
    );

  if (item.dialogDateApproval) return executeApprovedDialogDateWrite(args);
  if (item.calendarUnitProbe) return executeProbedCalendarWrite(args);
  if (item.dayCalendarApproval) return executeApprovedDayCalendarWrite(args);

  const target = approvedTarget(item, args.registry);
  if (!target)
    return stop(
      item.candidateId,
      "NOT_APPROVED",
      "달력 대상, 프로필 연결 또는 별도 승인을 확인할 수 없습니다.",
    );

  const approval = item.calendarApproval!;
  if (revalidateCalendarApproval(approval).status !== "valid")
    return stop(item.candidateId, "STALE_TARGET", STALE);
  if (!current(args)) return stop(item.candidateId, "STALE_TARGET", STALE);

  if (target.value) {
    if (
      canonicalCalendarMonthValue(target, target.value) ===
      approval.targetYearMonth
    ) {
      return {
        candidateId: item.candidateId,
        status: "skipped",
        outcome: "unchanged",
        code: "ALREADY_MATCHED",
        reason: "이미 같은 값이 입력되어 변경하지 않았습니다.",
        effect: "continue",
      };
    }
    return stop(item.candidateId, "CONFLICT", CONFLICT);
  }

  if (!(await mayMutate(args)))
    return stop(item.candidateId, "STALE_TARGET", STALE);
  if (revalidateCalendarApproval(approval).status !== "valid")
    return stop(item.candidateId, "STALE_TARGET", STALE);

  const decisionProvider = args.interactionDecisionProvider
    ? async (request: Parameters<InteractionDecisionProvider>[0]) => {
        const response = await args.interactionDecisionProvider!(request);
        if (
          !(await mayMutate(args)) ||
          revalidateCalendarApproval(approval).status !== "valid" ||
          !item.selected ||
          item.disabled ||
          approvedTarget(item, args.registry) !== target
        ) {
          return {
            schemaVersion: 2 as const,
            snapshotId: request.snapshotId,
            status: "LLM_UNAVAILABLE" as const,
            mode: "GENERIC" as const,
            decisions: [],
          };
        }
        return response;
      }
    : undefined;

  try {
    const lookup = args.registry.lookupField(item.candidateId);
    const execution = await executeCalendarSelection({
      target,
      targetYearMonth: approval.targetYearMonth,
      allowControlReplacement:
        item.analysis?.mappingStatus === "LLM_SUGGESTED" &&
        "handle" in lookup &&
        lookup.handle.owner !== "legacy",
      interactionDecisionProvider: decisionProvider,
      canonicalFieldKey: approval.profileFieldKey ?? "calendar-month",
      assertCurrent: () =>
        current(args) &&
        item.selected &&
        !item.disabled &&
        approvedTarget(item, args.registry) === target &&
        revalidateCalendarApproval(approval).status === "valid",
      signal: args.signal,
    });
    if (execution.status !== "completed") {
      traceTrigger(item.candidateId, { interactionReason: execution.reason });
      return stop(
        item.candidateId,
        "RETAINED_VALUE_UNCONFIRMED",
        `달력 선택 결과를 확인할 수 없어 후속 자동 기입을 중단했습니다. (${execution.reason})`,
      );
    }
  } catch {
    return stop(
      item.candidateId,
      "EXECUTION_FAILED",
      "달력 선택 중 페이지 동작 오류가 발생했습니다.",
    );
  }

  if (
    !current(args) ||
    revalidateCalendarApproval(approval).status !== "valid" ||
    canonicalCalendarMonthValue(target, target.value) !==
      approval.targetYearMonth
  )
    return stop(
      item.candidateId,
      "RETAINED_VALUE_UNCONFIRMED",
      "달력 선택 후 값 또는 대상 상태를 확인할 수 없어 후속 자동 기입을 중단했습니다.",
    );
  return { ...written(item.candidateId), effect: "continue" };
}
