import type { MatchedFieldAnalysis } from "../../api/types";
import type { FieldCandidateHandle } from "../../dom/types";
import type { ReviewPlanItem } from "../../review/review-plan";
import {
  lotteHistoryControls,
  lotteHistorySpec,
  lotteHistoryValue,
  ownedLotteHistoryControl,
  type LotteHistoryControl,
  type RowSpec,
} from "./history-controls";
import { writeLotteSchool } from "./school-search";
import { writeCustomSelect, type LotteWriteResult } from "./select";
import { lotteMutationAllowed, writeLotteText } from "./text";

function approved(
  spec: RowSpec,
  analysis: MatchedFieldAnalysis | undefined,
): boolean {
  const select = spec.kind === "select";
  const binding = analysis?.valueBinding;
  return (
    analysis?.mappingStatus === "ADAPTER_VERIFIED" &&
    analysis.interactionStatus === "READY" &&
    (analysis.autofillPolicy === "ALLOWED" ||
      analysis.autofillPolicy === "CONDITIONAL") &&
    analysis.writePlan?.command === (select ? "SELECT_OPTION" : "SET_TEXT") &&
    binding?.type === (select ? "LOOKUP" : "DIRECT") &&
    binding.profileFieldKey === spec.profile
  );
}

/** 프로필 날짜(YYYY-MM 또는 YYYY-MM-DD)를 화면의 6자리 년월로. */
function monthTarget(value: string): string | undefined {
  const match = /^(\d{4})[-.](\d{2})(?:[-.]\d{2})?$/.exec(value.trim());
  return match ? `${match[1]}${match[2]}` : undefined;
}

export function lotteHistoryTarget(
  control: LotteHistoryControl,
  value: string,
): string | undefined {
  if (!value.trim()) return undefined;
  return control.spec.kind === "month" ? monthTarget(value) : value;
}

export const isLotteHistoryHandle = (handle: FieldCandidateHandle) =>
  ownedLotteHistoryControl(handle) !== undefined;

export function isLotteHistoryDriver(
  item: ReviewPlanItem,
  name: string | undefined,
): boolean {
  const spec = lotteHistorySpec(name);
  return !!spec && approved(spec, item.analysis);
}

/** 이력사항 칸은 모두 단계 드라이버다. 전공은 같은 행의 학교가 채워진 뒤(2단계)에 고른다. */
export function lotteHistoryStage(
  item: ReviewPlanItem,
  name: string | undefined,
): number | undefined {
  if (!isLotteHistoryDriver(item, name)) return undefined;
  return /^lotte\.university\.\d+\.major$/.test(name ?? "") ? 2 : 1;
}

/** 검색 칸: 학교는 학교만, 전공은 행에 쓰인 학교를 다시 고른 뒤 전공을 고른다. */
function writeSearch(
  control: LotteHistoryControl,
  target: string,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const inRow = (key: string) =>
    lotteHistoryControls(control.rowElement.ownerDocument).find(
      (c) => c.rowElement === control.rowElement && c.key === key,
    )?.valueElement;
  const school = inRow("school");
  const major = inRow("major");
  if (
    !(school instanceof HTMLInputElement) ||
    !(major instanceof HTMLInputElement)
  )
    return Promise.resolve("failed");
  const row = { row: control.rowElement, school, major };
  if (control.key === "school")
    return writeLotteSchool(row, target, undefined, owned);
  return school.value
    ? writeLotteSchool(row, school.value, target, owned)
    : Promise.resolve("failed");
}

/** 선택 칸의 안내 문구(값과 글자가 같은 선택지)는 빈 칸이다. */
export function prefersLotteHistoryProfileValue(
  handle: FieldCandidateHandle,
  analysis: MatchedFieldAnalysis,
): boolean {
  const control = ownedLotteHistoryControl(handle);
  return (
    !!control &&
    control.spec.kind === "select" &&
    approved(control.spec, analysis) &&
    lotteHistoryValue(control) === ""
  );
}

export function lotteHistoryRetained(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): boolean {
  const control = ownedLotteHistoryControl(handle);
  if (!control || !approved(control.spec, item.analysis)) return false;
  const target = lotteHistoryTarget(control, item.profileValue ?? "");
  return target !== undefined && lotteHistoryValue(control) === target;
}

export async function writeLotteHistory(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  currentRun: () => boolean,
  beforeMutation?: () => Promise<boolean>,
): Promise<LotteWriteResult> {
  const control = ownedLotteHistoryControl(handle);
  if (!control || !approved(control.spec, item.analysis)) return "failed";
  const value = item.profileValue;
  const target = lotteHistoryTarget(control, value ?? "");
  if (!target) return "failed";
  const original = lotteHistoryValue(control);
  if (original === target) return "written";
  if (original !== "") return "failed";
  const document = handle.elements[0].ownerDocument;
  const url = document.URL;
  const owned = () =>
    currentRun() &&
    document.URL === url &&
    item.profileValue === value &&
    item.selected &&
    !item.disabled &&
    item.candidateId === handle.candidateId &&
    ownedLotteHistoryControl(handle) !== undefined;
  if (!(await lotteMutationAllowed(owned, beforeMutation))) return "failed";
  if (control.spec.kind === "search")
    return writeSearch(control, target, owned);
  if (control.select) {
    const result = await writeCustomSelect(control.select, target, owned);
    return result === "written" && !lotteHistoryRetained(handle, item)
      ? "failed"
      : result;
  }
  const input = control.valueElement;
  return input && (await writeLotteText(input, target, owned))
    ? "written"
    : "failed";
}
