import { addressVerification } from "../../../profile/address";
import type { Profile } from "../../../profile/model";
import {
  addressWithoutRoadReference,
  type AddressIdentity,
} from "../../address/match";
import { writtenAddressMatchesProfile } from "../../address/profile-address-check";
import type { FieldAnalysis, MatchedFieldAnalysis } from "../../api/types";
import type { FieldCandidateHandle } from "../../dom/types";
import { resolveValueBinding } from "../../profile/value-binding";
import type { ReviewPlanItem } from "../../review/review-plan";
import { waitFor } from "../hplace/v1-basic-write";
import {
  isLotteServiceKey,
  lotteAddressInputs,
  lotteServiceSelected,
  lottePersonalName,
  lottePersonalSpec,
  lottePersonalSpecs,
  lottePersonalValue,
  ownedLottePersonalControl,
  type LottePersonalKey,
} from "./personal-controls";
import { writeCustomSelect, type LotteWriteResult } from "./select";
import { lotteMutationAllowed, setNativeValue, writeLotteText } from "./text";

const commands = {
  text: "SET_TEXT",
  date: "SET_TEXT",
  address: "SET_TEXT",
  select: "SELECT_OPTION",
  radio: "CHECK_RADIO",
} as const;

const militaryStatus = "military.military.militaryStatus";

/**
 * 화면은 복무 형태와 미필·면제를 한 칸에 둔다. 프로필에 병역구분이 없으면 같은 규칙 표에서 병역을
 * 찾는다. 표에 없는 병역은 고르지 않고 결과 화면에 그 값과 함께 나온다.
 */
export function withLotteMilitaryStatus(
  analysis: FieldAnalysis,
  handle: FieldCandidateHandle | undefined,
  profile: Profile,
): FieldAnalysis {
  const binding =
    analysis.matchType === "MATCH" ? analysis.valueBinding : undefined;
  if (
    !handle ||
    binding?.type !== "LOOKUP" ||
    ownedLottePersonalControl(handle)?.key !== "militaryType" ||
    resolveValueBinding(profile, {
      type: "DIRECT",
      profileFieldKey: binding.profileFieldKey,
    }).status !== "missing"
  )
    return analysis;
  return {
    ...analysis,
    valueBinding: { ...binding, profileFieldKey: militaryStatus },
  } as FieldAnalysis;
}

function approved(
  key: LottePersonalKey,
  item: Pick<ReviewPlanItem, "analysis">,
): boolean {
  const spec = lottePersonalSpec(key);
  const analysis = item.analysis;
  const binding = analysis?.valueBinding;
  if (
    analysis?.mappingStatus !== "ADAPTER_VERIFIED" ||
    analysis.interactionStatus !== "READY" ||
    (analysis.autofillPolicy !== "ALLOWED" &&
      analysis.autofillPolicy !== "CONDITIONAL") ||
    analysis.writePlan?.command !== commands[spec.kind]
  )
    return false;
  if (key === "englishName")
    return (
      binding?.type === "DERIVED" &&
      binding.recipe === "ENGLISH_FULL_NAME_FAMILY_FIRST"
    );
  if (key === "disability")
    return (
      binding?.type === "DERIVED" &&
      binding.recipe === "BOOLEAN_YN" &&
      binding.profileFieldKey === lottePersonalSpecs.disability.profile
    );
  if (
    !binding ||
    !("profile" in spec) ||
    (binding.profileFieldKey !== spec.profile &&
      !(key === "militaryType" && binding.profileFieldKey === militaryStatus))
  )
    return false;
  return spec.kind === "date" || spec.kind === "address"
    ? binding.type === "DIRECT"
    : binding.type === "LOOKUP";
}

/** 프로필 날짜(YYYY-MM-DD)를 화면의 8자리 날짜로. 일자가 없으면 쓰지 않는다. */
function dateTarget(value: string): string | undefined {
  const match = /^(\d{4})[-.](\d{2})[-.](\d{2})$/.exec(value.trim());
  return match ? `${match[1]}${match[2]}${match[3]}` : undefined;
}

export function lottePersonalTarget(
  key: LottePersonalKey,
  value: string,
): string | undefined {
  if (!value.trim()) return undefined;
  const spec = lottePersonalSpec(key);
  if (spec.kind === "date") return dateTarget(value);
  // 사이트의 주소 창은 괄호 안 법정동을 뺀 도로명주소를 넣는다.
  if (key === "address") return addressWithoutRoadReference(value);
  if (spec.kind === "radio")
    return (Object.values(spec.options) as string[]).includes(value)
      ? value
      : undefined;
  return value;
}

/** 영문이름은 화면이 대문자로 바꿀 수 있어 대소문자를, 주소는 괄호 안 법정동을 가리지 않는다. */
function shows(key: LottePersonalKey, shown: string, target: string): boolean {
  if (key === "address") return addressWithoutRoadReference(shown) === target;
  return key === "englishName"
    ? shown.toUpperCase() === target.toUpperCase()
    : shown === target;
}

/**
 * 선택 칸의 안내 문구(값과 글자가 같은 선택지, 예: "군별")는 검토 화면이 기존 값으로
 * 읽는다. 빈 칸이므로 프로필 값을 쓴다.
 */
export function prefersLotteProfileValue(
  handle: FieldCandidateHandle,
  analysis: MatchedFieldAnalysis,
): boolean {
  const control = ownedLottePersonalControl(handle);
  return (
    !!control &&
    lottePersonalSpec(control.key).kind === "select" &&
    approved(control.key, { analysis }) &&
    lottePersonalValue(control) === ""
  );
}

/** 검토: 화면 값이 프로필 값을 화면 형식(예: 8자리 날짜)으로 바꾼 것과 같으면 같은 값이다. */
export function lottePersonalSameExistingValue(
  handle: FieldCandidateHandle,
  item: Pick<ReviewPlanItem, "analysis">,
  page: string,
  profile: string,
): boolean {
  const control = ownedLottePersonalControl(handle);
  if (!control || !approved(control.key, item)) return false;
  const target = lottePersonalTarget(control.key, profile);
  return target !== undefined && shows(control.key, page.trim(), target);
}

/** 결과 화면: 주소는 괄호 안 법정동만 다르면 같다. 그 밖의 칸은 undefined. */
export function lotteAddressResultMatches(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  current: string,
  expected: string,
): boolean | undefined {
  const control = ownedLottePersonalControl(handle);
  return control?.key === "address" &&
    handle.candidateId === item.candidateId &&
    approved(control.key, item)
    ? shows(control.key, current, addressWithoutRoadReference(expected))
    : undefined;
}

/**
 * 이번 패스의 프로필 주소. 주소 검색에서 고른 주소만 하나로 정해진 것이고, 직접 적은 주소는
 * 우편번호와 맞는지 알 수 없어 쓰지 않는다.
 */
let searchedAddress: AddressIdentity | undefined;

export function prepareLotteAddress({ contact }: Profile): void {
  searchedAddress =
    addressVerification(contact) === "verified"
      ? { postalCode: contact.postalCode!, address: contact.addressLine1! }
      : undefined;
}

/**
 * 사이트의 주소 창이 하는 일을 그대로 한다: 우편번호와 주소를 함께 넣고, 상세주소는 그 주소가 들어간
 * 뒤에만 넣는다. 창은 잠긴 세 칸의 값만 바꾸고 이벤트를 내지 않는다.
 */
function writeAddress(
  document: Document,
  key: LottePersonalKey,
  target: string,
): LotteWriteResult {
  const inputs = lotteAddressInputs(document);
  if (!inputs || !searchedAddress) return "failed";
  const { postalCode, address, addressDetail } = inputs;
  if (key === "address") {
    if (postalCode.value || addressDetail.value) return "failed";
    setNativeValue(postalCode, searchedAddress.postalCode);
    setNativeValue(address, target);
    return "written";
  }
  if (
    (addressDetail.maxLength >= 0 && target.length > addressDetail.maxLength) ||
    !writtenAddressMatchesProfile(
      { postalCode: postalCode.value, address: address.value },
      searchedAddress,
    )
  )
    return "failed";
  setNativeValue(addressDetail, target);
  return "written";
}

export function isLottePersonalHandle(handle: FieldCandidateHandle): boolean {
  return ownedLottePersonalControl(handle) !== undefined;
}

/** 모든 롯데 개인정보 칸은 단계 드라이버로 쓴다. 병역여부와 주소가 먼저, 병역 하위 칸과 상세주소가 다음이다. */
export function lottePersonalStage(
  item: ReviewPlanItem,
  handle: FieldCandidateHandle,
): number | undefined {
  const control = ownedLottePersonalControl(handle);
  if (!control || !approved(control.key, item)) return undefined;
  return isLotteServiceKey(control.key) || control.key === "addressDetail"
    ? 2
    : 1;
}

export function isLottePersonalDriver(
  item: ReviewPlanItem,
  name: string | undefined,
): boolean {
  return (Object.keys(lottePersonalSpecs) as LottePersonalKey[]).some(
    (key) => lottePersonalName(key) === name && approved(key, item),
  );
}

export function lottePersonalRetained(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): boolean {
  const control = ownedLottePersonalControl(handle);
  if (!control || !approved(control.key, item)) return false;
  const target = lottePersonalTarget(control.key, item.profileValue ?? "");
  const shown = lottePersonalValue(control);
  return (
    target !== undefined &&
    shown !== undefined &&
    shows(control.key, shown, target)
  );
}

export async function writeLottePersonal(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  currentRun: () => boolean,
  beforeMutation?: () => Promise<boolean>,
): Promise<LotteWriteResult> {
  const control = ownedLottePersonalControl(handle);
  if (!control || !approved(control.key, item)) return "failed";
  const { key } = control;
  const spec = lottePersonalSpec(key);
  const document = handle.elements[0].ownerDocument;
  if (isLotteServiceKey(key) && !lotteServiceSelected(document))
    return "failed";
  const value = item.profileValue;
  const target = lottePersonalTarget(key, value ?? "");
  if (!target)
    return spec.kind !== "text" && spec.kind !== "date" && value?.trim()
      ? "option-unmatched"
      : "failed";
  const original = lottePersonalValue(control);
  if (original === undefined) return "failed";
  if (shows(key, original, target)) return "written";
  if (original !== "") return "failed";
  const url = document.URL;
  const owned = () =>
    currentRun() &&
    document.URL === url &&
    item.profileValue === value &&
    item.selected &&
    !item.disabled &&
    item.candidateId === handle.candidateId &&
    ownedLottePersonalControl(handle) !== undefined;
  if (!(await lotteMutationAllowed(owned, beforeMutation))) return "failed";
  if (spec.kind === "address") return writeAddress(document, key, target);
  if (spec.kind === "select") {
    const result = await writeCustomSelect(control.select!, target, owned);
    return result === "written" && !lottePersonalRetained(handle, item)
      ? "failed"
      : result;
  }
  if (spec.kind === "radio") {
    const radio = [...control.options].find(
      ([code]) => spec.options[code as keyof typeof spec.options] === target,
    )?.[1] as HTMLInputElement | undefined;
    if (!radio) return "option-unmatched";
    radio.click();
    return (await waitFor(() => radio.checked, owned)) ? "written" : "failed";
  }
  const input = control.elements[0] as HTMLInputElement;
  return (await writeLotteText(input, target, owned, (shown) =>
    shows(key, shown, target),
  ))
    ? "written"
    : "failed";
}
