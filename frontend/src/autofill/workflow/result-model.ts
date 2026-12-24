import { recordOf } from "./row-save-fields";
import type { FieldCandidateHandle } from "../dom/types";
import type { Profile, RepeatedProfileCategoryId } from "../../profile/model";
import { PROFILE_CATEGORIES } from "../../profile/field-definitions";
import type { EmptyRequiredField } from "../adapters/workflow";
import type { ReviewPlanItem } from "../review/review-plan";
import type { ApprovedWriteResult } from "../write/executor";
import type { WriteFailureCode } from "../write/failure";
import { progressCategory, type WriteProgress } from "./progress-model";
import { savedResultValues } from "./result-preview";
import { isSkippedByApproval } from "./workflow-model";
import { matchesResultValue } from "./result-value-match";
import { resultFieldLabel } from "./result-label";
import { nativeRetainedValueMatches } from "../policy/native-form-write";
import { genericReasonText } from "../generic/grade-reason-text";
import { GENERIC_SECTION_FAILURE } from "../generic/section-failure";
import {
  GENERIC_STRUCTURE_BLOCKED_REASON,
  STAGE_KEY_MISMATCH,
} from "../generic/structure-context";

export interface ResultModelInput {
  reviewItems: readonly ReviewPlanItem[];
  results: readonly ApprovedWriteResult[];
  progress?: readonly WriteProgress[];
  profile?: Profile;
  wasWritten?(candidateId: string): boolean;
  progressIdFor?(candidateId: string): string | undefined;
  progressStateFor?(progressId: string): boolean;
  fieldStateFor?(
    candidateId: string,
  ):
    | { visible: boolean; value: string; handle?: FieldCandidateHandle }
    | undefined;
  /** Rows the extension registered with the site's row save button. */
  savedRowKeys?: ReadonlySet<string>;
  /** Empty required fields read from the page itself. */
  emptyRequired?: readonly EmptyRequiredField[];
}
export interface ResultModel {
  completed: WriteProgress[];
  pending: {
    id: string;
    item?: ReviewPlanItem;
    reason: string;
    written: boolean;
    failureCode?: WriteFailureCode;
    /** Replaces the standard guidance sentence for this row. */
    detail?: string;
  }[];
  skipped: { id: string; item: ReviewPlanItem; reason: string }[];
}
function pendingReason(item: ReviewPlanItem): string {
  if (item.status === "conflict") return "기존 값과 다름";
  // A retained native row whose page value differs from its matched entry.
  if (
    item.status === "unavailable" &&
    item.itemIndex !== undefined &&
    item.currentValue.trim()
  )
    return "기존 값과 다름";
  // Held back by its grade: nothing failed, the applicant only has to check it.
  if (
    item.genericGrade === "REVIEW" &&
    item.genericReasonCode !== "OPTION_VALUE_UNMATCHED"
  )
    return "값 확인 필요";
  if (
    item.status === "needs-review" ||
    /선택|반복|후보/.test(item.reason) ||
    /^(SELECT_|CHECK_)/.test(item.analysis?.writePlan?.command ?? "")
  )
    return "선택 필요";
  return "입력 못함";
}

const SECTION_FAILURE_CODES: ReadonlySet<string> = new Set(
  Object.values(GENERIC_SECTION_FAILURE),
);

/**
 * The analysis failed for this field, or the model linked it to a profile key
 * of another row stage: a real failure, not "unsupported".
 */
function analysisFailed(item: ReviewPlanItem): boolean {
  if (item.genericGrade !== "BLOCKED" || item.hiddenFromReview) return false;
  const code = item.genericReasonCode;
  if (code === GENERIC_STRUCTURE_BLOCKED_REASON)
    return item.reason.includes(STAGE_KEY_MISMATCH);
  return code !== undefined && SECTION_FAILURE_CODES.has(code);
}

function gradeDetail(item: ReviewPlanItem): string | undefined {
  if (!item.genericGrade || item.genericGrade === "AUTO") return undefined;
  return item.genericReasonCode
    ? genericReasonText(item.genericReasonCode)
    : item.reason || undefined;
}

/** A row of this item's repeated section was registered by the extension. */
function inSavedSection(
  item: ReviewPlanItem,
  savedRowKeys: ReadonlySet<string> | undefined,
): boolean {
  const key = recordOf(item)?.key;
  if (!key || !savedRowKeys?.size) return false;
  const section = key.slice(0, key.lastIndexOf("#") + 1);
  return [...savedRowKeys].some((saved) => saved.startsWith(section));
}

const UNPLACED_ENTRY = "unplaced:";

/** A pending row for a stored entry that has no field on the page. */
export function isUnplacedEntry(id: string): boolean {
  return id.startsWith(UNPLACED_ENTRY);
}

/**
 * Generic path: the stored entries of a repeated profile section past the
 * rows the page gave it. The rows took entries 0..n-1 in order, so entries
 * n.. are listed without a field. A box refilled from a later entry (row
 * save) does not start at 0 and lists nothing.
 */
function unplacedEntries(
  items: Iterable<ReviewPlanItem>,
  profile: Profile | undefined,
): ResultModel["pending"] {
  if (!profile) return [];
  const placed = new Map<string, Set<number>>();
  for (const item of items) {
    const key =
      item.analysis?.valueBinding?.profileFieldKey ?? item.profileFieldKey;
    if (!item.genericGrade || item.itemIndex === undefined || !key) continue;
    const section = key.split(".").slice(0, 2).join(".");
    placed.set(section, (placed.get(section) ?? new Set()).add(item.itemIndex));
  }
  return [...placed].flatMap(([key, indices]) => {
    const [categoryId, sectionId] = key.split(".");
    const category = PROFILE_CATEGORIES.find(({ id }) => id === categoryId);
    const section = category?.repeatable
      ? category.sections.find(({ id }) => id === sectionId)
      : undefined;
    const rows = indices.size;
    if (!section || [...indices].some((index) => index < 0 || index >= rows))
      return [];
    return profile[categoryId as RepeatedProfileCategoryId]
      .filter((entry) => entry.sectionId === sectionId)
      .slice(rows)
      .map((_, offset) => {
        const index = rows + offset;
        const id = `${UNPLACED_ENTRY}${key}:${index}`;
        return {
          id,
          reason: "입력 못함",
          written: false,
          detail: "입력 불가(이 항목을 넣을 칸 없음)",
          item: {
            candidateId: id,
            fieldLabel: `${section.label} (${index + 1})`,
            profileFieldKey: key,
            itemIndex: index,
            currentValue: "",
            previewValue: "",
            status: "unavailable" as const,
            selected: false,
            disabled: true,
            revealed: false,
            reason: "",
          },
        };
      });
  });
}

const valuelessItem = (
  candidateId: string,
  fieldLabel: string,
): ReviewPlanItem => ({
  candidateId,
  fieldLabel,
  currentValue: "",
  previewValue: "",
  status: "unavailable",
  selected: false,
  disabled: true,
  revealed: false,
  reason: "",
});

export function buildResultModel(input: ResultModelInput): ResultModel {
  const {
    reviewItems,
    results,
    profile,
    progress,
    wasWritten,
    progressIdFor,
    progressStateFor,
    fieldStateFor,
    savedRowKeys,
    emptyRequired = [],
  } = input;
  const items = new Map(reviewItems.map((item) => [item.candidateId, item]));
  const resultsById = new Map(
    results.map((result) => [result.candidateId, result]),
  );
  const ledger =
    progress ??
    results.map((result) => {
      const item = items.get(result.candidateId);
      return {
        id: result.candidateId,
        candidateId: result.candidateId,
        label: item ? resultFieldLabel(item) : "입력 필드",
        category: item ? progressCategory(item) : "기타 항목",
        status: result.status,
        ...(result.status === "skipped" && result.failureCode
          ? { failureCode: result.failureCode }
          : {}),
      };
    });
  const entries = new Map<string, WriteProgress>(
    ledger.map((entry) => [entry.id, entry]),
  );
  const completed = new Map(
    [...entries].filter(
      ([, entry]) => entry.status === "written" && !entry.unchanged,
    ),
  );
  const pending: ResultModel["pending"] = [];
  const skipped: ResultModel["skipped"] = [];
  const handled = new Set<string>();
  const stableIdFor = (id: string) =>
    progressIdFor ? (progressIdFor(id) ?? `unrecorded:${id}`) : id;
  for (const item of items.values()) {
    const id = item.candidateId;
    const stableId = stableIdFor(id);
    handled.add(stableId);
    const entry = entries.get(stableId);
    const result = resultsById.get(id);
    const recorded =
      wasWritten?.(id) ??
      (progress ? entry?.status === "written" : result?.status === "written");
    const written =
      !!recorded &&
      (entry?.status === "written" || result?.status === "written");
    const saved = savedResultValues(item, profile);
    const live = fieldStateFor?.(id);
    const current = live?.value ?? item.currentValue;
    const matches =
      saved.length === 1 &&
      matchesResultValue(item, current, saved[0].value, live?.handle);
    const recoveredRetry =
      entry?.retryRecovered &&
      written &&
      live?.visible === true &&
      matches &&
      progressStateFor?.(stableId) === true;
    const failureCode =
      result?.status === "skipped" && !isSkippedByApproval(result)
        ? (result.failureCode ??
          (entry?.status === "skipped" ? entry.failureCode : undefined))
        : !result && entry?.status === "skipped"
          ? entry.failureCode
          : undefined;
    const skip = (reason: string) => {
      completed.delete(stableId);
      skipped.push({ id, item, reason });
    };
    const review = (
      reason: string,
      failureCode?: WriteFailureCode,
      detail?: string,
    ) => {
      completed.delete(stableId);
      pending.push({
        id,
        item,
        reason,
        written: written && !entry?.unchanged,
        ...(failureCode ? { failureCode } : {}),
        ...(detail ? { detail } : {}),
      });
    };
    if (live?.visible === false) {
      skip("현재 표시되지 않는 항목");
    } else if (item.addressManualReason) {
      review("입력 결과 확인", undefined, item.addressManualReason);
    } else if (analysisFailed(item)) {
      review("입력 못함", undefined, gradeDetail(item));
    } else if (!saved.length && item.failureCode !== "STRUCTURE_UNVERIFIED") {
      skip(
        item.profileFieldKey ||
          item.analysis?.profileFieldKey ||
          item.analysis?.valueBinding
          ? "등록된 정보 없음"
          : "자동 입력 미지원",
      );
    } else if (
      item.status === "unavailable" &&
      !written &&
      item.itemIndex !== undefined &&
      live?.handle &&
      saved.length === 1 &&
      nativeRetainedValueMatches(
        live.handle,
        saved[0].value,
        item.searchLanguage,
      )
    ) {
      skip("기존 값 유지");
    } else if (
      matches &&
      (failureCode === "SEARCH_SELECTION_UNVERIFIED" ||
        failureCode === "VALUE_MATCH_UNRECORDED")
    ) {
      review("입력 결과 확인", failureCode);
    } else if (
      (failureCode ?? item.failureCode) &&
      !recoveredRetry &&
      !(
        (failureCode === "ROW_SEARCH_UNCONFIRMED" ||
          failureCode === "ROW_DRIVER_UNCONFIRMED") &&
        entry?.unchanged &&
        matches
      )
    ) {
      review("입력 못함", failureCode ?? item.failureCode);
    } else if (entry?.unchanged && matches) {
      skip("기존 값 유지");
    } else if (item.status === "conflict" && !written && !matches) {
      review("기존 값과 다름");
    } else if (
      result?.status === "skipped" &&
      !isSkippedByApproval(result) &&
      !recoveredRetry
    ) {
      review("입력 못함", result.failureCode ?? entry?.failureCode);
    } else if (written && inSavedSection(item, savedRowKeys)) {
      // The site moved this saved row into its list and emptied the entry
      // fields; the written value now lives in the registered row. A later
      // pass may number the emptied area as the next row, so the section counts.
    } else if (written) {
      const uncertain =
        item.status === "needs-review" ||
        item.analysis?.mappingStatus === "LLM_SUGGESTED";
      if (
        (fieldStateFor && !live) ||
        (live && !matches) ||
        progressStateFor?.(stableId) === false ||
        (uncertain &&
          (!live ||
            !matches ||
            (item.analysis?.mappingStatus !== "ADAPTER_VERIFIED" &&
              item.analysis?.mappingStatus !== "LLM_SUGGESTED")))
      )
        review("입력 결과 확인");
    } else if (matches) {
      skip("기존 값 유지");
    } else {
      const code = entry?.status === "skipped" ? entry.failureCode : undefined;
      review(pendingReason(item), code, code ? undefined : gradeDetail(item));
    }
  }
  for (const result of resultsById.values()) {
    if (
      items.has(result.candidateId) ||
      result.status !== "skipped" ||
      isSkippedByApproval(result)
    )
      continue;
    const stableId = stableIdFor(result.candidateId);
    handled.add(stableId);
    completed.delete(stableId);
    pending.push({
      id: result.candidateId,
      reason: "입력 못함",
      written: false,
      ...(result.failureCode ? { failureCode: result.failureCode } : {}),
    });
  }
  for (const entry of entries.values()) {
    if (handled.has(entry.id)) continue;
    if (entry.status === "written" && progressStateFor?.(entry.id) !== false)
      continue;
    // An earlier pass filled this row and the extension saved it; the site
    // then emptied the entry fields, so the value lives in the saved row.
    if (
      entry.status === "written" &&
      entry.recordKey &&
      savedRowKeys?.has(entry.recordKey)
    )
      continue;
    completed.delete(entry.id);
    const id = `progress:${entry.id}`;
    pending.push({
      id,
      written: entry.status === "written" && !entry.unchanged,
      reason: entry.status === "written" ? "입력 결과 확인" : "입력 못함",
      ...(entry.status === "skipped" && entry.failureCode
        ? { failureCode: entry.failureCode }
        : {}),
      item: valuelessItem(id, entry.label),
    });
  }
  pending.push(...unplacedEntries(items.values(), profile));
  const reported = pending.flatMap(({ id }) => {
    const handle = fieldStateFor?.(id)?.handle;
    return [...(handle?.elements ?? []), ...(handle?.customElements ?? [])];
  });
  emptyRequired.forEach(({ label, element }, index) => {
    if (reported.some((own) => own.contains(element))) return;
    // Like other rows without a collected field, it has no position to go to.
    const id = `progress:required-${index}`;
    pending.push({
      id,
      written: false,
      reason: "입력 못함",
      detail: "비어 있는 필수 칸이에요. 직접 입력해 주세요.",
      item: valuelessItem(id, label),
    });
  });
  return {
    completed: [...completed.values()],
    pending: mergeSameControl(pending, fieldStateFor),
    skipped,
  };
}

// Least to most actionable: a failed write tells the user to act, a result to
// confirm only asks for a look.
const REASON_ACTIONABILITY = [
  "입력 결과 확인",
  "기존 값과 다름",
  "선택 필요",
  "입력 못함",
];

/**
 * Review items are collected per scan, so one control can be reviewed twice
 * under different candidate ids. Keep the most actionable row per control.
 */
function mergeSameControl(
  pending: ResultModel["pending"],
  fieldStateFor: ResultModelInput["fieldStateFor"],
): ResultModel["pending"] {
  if (!fieldStateFor) return pending;
  const rowOfControl = new Map<Element, number>();
  const merged: ResultModel["pending"] = [];
  for (const entry of pending) {
    const handle = entry.id.startsWith("progress:")
      ? undefined
      : fieldStateFor(entry.id)?.handle;
    const control = handle?.elements[0] ?? handle?.customElements?.[0];
    const at = control ? rowOfControl.get(control) : undefined;
    if (at === undefined) {
      if (control) rowOfControl.set(control, merged.length);
      merged.push(entry);
    } else if (
      REASON_ACTIONABILITY.indexOf(entry.reason) >
      REASON_ACTIONABILITY.indexOf(merged[at].reason)
    ) {
      merged[at] = entry;
    }
  }
  return merged;
}

// These skipped items are not left empty: the page already holds the value,
// or the field is not on screen.
const NOT_UNFILLED_REASONS = new Set([
  "기존 값 유지",
  "현재 표시되지 않는 항목",
]);

/**
 * Candidate ids of fields the user still has to fill. A pending item keeps its
 * mark even with a value; a skipped one with a value (a site default) does not.
 */
export function unfilledCandidateIds(
  model: ResultModel,
  valueOf: (id: string) => string | undefined = () => undefined,
  options: { pendingOnly?: boolean } = {},
): string[] {
  // A stored entry without a field has nothing on the page to mark.
  const pending = model.pending
    .map(({ id }) => id)
    .filter((id) => !isUnplacedEntry(id));
  if (options.pendingOnly) return pending;
  return [
    ...pending,
    ...model.skipped
      .filter(
        ({ id, reason }) =>
          !NOT_UNFILLED_REASONS.has(reason) && !valueOf(id)?.trim(),
      )
      .map(({ id }) => id),
  ];
}

export type SkippedEntry = ResultModel["skipped"][number];

export interface ProfileGroups {
  /** Fields the extension has no profile item for. */
  notInProfile: SkippedEntry[];
  /** Fields linked to a profile item the user has not filled in. */
  profileUnset: SkippedEntry[];
}

/**
 * Skipped fields without a saved value, split by why. A control already shown
 * as pending or hidden from review is left out, and one control counts once.
 */
export function profileGroups(
  model: ResultModel,
  fieldStateFor?: ResultModelInput["fieldStateFor"],
): ProfileGroups {
  const controlOf = (id: string) => {
    const handle = fieldStateFor?.(id)?.handle;
    return handle?.elements[0] ?? handle?.customElements?.[0];
  };
  const taken = new Set<Element>();
  for (const { id } of model.pending) {
    const control = id.startsWith("progress:") ? undefined : controlOf(id);
    if (control) taken.add(control);
  }
  for (const { candidateId } of model.completed) {
    const control = candidateId ? controlOf(candidateId) : undefined;
    if (control) taken.add(control);
  }
  for (const { id, reason } of model.skipped) {
    const control = reason === "기존 값 유지" ? controlOf(id) : undefined;
    if (control) taken.add(control);
  }
  const groups: ProfileGroups = { notInProfile: [], profileUnset: [] };
  for (const entry of model.skipped) {
    if (entry.item.hiddenFromReview) continue;
    const group =
      entry.reason === "자동 입력 미지원"
        ? groups.notInProfile
        : entry.reason === "등록된 정보 없음"
          ? groups.profileUnset
          : undefined;
    if (!group) continue;
    const control = controlOf(entry.id);
    if (control) {
      if (taken.has(control)) continue;
      taken.add(control);
    }
    group.push(entry);
  }
  return groups;
}
