import type { Profile } from "../../../profile/model";
import type { AddressIdentity } from "../../address/match";
import { writtenAddressMatchesProfile } from "../../address/profile-address-check";
import type { FieldAnalysis } from "../../api/types";
import type { FieldCandidateHandle } from "../../dom/types";
import { isDisplayed } from "../../dom/write-target";
import { withFallbackKey } from "../../profile/fallback-key";
import type { ReviewPlanItem } from "../../review/review-plan";
import type { FailureReporter } from "../../write/failure";
import { v1Text } from "../hplace/v1-dialog";
import { lotteMutationAllowed, writeLotteText } from "../lotte/text";
import { searchSamsungAddress, showsSamsungAddress } from "./address";
import { isSamsungDocument, samsungStep } from "./fingerprint";
import { chooseOption, selectedLabel, selectMenu } from "./select";

export const samsungBasicSectionId = "samsung-basic";
const basicStep = "car_basic";

interface Spec {
  key: string;
  id: string;
  /** `address`는 검색해서 고르는 칸, `locked`는 그 검색이 채우는 잠긴 칸이다. */
  kind: "text" | "select" | "address" | "locked";
  label: string;
  /** 서버가 이 연결로 답할 때만 쓴다. */
  binding: { recipe: string } | { profile: string; fallback?: string };
  /** 다른 칸을 먼저 쓴 뒤에만 쓸 수 있는 칸. */
  second?: true;
  /** 프로필 값을 화면에 쓰는 표기로. 없으면 그대로 쓰고, undefined면 쓰지 않는다. */
  target?(value: string): string | undefined;
  /** 화면이 표기를 바꾸는 칸의 비교. */
  same?(shown: string, target: string): boolean;
}

/** 영문 이름 칸은 영문자만 남기고 첫 글자만 대문자로 바꾼다. */
const englishName = {
  target: (value: string) => value.replace(/[^a-zA-Z]/g, "") || undefined,
  same: (shown: string, target: string) =>
    shown.toLowerCase() === target.toLowerCase(),
};

const phoneDigits = (value: string) =>
  value.replace(/\D/g, "").replace(/^82/, "0");

/** 사이트는 `-`가 있는 번호만 저장한다. 끊는 자리를 아는 국내 휴대폰 번호만 쓴다. */
function koreanMobile(value: string): string | undefined {
  const parts = /^(01[016789])(\d{3,4})(\d{4})$/.exec(phoneDigits(value));
  return parts?.slice(1).join("-");
}

const disability = "disability.disability.";
const veteran = "veteran.veteran.";

const specs: readonly Spec[] = [
  {
    key: "familyName",
    id: "name2",
    kind: "text",
    label: "국문 성",
    binding: { profile: "personal.personal.koreanFamilyName" },
  },
  {
    key: "givenName",
    id: "name1",
    kind: "text",
    label: "국문 이름",
    binding: { profile: "personal.personal.koreanGivenName" },
  },
  {
    key: "englishFamilyName",
    id: "ename2",
    kind: "text",
    label: "영문 성",
    binding: { profile: "personal.personal.englishFamilyName" },
    ...englishName,
  },
  {
    key: "englishGivenName",
    id: "ename1",
    kind: "text",
    label: "영문 이름",
    binding: { profile: "personal.personal.englishGivenName" },
    ...englishName,
  },
  {
    key: "occupation",
    id: "rsctypecd",
    kind: "select",
    label: "현재 상태",
    binding: { recipe: "CURRENT_OCCUPATION_STATUS" },
  },
  {
    key: "disability",
    id: "disabilitycd",
    kind: "select",
    label: "장애 여부",
    binding: {
      profile: `${disability}disabilityType`,
      fallback: `${disability}disabilityStatus`,
    },
  },
  {
    key: "disabilityGrade",
    id: "disabilitygrdcd",
    kind: "select",
    label: "장애정도",
    binding: { profile: `${disability}disabilityGrade` },
  },
  {
    key: "veteran",
    id: "vetcd",
    kind: "select",
    label: "보훈구분",
    binding: {
      profile: `${veteran}veteranType`,
      fallback: `${veteran}veteranStatus`,
    },
  },
  {
    key: "veteranNumber",
    id: "vetno",
    kind: "text",
    label: "보훈번호",
    binding: { profile: `${veteran}veteranNumber` },
    // 사이트는 숫자와 `-`만 저장한다.
    target: (value) => (/^[\d-]+$/.test(value) ? value : undefined),
  },
  {
    key: "postalCode",
    id: "zipcd1",
    kind: "locked",
    label: "우편번호",
    binding: { profile: "contact.contact.postalCode" },
    second: true,
  },
  {
    key: "address",
    id: "addr1",
    kind: "address",
    label: "주소",
    binding: { profile: "contact.contact.addressLine1" },
    same: (shown, target) =>
      writtenAddressMatchesProfile(
        { address: shown, postalCode: "" },
        { address: target, postalCode: "" },
      ),
  },
  {
    key: "addressDetail",
    id: "addr2",
    kind: "text",
    label: "나머지 주소",
    binding: { profile: "contact.contact.addressLine2" },
    second: true,
  },
  {
    key: "phoneCountry",
    id: "mptelcountry",
    kind: "select",
    label: "휴대폰 국가번호",
    binding: { profile: "contact.contact.phoneNumber" },
    target: (value) => koreanMobile(value) && "대한민국 +82",
  },
  {
    key: "phone",
    id: "mptel",
    kind: "text",
    label: "휴대폰 번호",
    binding: { profile: "contact.contact.phoneNumber" },
    target: koreanMobile,
    same: (shown, target) => phoneDigits(shown) === phoneDigits(target),
  },
];

export interface SamsungControl {
  name: string;
  spec: Spec;
  element: HTMLInputElement | HTMLSelectElement;
  /** 결과 화면과 표시가 가리키는 보이는 요소. 잠기는 칸은 감싼 요소다. */
  shown: HTMLElement;
}

function locate(document: Document, spec: Spec): SamsungControl | undefined {
  const element = document.getElementById(spec.id);
  const name = `samsung.basic.${spec.key}`;
  if (spec.kind === "select") {
    const menu =
      element instanceof HTMLSelectElement ? selectMenu(element) : undefined;
    return menu &&
      isDisplayed(menu.button) &&
      menu.button.getAttribute("aria-disabled") !== "true"
      ? { name, spec, element: menu.native, shown: menu.button }
      : undefined;
  }
  if (!(element instanceof HTMLInputElement) || !isDisplayed(element))
    return undefined;
  if (spec.kind === "text")
    return element.disabled || element.readOnly
      ? undefined
      : { name, spec, element, shown: element };
  return { name, spec, element, shown: element.parentElement! };
}

/** 기본인적사항 단계에서 지금 보이는 칸. 다른 단계에서는 없다. */
export function samsungBasicControls(document: Document): SamsungControl[] {
  return isSamsungDocument(document) && samsungStep(document) === basicStep
    ? specs.flatMap((spec) => locate(document, spec) ?? [])
    : [];
}

/** handle이 지금도 같은 칸을 가리킬 때만 그 칸을 돌려준다. */
export function ownedSamsungBasic(
  handle: FieldCandidateHandle,
): SamsungControl | undefined {
  if (handle.sectionId !== samsungBasicSectionId) return undefined;
  const element = handle.elements[0] ?? handle.customElements?.[0];
  return element
    ? samsungBasicControls(element.ownerDocument).find(
        ({ name, shown }) =>
          name === handle.candidate.domName && shown === element,
      )
    : undefined;
}

const shownValue = ({ element }: SamsungControl): string =>
  element instanceof HTMLSelectElement
    ? selectedLabel({ native: element })
    : element.value;

/** 글자를 직접 치지 않는 칸(선택 칸, 주소, 우편번호)의 화면 값. 다른 칸은 undefined. */
export function samsungCustomValue(
  handle: FieldCandidateHandle,
): string | undefined {
  const control = ownedSamsungBasic(handle);
  return control && control.spec.kind !== "text"
    ? shownValue(control)
    : undefined;
}

type Approval = Pick<ReviewPlanItem, "analysis">;

function approved(
  { spec: { binding: expected } }: SamsungControl,
  { analysis }: Approval,
): boolean {
  const binding = analysis?.valueBinding;
  return (
    analysis?.mappingStatus === "ADAPTER_VERIFIED" &&
    analysis.interactionStatus === "READY" &&
    (analysis.autofillPolicy === "ALLOWED" ||
      analysis.autofillPolicy === "CONDITIONAL") &&
    analysis.writePlan?.command === "SET_TEXT" &&
    ("recipe" in expected
      ? binding?.type === "DERIVED" && binding.recipe === expected.recipe
      : !!binding?.profileFieldKey &&
        [expected.profile, expected.fallback].includes(binding.profileFieldKey))
  );
}

function targetOf({ spec }: SamsungControl, value: string) {
  const trimmed = value.trim();
  return trimmed ? (spec.target ?? String)(trimmed) : undefined;
}

function shows(
  { spec }: SamsungControl,
  shown: string,
  target: string,
): boolean {
  return spec.same ? spec.same(shown, target) : shown.trim() === target;
}

/** 화면 값이 프로필 값과 같은 뜻인지. 이 어댑터의 칸이 아니면 undefined. */
export function samsungSameValue(
  handle: FieldCandidateHandle,
  item: Approval,
  shown: string,
  profileValue: string,
): boolean | undefined {
  const control = ownedSamsungBasic(handle);
  if (!control || !approved(control, item)) return undefined;
  const target = targetOf(control, profileValue);
  return target !== undefined && shows(control, shown, target);
}

/** 장애와 보훈은 종류와 해당없음을 한 칸에서 고른다. */
export function withSamsungStatus(
  analysis: FieldAnalysis,
  handle: FieldCandidateHandle | undefined,
  profile: Profile,
): FieldAnalysis {
  const binding = handle && ownedSamsungBasic(handle)?.spec.binding;
  return binding && "fallback" in binding && binding.fallback
    ? withFallbackKey(analysis, profile, binding.fallback)
    : analysis;
}

export function samsungStage(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): number | undefined {
  const control = ownedSamsungBasic(handle);
  if (!control || !approved(control, item)) return undefined;
  return control.spec.second ? 2 : 1;
}

const profileAddresses = new WeakMap<Document, AddressIdentity>();

/** 주소를 고르려면 주소 칸에도 프로필의 우편번호가 필요하다. */
export function prepareSamsungBasic(
  document: Document,
  { contact }: Profile,
): void {
  profileAddresses.set(document, {
    postalCode: contact.postalCode ?? "",
    address: contact.addressLine1 ?? "",
  });
}

export function samsungRetained(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): boolean {
  const control = ownedSamsungBasic(handle);
  return (
    !!control &&
    samsungSameValue(
      handle,
      item,
      shownValue(control),
      item.profileValue ?? "",
    ) === true
  );
}

/** 빈 칸에만 쓰고 화면 값을 다시 읽어 확인한다. */
export async function writeSamsungBasic(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  signal: AbortSignal,
  report?: FailureReporter,
  beforeMutation?: () => Promise<boolean>,
): Promise<boolean> {
  const control = ownedSamsungBasic(handle);
  if (!control || !approved(control, item)) return false;
  if (samsungRetained(handle, item)) return true;
  const { spec, element } = control;
  const target = targetOf(control, item.profileValue ?? "");
  if (!target || shownValue(control) !== "" || spec.kind === "locked")
    return false;
  const document = element.ownerDocument;
  const expected = profileAddresses.get(document);
  const current = () =>
    !signal.aborted &&
    item.selected &&
    !item.disabled &&
    ownedSamsungBasic(handle) !== undefined;
  // 다른 주소가 적혀 있거나 주소를 고르지 못했으면 나머지 주소만 남기지 않는다.
  if (
    spec.key === "addressDetail" &&
    !(expected && showsSamsungAddress(document, expected))
  )
    return false;
  if (!(await lotteMutationAllowed(current, beforeMutation))) return false;
  if (element instanceof HTMLSelectElement) {
    const result = await chooseOption(
      { native: element, button: control.shown },
      target,
      current,
    );
    if (result === "option-unmatched") report?.("OPTION_UNMATCHED");
    return result === "written" && samsungRetained(handle, item);
  }
  if (spec.kind === "address")
    return (
      !!expected && (await searchSamsungAddress(document, expected, current))
    );
  return writeLotteText(element, target, current, (shown) =>
    shows(control, shown, target),
  );
}

/** 프로필에 항목이 없어 수집하지 않는 필수 칸의 이름. 국가번호와 번호는 라벨 하나를 같이 쓴다. */
const uncollectedLabels: Readonly<Record<string, string>> = {
  telcountry: "전화번호 국가번호",
  tel: "전화번호",
};

/** 줄로 된 칸은 표의 머리글, 그 밖의 칸은 묶음의 라벨이 이름이다. */
function requiredLabel(element: Element): string {
  const cell = element.closest("td");
  const label = cell
    ? cell.closest("table")?.querySelectorAll("th")[cell.cellIndex]
    : element.closest(".formGroup")?.querySelector(".label");
  return [...(label?.childNodes ?? [])]
    .filter((node) => node.nodeType === Node.TEXT_NODE)
    .map((node) => node.textContent!.trim())
    .join("");
}

/** 화면에 보이는데 비어 있는 필수 칸. 확장이 시도하지 않는 칸도 화면 순서대로 모두 찾는다. */
export function samsungEmptyRequired(
  document: Document,
): { label: string; element: Element }[] {
  const owned = samsungBasicControls(document);
  return [
    ...document.querySelectorAll<
      HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement
    >("#contents :is(input, select, textarea)[require]"),
  ].flatMap((element) => {
    const visible =
      element instanceof HTMLSelectElement
        ? selectMenu(element)?.button
        : element;
    if (!visible || !isDisplayed(visible) || element.value.trim()) return [];
    const control = owned.find((own) => own.element === element);
    return [
      {
        label:
          control?.spec.label ??
          uncollectedLabels[element.id] ??
          (requiredLabel(element) || v1Text(visible)),
        element: control?.shown ?? visible,
      },
    ];
  });
}
