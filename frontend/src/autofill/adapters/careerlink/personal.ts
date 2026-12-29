import type { Profile } from "../../../profile/model";
import type { FieldCandidateHandle } from "../../dom/types";
import { isDisplayed } from "../../dom/write-target";
import { writtenAddressMatchesProfile } from "../../address/profile-address-check";
import { normalizedCatalogLabel } from "../../profile/catalog-match";
import type { ReviewPlanItem } from "../../review/review-plan";
import { lotteMutationAllowed } from "../lotte/text";
import { waitFor } from "../hplace/v1-basic-write";
import { v1Text } from "../hplace/v1-dialog";
import {
  chooseSelect,
  dateValueFor,
  isPressed,
  labelText,
  pressToggle,
  selectText,
  toggleByLabel,
  toggleGroups,
  typeDate,
  writeText,
} from "./controls";
import {
  emptyRequired,
  labelFor,
  openDialogs,
  selectTrigger,
} from "./entry-dialog";
import { isCareerlinkDocument } from "./fingerprint";
import { hasPhoto, photoBlockId } from "./photo";
import { chooseFromSearch } from "./search-list";

export const careerlinkPersonalSectionId = "careerlink-personal";

type InputKind = "text" | "date" | "search";
interface Spec {
  key: string;
  /**
   * `card`는 누르면 입력 칸이 나타나는 가산점 카드, `locked`는 주소 검색이 채우는 잠긴 칸이다.
   * 잠긴 칸은 읽기만 한다.
   */
  kind: InputKind | "toggle" | "select" | "card" | "locked";
  label: string;
  /** 서버가 이 연결로 답할 때만 쓴다. */
  binding: { recipe: string } | { profile: string };
  /** 칸을 감싼 `#center-<칸 코드>`에서 입력이나 버튼 묶음을 찾는다. */
  find(document: Document): HTMLElement[];
  /** 프로필 값과 뜻이 같은 화면 표기. 없으면 프로필 값 그대로다. */
  names?(value: string): string[];
  /** 검색 선택지에서 고른 뒤 칸에 남는 부분. */
  optionName?(option: string): string;
  /** 화면이 덧붙이는 글자가 있어 따로 비교하는 칸. */
  same?(shown: string, value: string): boolean;
  /** 숫자만 받는 칸에서 프로필 값의 구분 기호와 단위. */
  separators?: RegExp;
}

const named = (document: Document, code: string, name: string) => [
  ...document.querySelectorAll<HTMLInputElement>(
    `#center-${code} input[name="${name}"]`,
  ),
];

const selects = (document: Document, code: string, name: string) =>
  named(document, code, name).flatMap((input) => selectTrigger(input) ?? []);

/** 이름 없는 날짜·검색 칸은 라벨로 찾는다. */
const labelled = (
  document: Document,
  code: string,
  selector: string,
  label: string,
) =>
  [
    ...document.querySelectorAll<HTMLInputElement>(
      `#center-${code} input${selector}`,
    ),
  ].filter((input) => labelText(labelFor(input)) === label);
const dateInput = '[placeholder^="YYYY"]';
const searchInput = '[role="combobox"]';

const pointIcon = (card: Element) =>
  card.querySelector(
    'svg[data-testid="RadioButtonUncheckedIcon"], svg[data-testid="CheckCircleIcon"]',
  );
const isChecked = (card: Element) =>
  pointIcon(card)?.getAttribute("data-testid") === "CheckCircleIcon";
export const eligible = "대상";

function pointCard(document: Document, code: string): HTMLElement[] {
  const card = document.getElementById(`center-${code}`);
  return card && pointIcon(card) ? [card] : [];
}

/** "통신병"은 통신 병과이고, 헌병은 군사경찰로 이름이 바뀌었다. */
function specialtyNames(value: string): string[] {
  const police = ["헌병", "군사경찰"];
  return police.includes(value)
    ? [value, ...police.filter((name) => name !== value)]
    : [...new Set([value, value.replace(/병$/, "")])];
}

/** 한문 이름 칸이 따로 없는 회사는 취미 칸(HOB)의 라벨을 바꿔 쓴다. */
function hanjaNameInputs(document: Document): HTMLInputElement[] {
  const own = named(document, "APLT_CNM", "APLT_CNM");
  if (own.length) return own;
  return /한문|한자/.test(
    labelText(document.querySelector("#center-HOB label")),
  )
    ? named(document, "HOB", "HOB")
    : [];
}

function onlyToggleGroup(document: Document, code: string) {
  const wrapper = document.getElementById(`center-${code}`);
  const groups = wrapper ? toggleGroups(wrapper) : [];
  return groups.length === 1 ? groups[0] : [];
}

const englishNameRecipe = "ENGLISH_FULL_NAME_FAMILY_FIRST";
/** 연봉 칸은 만원 단위 숫자만 받는다. 범위로 적은 값은 숫자가 되지 않는다. */
const salarySeparators = /[\s,]|만\s*원$/g;

const specs: readonly Spec[] = [
  {
    key: "englishName",
    kind: "text",
    label: "영문 이름",
    binding: { recipe: englishNameRecipe },
    find: (document) => named(document, "APLT_ENM", "APLT_ENM"),
  },
  {
    key: "hanjaName",
    kind: "text",
    label: "한문 이름",
    binding: { recipe: "HANJA_FULL_NAME" },
    find: hanjaNameInputs,
  },
  {
    key: "birthDate",
    kind: "date",
    label: "생년월일",
    binding: { profile: "personal.personal.birthDate" },
    find: (document) => [
      ...document.querySelectorAll<HTMLInputElement>(
        '#center-BYMD input[placeholder^="YYYY"]',
      ),
    ],
  },
  {
    key: "postalCode",
    kind: "locked",
    label: "우편번호",
    binding: { profile: "contact.contact.postalCode" },
    find: (document) => named(document, "ADR", "zip_no"),
  },
  {
    key: "address",
    kind: "locked",
    label: "기본주소",
    binding: { profile: "contact.contact.addressLine1" },
    find: (document) => named(document, "ADR", "adr"),
    // 화면은 도로명 뒤에 법정동과 건물명을 괄호로 붙인다.
    same: (shown, value) =>
      writtenAddressMatchesProfile(
        { address: shown, postalCode: "" },
        { address: value, postalCode: "" },
      ),
  },
  {
    key: "addressDetail",
    kind: "text",
    label: "상세주소",
    binding: { profile: "contact.contact.addressLine2" },
    find: (document) => named(document, "ADR", "adr_ptc"),
  },
  {
    key: "gender",
    kind: "toggle",
    label: "성별",
    binding: { profile: "personal.personal.gender" },
    find: (document) => onlyToggleGroup(document, "SEX_GBCD"),
  },
  {
    key: "militaryStatus",
    kind: "toggle",
    label: "병역",
    binding: { profile: "military.military.militaryStatus" },
    find: (document) => onlyToggleGroup(document, "MSRV"),
  },
  {
    key: "militaryBranch",
    kind: "select",
    label: "군별",
    binding: { profile: "military.military.militaryBranch" },
    find: (document) => selects(document, "MSRV", "amft_gbcd"),
  },
  {
    key: "militaryRank",
    kind: "select",
    label: "계급",
    binding: { profile: "military.military.militaryRank" },
    find: (document) => selects(document, "MSRV", "mlh_gbcd"),
  },
  {
    key: "militarySpecialty",
    kind: "search",
    label: "병과",
    binding: { profile: "military.military.militarySpecialty" },
    find: (document) => labelled(document, "MSRV", searchInput, "병과"),
    names: specialtyNames,
  },
  {
    key: "serviceStartDate",
    kind: "date",
    label: "입대날짜",
    binding: { profile: "military.military.serviceStartDate" },
    find: (document) => labelled(document, "MSRV", dateInput, "입대날짜"),
  },
  {
    key: "serviceEndDate",
    kind: "date",
    label: "전역날짜",
    binding: { profile: "military.military.serviceEndDate" },
    find: (document) => labelled(document, "MSRV", dateInput, "전역날짜"),
  },
  {
    key: "dischargeType",
    kind: "select",
    label: "전역사유",
    binding: { profile: "military.military.dischargeType" },
    find: (document) => selects(document, "MSRV", "dcms_rsn_gbcd"),
  },
  {
    key: "exemptionReason",
    kind: "text",
    label: "면제 사유",
    binding: { profile: "military.military.exemptionReason" },
    find: (document) => named(document, "MSRV", "exmt_rsn"),
  },
  {
    key: "nationality",
    kind: "search",
    label: "국적",
    binding: { profile: "personal.personal.nationality" },
    find: (document) => labelled(document, "NTNL", searchInput, "국적"),
    names: (value) => (value === "한국" ? ["대한민국"] : [value]),
  },
  {
    key: "emergencyCountryCode",
    kind: "search",
    label: "긴급 연락처 국가번호",
    binding: { profile: "contact.contact.residenceCountry" },
    find: (document) => [
      ...document.querySelectorAll<HTMLInputElement>(
        `#center-EMGY_HP_NO input${searchInput}`,
      ),
    ],
    optionName: (option) => option.split(" ").at(-1)!,
  },
  {
    key: "emergencyPhone",
    kind: "text",
    label: "긴급 연락처",
    binding: { profile: "contact.contact.emergencyPhoneNumber" },
    find: (document) => named(document, "EMGY_HP_NO", "emgy_hp_no"),
    separators: /[\s-]/g,
  },
  {
    key: "desiredSalary",
    kind: "text",
    label: "희망 연봉",
    binding: { profile: "compensation.compensation.desiredSalary" },
    find: (document) => named(document, "HOPE_ANIC", "HOPE_ANIC"),
    separators: salarySeparators,
  },
  {
    key: "previousSalary",
    kind: "text",
    label: "직전 연봉",
    binding: { profile: "compensation.compensation.previousSalary" },
    find: (document) => named(document, "BEF_ANIC", "BEF_ANIC"),
    separators: salarySeparators,
  },
  {
    key: "disability",
    kind: "card",
    label: "장애 여부",
    binding: { profile: "disability.disability.disabilityStatus" },
    find: (document) => pointCard(document, "DSB_GBCD"),
  },
  {
    key: "disabilityGrade",
    kind: "select",
    label: "장애 정도",
    binding: { profile: "disability.disability.disabilityGrade" },
    find: (document) => selects(document, "DSB_GBCD", "dsb_gbcd"),
  },
  {
    key: "disabilityType",
    kind: "select",
    label: "장애 유형",
    binding: { profile: "disability.disability.disabilityType" },
    find: (document) => selects(document, "DSB_GBCD", "dsb_ptc_gbcd"),
  },
  {
    key: "disabilityNumber",
    kind: "text",
    label: "장애 등록번호",
    binding: { profile: "disability.disability.disabilityRegistrationNumber" },
    find: (document) => named(document, "DSB_GBCD", "dsb_reg_no"),
  },
  {
    key: "veteran",
    kind: "card",
    label: "보훈 대상 여부",
    binding: { profile: "veteran.veteran.veteranStatus" },
    find: (document) => pointCard(document, "VTRN_GBCD"),
  },
  {
    key: "veteranRelation",
    kind: "text",
    label: "보훈 관계",
    binding: { profile: "veteran.veteran.veteranRelation" },
    find: (document) => named(document, "VTRN_GBCD", "vtrn_rel_gbcd"),
  },
  {
    key: "veteranNumber",
    kind: "text",
    label: "보훈번호",
    binding: { profile: "veteran.veteran.veteranNumber" },
    find: (document) => named(document, "VTRN_GBCD", "vtrn_reg_no"),
  },
];

export type CareerlinkPersonalControl = { name: string; spec: Spec } & (
  | { kind: InputKind; input: HTMLInputElement }
  | { kind: "toggle"; buttons: HTMLButtonElement[] }
  | { kind: "select"; trigger: HTMLElement }
  | { kind: "card"; card: HTMLElement }
  | { kind: "locked"; locked: HTMLInputElement }
);

function locate(
  document: Document,
  spec: Spec,
): CareerlinkPersonalControl | undefined {
  const found = spec.find(document).filter(isDisplayed);
  const base = { name: `careerlink.personal.${spec.key}`, spec };
  if (spec.kind === "toggle")
    return found.length &&
      found.every((b) => !(b as HTMLButtonElement).disabled)
      ? { ...base, kind: "toggle", buttons: found as HTMLButtonElement[] }
      : undefined;
  if (found.length !== 1) return undefined;
  if (spec.kind === "card") return { ...base, kind: "card", card: found[0] };
  if (spec.kind === "select")
    return found[0].getAttribute("aria-disabled") === "true"
      ? undefined
      : { ...base, kind: "select", trigger: found[0] };
  const [input] = found as HTMLInputElement[];
  if (spec.kind === "locked")
    return input.disabled
      ? { ...base, kind: "locked", locked: input }
      : undefined;
  return !input.disabled && !input.readOnly
    ? { ...base, kind: spec.kind, input }
    : undefined;
}

/** 화면에 있고 잠기지 않은 기본정보 칸. */
export function careerlinkPersonalControls(
  document: Document,
): CareerlinkPersonalControl[] {
  if (!isCareerlinkDocument(document)) return [];
  return specs.flatMap((spec) => locate(document, spec) ?? []);
}

export function elementsOf(control: CareerlinkPersonalControl): HTMLElement[] {
  switch (control.kind) {
    case "toggle":
      return control.buttons;
    case "select":
      return [control.trigger];
    case "card":
      return [control.card];
    // 잠긴 입력은 수집기가 쓸 수 없는 칸으로 보므로 감싼 요소로 가리킨다.
    case "locked":
      return [control.locked.parentElement!];
    default:
      return [control.input];
  }
}

/** handle이 지금도 같은 칸을 가리킬 때만 그 칸을 돌려준다. */
export function ownedCareerlinkPersonal(
  handle: FieldCandidateHandle,
): CareerlinkPersonalControl | undefined {
  if (handle.sectionId !== careerlinkPersonalSectionId) return undefined;
  const collected = [...handle.elements, ...(handle.customElements ?? [])];
  const document = collected[0].ownerDocument;
  const control = careerlinkPersonalControls(document).find(
    ({ name }) => name === handle.candidate.domName,
  );
  const live = control ? elementsOf(control) : [];
  return live.length === collected.length &&
    live.every((element, index) => element === collected[index])
    ? control
    : undefined;
}

/** 입력 창이 열려 있으면 화면이 본문 전체를 aria-hidden으로 둔다. 숨은 칸이 아니다. */
export function behindCareerlinkDialog(handle: FieldCandidateHandle): boolean {
  const control = ownedCareerlinkPersonal(handle);
  return (
    !!control && openDialogs(elementsOf(control)[0].ownerDocument).length > 0
  );
}

/** 사진·확인 체크·추가 질문처럼 별표가 칸 묶음 밖에 있는 필수 블록의 제목. */
export function requiredBlockTitle(block: HTMLElement): string | undefined {
  const star = [...block.querySelectorAll("span, p, h6")].find(
    (element) =>
      element.textContent!.trim() === "*" &&
      !element.closest('[class*="FormControl-root"]') &&
      isDisplayed(element),
  );
  return star && labelText(star.parentElement);
}

/** 고르거나 적거나 올린 것이 하나도 없는지. */
const isBlankBlock = (block: HTMLElement) =>
  block.id === photoBlockId
    ? !hasPhoto(block)
    : [
        ...block.querySelectorAll<HTMLInputElement | HTMLTextAreaElement>(
          "input, textarea",
        ),
      ].every((input) =>
        input.type === "checkbox" || input.type === "radio"
          ? !(input as HTMLInputElement).checked
          : input.value === "",
      );

/** 입력 창 밖의 비어 있는 필수 칸. 확장이 시도하지 않는 칸도 화면 순서대로 모두 찾는다. */
export function careerlinkEmptyRequired(
  document: Document,
): { label: string; element: Element }[] {
  // 카드는 펼친 칸까지 품고 있어 그 칸의 이름이 될 수 없다.
  const owned = careerlinkPersonalControls(document).filter(
    ({ kind }) => kind !== "card",
  );
  return [...document.querySelectorAll<HTMLElement>('[id^="center-"]')]
    .filter((block) => !block.querySelector('[id^="center-"]'))
    .flatMap((block) => {
      const card = pointIcon(block)
        ? `${v1Text(block.querySelector("p"))} `
        : "";
      const fields = emptyRequired(block).map(({ label, element }) => ({
        label:
          owned.find((control) =>
            elementsOf(control).some((own) => own.contains(element)),
          )?.spec.label ?? card + label,
        element,
      }));
      const title = requiredBlockTitle(block);
      return !fields.length && title && isBlankBlock(block)
        ? [{ label: title, element: block }]
        : fields;
    });
}

function shownValue(control: CareerlinkPersonalControl): string {
  switch (control.kind) {
    case "toggle":
      return control.buttons
        .filter(isPressed)
        .map((button) => button.textContent!.trim())
        .join(", ");
    case "select":
      return selectText(control.trigger);
    case "card":
      return isChecked(control.card) ? eligible : "";
    case "locked":
      return control.locked.value;
    default:
      return control.input.value;
  }
}

/** 직접 입력하지 않는 칸(버튼 묶음, 선택 칸, 카드, 잠긴 칸)의 화면 값. 다른 칸은 undefined. */
export function careerlinkCustomValue(
  handle: FieldCandidateHandle,
): string | undefined {
  const control = ownedCareerlinkPersonal(handle);
  return control && !("input" in control) ? shownValue(control) : undefined;
}

type Approval = Pick<ReviewPlanItem, "analysis">;

function approved(
  { kind, spec: { binding: expected } }: CareerlinkPersonalControl,
  { analysis }: Approval,
): boolean {
  const binding = analysis?.valueBinding;
  return (
    analysis?.mappingStatus === "ADAPTER_VERIFIED" &&
    analysis.interactionStatus === "READY" &&
    (analysis.autofillPolicy === "ALLOWED" ||
      analysis.autofillPolicy === "CONDITIONAL") &&
    analysis.writePlan?.command ===
      (kind === "toggle" || kind === "card" ? "CHECK_RADIO" : "SET_TEXT") &&
    ("recipe" in expected
      ? binding?.type === "DERIVED" && binding.recipe === expected.recipe
      : binding?.profileFieldKey === expected.profile)
  );
}

/** 글 칸에 쓸 값. 숫자 칸인데 숫자가 되지 않으면 undefined. */
function textValue({ separators }: Spec, value: string): string | undefined {
  if (!separators) return value;
  const digits = value.replace(separators, "");
  return /^\d+$/.test(digits) ? digits : undefined;
}

const namesOf = ({ names }: Spec, value: string) => names?.(value) ?? [value];

/**
 * 화면 값이 프로필 값과 같은 뜻인지. 날짜는 화면 형식, 버튼은 띄어쓰기를 맞춰 본다.
 * 영문 이름은 화면이 대문자로 바꾸므로 대소문자를 가리지 않는다.
 */
function shows(
  control: CareerlinkPersonalControl,
  shown: string,
  profileValue: string,
): boolean {
  const { spec } = control;
  if (spec.same) return spec.same(shown, profileValue);
  // 누르지 않은 카드는 비대상이라는 뜻이다.
  if (control.kind === "card")
    return (shown === eligible) === (profileValue === eligible);
  if (control.kind !== "text" && control.kind !== "date")
    return namesOf(spec, profileValue.trim()).some(
      (name) => normalizedCatalogLabel(name) === normalizedCatalogLabel(shown),
    );
  if (control.kind === "date")
    return shown === dateValueFor(control.input, profileValue);
  const { binding } = spec;
  if ("recipe" in binding && binding.recipe === englishNameRecipe)
    return shown.trim().toLowerCase() === profileValue.trim().toLowerCase();
  return shown.trim() === textValue(spec, profileValue.trim());
}

/** 이 어댑터의 칸이 아니면 undefined. */
export function careerlinkPersonalSameValue(
  handle: FieldCandidateHandle,
  item: Approval,
  shown: string,
  profileValue: string,
): boolean | undefined {
  const control = ownedCareerlinkPersonal(handle);
  return control && approved(control, item)
    ? shows(control, shown, profileValue)
    : undefined;
}

export function isCareerlinkPersonalDriver(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): boolean {
  const control = ownedCareerlinkPersonal(handle);
  return !!control && approved(control, item);
}

export function careerlinkPersonalRetained(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): boolean {
  const control = ownedCareerlinkPersonal(handle);
  return (
    !!control &&
    approved(control, item) &&
    shows(control, shownValue(control), item.profileValue ?? "")
  );
}

async function writeControl(
  control: CareerlinkPersonalControl,
  value: string,
  current: () => boolean,
): Promise<boolean> {
  if (control.kind === "toggle") {
    const button = toggleByLabel(control.buttons, value);
    return !!button && pressToggle(button, current);
  }
  if (control.kind === "locked") return false;
  const accepts = (label: string) => shows(control, label, value);
  if (control.kind === "select")
    return chooseSelect(control.trigger, accepts, current);
  if (control.kind === "card") {
    pointIcon(control.card)!.parentElement!.click();
    return waitFor(() => isChecked(control.card), current);
  }
  const { spec } = control;
  if (control.kind === "search")
    return chooseFromSearch(
      control.input,
      {
        queries: namesOf(spec, value),
        matches: (option) => accepts(spec.optionName?.(option) ?? option),
        narrows: () => false,
      },
      current,
    );
  if (control.kind === "date") {
    const date = dateValueFor(control.input, value);
    return !!date && typeDate(control.input, date, current);
  }
  const text = textValue(spec, value);
  return !!text && writeText(control.input, text, current, accepts);
}

const domesticEmergency = new WeakMap<Document, boolean>();

/**
 * 국가번호는 거주 국가로 정하지만 비상연락처는 다른 나라 번호일 수 있다. 번호가 국내
 * 형식이거나 +82로 시작할 때만 쓴다. 00으로 시작하면 국제전화 번호다.
 */
export function prepareCareerlinkPersonal(
  document: Document,
  { contact }: Profile,
): void {
  const number = (contact.emergencyPhoneNumber ?? "").replace(/[^\d+]/g, "");
  domesticEmergency.set(document, /^(?:0(?!0)|\+82)/.test(number));
}

/** 빈 칸에만 쓰고 화면 값을 다시 읽어 확인한다. */
export async function writeCareerlinkPersonal(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  signal: AbortSignal,
  beforeMutation?: () => Promise<boolean>,
): Promise<boolean> {
  const control = ownedCareerlinkPersonal(handle);
  const value = item.profileValue?.trim();
  if (!control || !approved(control, item) || !value) return false;
  if (careerlinkPersonalRetained(handle, item)) return true;
  if (shownValue(control) !== "") return false;
  if (
    control.spec.key === "emergencyCountryCode" &&
    !domesticEmergency.get(handle.elements[0].ownerDocument)
  )
    return false;
  const current = () =>
    !signal.aborted &&
    item.selected &&
    !item.disabled &&
    !openDialogs(elementsOf(control)[0].ownerDocument).length &&
    ownedCareerlinkPersonal(handle) !== undefined;
  return (
    (await lotteMutationAllowed(current, beforeMutation)) &&
    (await writeControl(control, value, current)) &&
    careerlinkPersonalRetained(handle, item)
  );
}
