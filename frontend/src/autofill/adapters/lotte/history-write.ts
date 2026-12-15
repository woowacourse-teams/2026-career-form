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
import { writeLotteCertificate } from "./certificate-search";
import { writeLotteLanguage } from "./language-search";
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

/** 프로필 날짜(YYYY-MM-DD)를 화면의 8자리 날짜로. 일자가 없으면 쓰지 않는다. */
function dayTarget(value: string): string | undefined {
  const match = /^(\d{4})[-.](\d{2})[-.](\d{2})$/.exec(value.trim());
  return match ? `${match[1]}${match[2]}${match[3]}` : undefined;
}

export function lotteHistoryTarget(
  control: LotteHistoryControl,
  value: string,
): string | undefined {
  if (!value.trim()) return undefined;
  if (control.spec.kind === "month") return monthTarget(value);
  return control.spec.kind === "day" ? dayTarget(value) : value;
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

/**
 * 이력사항 칸은 모두 단계 드라이버다. 전공과 발행기관은 같은 행의 학교·자격명이
 * 채워진 뒤(2단계)에 확인한다.
 */
export function lotteHistoryStage(
  item: ReviewPlanItem,
  name: string | undefined,
): number | undefined {
  if (!isLotteHistoryDriver(item, name)) return undefined;
  return /^lotte\.(university\.\d+\.major|certificate\.\d+\.issuer|language\.\d+\.(score|acquisitionDate))$/.test(
    name ?? "",
  )
    ? 2
    : 1;
}

/**
 * 이번 패스에서 승인된 이력사항 드라이버의 프로필 값(칸 이름 → 값). 자격 검색 창은
 * 자격명과 발행기관을 한 번에 골라야 해서 자격명 드라이버가 같은 행 발행기관 값을 읽는다.
 */
let approvedValues = new Map<string, string>();

export function prepareLotteHistoryDrivers(
  drivers: readonly { item: ReviewPlanItem; domName: string | undefined }[],
): void {
  approvedValues = new Map(
    drivers.flatMap(({ item, domName }) =>
      domName && item.profileValue && isLotteHistoryDriver(item, domName)
        ? [[domName, item.profileValue] as const]
        : [],
    ),
  );
}

/**
 * 이번 실행에서 프로필 값으로 쓰거나 같다고 확인한 행의 학교명. 전공은 이 학교로만 고른다.
 * 사용자가 다른 학교를 고른 행에 프로필 전공을 쓰지 않기 위해서다.
 */
const confirmedSchools = new WeakMap<HTMLFieldSetElement, string>();

/**
 * 검색 칸: 학교는 학교만, 전공은 행에 쓰인 학교를 다시 고른 뒤 전공을 고른다. 자격명은
 * 같은 행의 승인된 발행기관과 함께 고른다. 발행기관은 혼자 고를 수 없다.
 */
function writeSearch(
  control: LotteHistoryControl,
  target: string,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const inRow = (key: string) =>
    lotteHistoryControls(control.rowElement.ownerDocument).find(
      (c) => c.rowElement === control.rowElement && c.key === key,
    )?.valueElement;
  if (control.group === "language") {
    const [test, score, date] = ["testName", "score", "acquisitionDate"].map(inRow);
    const sibling = (key: string) =>
      approvedValues.get(control.name.replace(/\.testName$/, `.${key}`));
    const scoreValue = sibling("score");
    const dateValue = sibling("acquisitionDate");
    return control.key === "testName" &&
      scoreValue &&
      test instanceof HTMLInputElement &&
      score instanceof HTMLInputElement &&
      date instanceof HTMLInputElement
      ? writeLotteLanguage(
          { row: control.rowElement, test, score, date },
          target,
          scoreValue,
          dateValue && dayTarget(dateValue),
          owned,
        )
      : Promise.resolve("failed");
  }
  if (control.group === "certificate") {
    const name = inRow("name");
    const issuerInput = inRow("issuer");
    const issuer = approvedValues.get(
      control.name.replace(/\.name$/, ".issuer"),
    );
    return control.key === "name" &&
      issuer &&
      name instanceof HTMLInputElement &&
      issuerInput instanceof HTMLInputElement
      ? writeLotteCertificate(
          { row: control.rowElement, name, issuer: issuerInput },
          target,
          issuer,
          owned,
        )
      : Promise.resolve("failed");
  }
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
  return school.value &&
    confirmedSchools.get(control.rowElement) === school.value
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

/** 검토: 화면 값이 프로필 값을 화면 형식(예: 6자리 년월)으로 바꾼 것과 같으면 같은 값이다. */
export function lotteHistorySameExistingValue(
  handle: FieldCandidateHandle,
  item: Pick<ReviewPlanItem, "analysis">,
  page: string,
  profile: string,
): boolean {
  const control = ownedLotteHistoryControl(handle);
  if (!control || !approved(control.spec, item.analysis)) return false;
  const target = lotteHistoryTarget(control, profile);
  return target !== undefined && page.trim() === target;
}

/** 결과 화면: 화면의 6자리 년월·8자리 날짜가 프로필 날짜와 같으면 같다. 날짜 칸이 아니면 undefined. */
export function lotteHistoryResultMatches(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  current: string,
  expected: string,
): boolean | undefined {
  const control = ownedLotteHistoryControl(handle);
  if (
    !control ||
    (control.spec.kind !== "month" && control.spec.kind !== "day") ||
    handle.candidateId !== item.candidateId ||
    !approved(control.spec, item.analysis)
  )
    return undefined;
  return lotteHistoryTarget(control, expected) === current;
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
  const school = control.spec.kind === "search" && control.key === "school";
  if (original === target) {
    if (school) confirmedSchools.set(control.rowElement, target);
    return "written";
  }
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
  if (control.spec.opener) {
    const result = await writeSearch(control, target, owned);
    if (school && result === "written")
      confirmedSchools.set(control.rowElement, target);
    return result;
  }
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
