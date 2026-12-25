import type { MatchedFieldAnalysis } from "../../api/types";
import type { FieldCandidateHandle } from "../../dom/types";
import type { ReviewPlanItem } from "../../review/review-plan";
import {
  lotteHistoryControls,
  lotteHistorySpec,
  lotteHistoryValue,
  lotteRowGroup,
  ownedLotteHistoryControl,
  type LotteHistoryControl,
  type RowSpec,
} from "./history-controls";
import {
  sameCertificateIssuer,
  sameCertificateName,
  writeLotteCertificate,
} from "./certificate-search";
import { sameLanguageGrade, writeLotteLanguage } from "./language-search";
import { writeLotteSchool, type LotteMajors } from "./school-search";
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

/** 만 원 단위 숫자. 자릿수 쉼표만 떼고, 단위나 범위를 적은 값은 쓰지 않는다. */
function amountTarget(value: string): string | undefined {
  const digits = value.trim().replaceAll(",", "");
  return /^\d+$/.test(digits) ? digits : undefined;
}

export function lotteHistoryTarget(
  control: LotteHistoryControl,
  value: string,
): string | undefined {
  if (!value.trim()) return undefined;
  if (control.spec.kind === "month") return monthTarget(value);
  if (control.spec.kind === "amount") return amountTarget(value);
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

/** 이력사항 칸은 모두 단계 드라이버다. 칸 명세의 stage가 없으면 1단계다. */
export function lotteHistoryStage(
  item: ReviewPlanItem,
  name: string | undefined,
): number | undefined {
  const spec = lotteHistorySpec(name);
  return spec && approved(spec, item.analysis) ? (spec.stage ?? 1) : undefined;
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
 * 학교 칸 드라이버가 마지막으로 프로필 값으로 쓰거나 같다고 확인한 행의 학교명. 학교 칸을
 * 다시 확인할 때마다 지우고 성공할 때만 남긴다. 전공은 이 학교로만 고른다. 사용자가 다른
 * 학교를 고른 행에 프로필 전공을 쓰지 않기 위해서다.
 */
const confirmedSchools = new WeakMap<HTMLFieldSetElement, string>();

const isCertificateName = (control: LotteHistoryControl) =>
  control.group === "certificate" && control.key === "name";

const isLanguageScore = (control: LotteHistoryControl) =>
  control.group === "language" && control.key === "score";

/**
 * 화면 값이 목표 값과 같은지. 자격명은 괄호 안팎 순서만 다른 이름도, 발행기관은 사이트가
 * 함께 적은 옛 이름과 같은 이름도, 어학 등급은 `줄임말(전체 이름)` 표기도 같다.
 */
function shows(control: LotteHistoryControl, page: string, target: string) {
  if (isCertificateName(control)) return sameCertificateName(page, target);
  if (control.group === "certificate" && control.key === "issuer")
    return sameCertificateIssuer(page, target);
  if (isLanguageScore(control)) return sameLanguageGrade(page, target);
  return page === target;
}

const isLanguageKey = (control: LotteHistoryControl) =>
  control.group === "language" && control.key === "language";

/**
 * 검색 칸: 학교는 학교만, 전공은 행에 쓰인 학교를 다시 고른 뒤 전공을 고른다. 검색 창은 넣을 때 행의
 * 모든 전공을 바꾸므로, 화면에 있던 다른 전공도 함께 다시 고른다. 자격명은
 * 같은 행의 승인된 발행기관과, 시험명은 같은 행의 언어·점수·취득일과 함께 고른다.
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
    const [language, test, score, date] = [
      "language",
      "testName",
      "score",
      "acquisitionDate",
    ].map(inRow);
    const sibling = (key: string) =>
      approvedValues.get(control.name.replace(/\.testName$/, `.${key}`));
    const languageLabel = sibling("language");
    const scoreValue = sibling("score");
    const dateValue = sibling("acquisitionDate");
    if (
      control.key !== "testName" ||
      !languageLabel ||
      !scoreValue ||
      !(language instanceof HTMLInputElement) ||
      !(test instanceof HTMLInputElement) ||
      !(score instanceof HTMLInputElement) ||
      !(date instanceof HTMLInputElement)
    )
      return Promise.resolve("failed");
    return writeLotteLanguage(
      { row: control.rowElement, language, test, score, date },
      languageLabel,
      target,
      scoreValue,
      dateValue && dayTarget(dateValue),
      owned,
    );
  }
  if (control.group === "certificate") {
    const name = inRow("name");
    const issuerInput = inRow("issuer");
    const details = ["acquisitionDate", "registrationNo"]
      .map(inRow)
      .filter((input) => input instanceof HTMLInputElement);
    const issuer = approvedValues.get(
      control.name.replace(/\.name$/, ".issuer"),
    );
    return control.key === "name" &&
      issuer &&
      name instanceof HTMLInputElement &&
      issuerInput instanceof HTMLInputElement
      ? writeLotteCertificate(
          { row: control.rowElement, name, issuer: issuerInput, details },
          target,
          issuer,
          owned,
        )
      : Promise.resolve("failed");
  }
  const search = lotteRowGroup(control.group).school;
  const school = inRow("school");
  if (!search || !(school instanceof HTMLInputElement))
    return Promise.resolve("failed");
  if (control.key === "school")
    return writeLotteSchool(control.rowElement, search, target, {}, owned);
  const majors: LotteMajors = {
    major: inRow("major")?.value,
    secondMajor: inRow("secondMajor")?.value,
    minor: inRow("minor")?.value,
    [control.key]: target,
  };
  // 사이트는 주전공을 고른 뒤에 복수전공과 부전공을 보여 준다.
  return majors.major &&
    school.value &&
    confirmedSchools.get(control.rowElement) === school.value
    ? writeLotteSchool(control.rowElement, search, school.value, majors, owned)
    : Promise.resolve("failed");
}

/** 선택 칸의 안내 문구(값과 글자가 같은 선택지)와 숫자 칸의 기본값 0은 빈 칸이다. */
export function prefersLotteHistoryProfileValue(
  handle: FieldCandidateHandle,
  analysis: MatchedFieldAnalysis,
): boolean {
  const control = ownedLotteHistoryControl(handle);
  return (
    !!control &&
    (control.spec.kind === "select" || control.spec.kind === "amount") &&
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
  return target !== undefined && shows(control, page.trim(), target);
}

/**
 * 결과 화면: 화면의 6자리 년월·8자리 날짜·숫자가 프로필 값과 같으면 같다. 자격 검색 값과 어학
 * 등급은 표기만 다른 같은 값도 같다. 그 밖의 칸은 undefined.
 */
export function lotteHistoryResultMatches(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  current: string,
  expected: string,
): boolean | undefined {
  const control = ownedLotteHistoryControl(handle);
  if (
    !control ||
    handle.candidateId !== item.candidateId ||
    !approved(control.spec, item.analysis)
  )
    return undefined;
  if (
    (control.group === "certificate" && control.spec.opener) ||
    isLanguageScore(control)
  )
    return shows(control, current, expected);
  if (!["month", "day", "amount"].includes(control.spec.kind))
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
  return target !== undefined && shows(control, lotteHistoryValue(control), target);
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
  // 언어는 시험명 단계가 고른다. 여기서는 행에 남은 언어 이름만 확인한다.
  if (isLanguageKey(control))
    return shows(control, original, target) ? "written" : "failed";
  const school = control.spec.kind === "search" && control.key === "school";
  if (school) confirmedSchools.delete(control.rowElement);
  if (shows(control, original, target)) {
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
