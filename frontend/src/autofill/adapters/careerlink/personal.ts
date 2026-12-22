import type { FieldCandidateHandle } from "../../dom/types";
import { normalizedCatalogLabel } from "../../profile/catalog-match";
import type { ReviewPlanItem } from "../../review/review-plan";
import { lotteMutationAllowed } from "../lotte/text";
import {
  dateValueFor,
  isPressed,
  labelText,
  pressToggle,
  toggleByLabel,
  toggleGroups,
  typeDate,
  writeText,
} from "./controls";
import { openDialogs } from "./entry-dialog";
import { isCareerlinkDocument } from "./fingerprint";

export const careerlinkPersonalSectionId = "careerlink-personal";

type Kind = "text" | "date" | "toggle";
interface Spec {
  key: string;
  kind: Kind;
  label: string;
  /** 서버가 이 연결로 답할 때만 쓴다. */
  binding: { recipe: string } | { profile: string };
  /** 칸을 감싼 `#center-<칸 코드>`에서 입력이나 버튼 묶음을 찾는다. */
  find(document: Document): HTMLElement[];
}

const named = (document: Document, code: string, name: string) => [
  ...document.querySelectorAll<HTMLInputElement>(
    `#center-${code} input[name="${name}"]`,
  ),
];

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
];

export type CareerlinkPersonalControl = {
  name: string;
  label: string;
} & (
  | { kind: "text" | "date"; input: HTMLInputElement; binding: Spec["binding"] }
  | {
      kind: "toggle";
      buttons: HTMLButtonElement[];
      binding: Spec["binding"];
    }
);

function locate(
  document: Document,
  spec: Spec,
): CareerlinkPersonalControl | undefined {
  const found = spec.find(document);
  const base = {
    name: `careerlink.personal.${spec.key}`,
    label: spec.label,
    binding: spec.binding,
  };
  if (spec.kind === "toggle")
    return found.length &&
      found.every((b) => !(b as HTMLButtonElement).disabled)
      ? { ...base, kind: "toggle", buttons: found as HTMLButtonElement[] }
      : undefined;
  const [input] = found as HTMLInputElement[];
  return found.length === 1 && !input.disabled && !input.readOnly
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

const elementsOf = (control: CareerlinkPersonalControl): HTMLElement[] =>
  control.kind === "toggle" ? control.buttons : [control.input];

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

function shownValue(control: CareerlinkPersonalControl): string {
  return control.kind === "toggle"
    ? control.buttons
        .filter(isPressed)
        .map((button) => button.textContent!.trim())
        .join(", ")
    : control.input.value;
}

/** 토글 버튼 칸의 화면 값. 다른 칸은 undefined. */
export function careerlinkToggleValue(
  handle: FieldCandidateHandle,
): string | undefined {
  const control = ownedCareerlinkPersonal(handle);
  return control?.kind === "toggle" ? shownValue(control) : undefined;
}

type Approval = Pick<ReviewPlanItem, "analysis">;

function approved(
  { kind, binding: expected }: CareerlinkPersonalControl,
  { analysis }: Approval,
): boolean {
  const binding = analysis?.valueBinding;
  return (
    analysis?.mappingStatus === "ADAPTER_VERIFIED" &&
    analysis.interactionStatus === "READY" &&
    (analysis.autofillPolicy === "ALLOWED" ||
      analysis.autofillPolicy === "CONDITIONAL") &&
    analysis.writePlan?.command ===
      (kind === "toggle" ? "CHECK_RADIO" : "SET_TEXT") &&
    ("recipe" in expected
      ? binding?.type === "DERIVED" && binding.recipe === expected.recipe
      : binding?.profileFieldKey === expected.profile)
  );
}

/**
 * 화면 값이 프로필 값과 같은 뜻인지. 날짜는 화면 형식, 버튼은 띄어쓰기를 맞춰 본다.
 * 영문 이름은 화면이 대문자로 바꾸므로 대소문자를 가리지 않는다.
 */
function shows(
  control: CareerlinkPersonalControl,
  shown: string,
  profileValue: string,
): boolean {
  if (control.kind === "toggle")
    return (
      normalizedCatalogLabel(shown) === normalizedCatalogLabel(profileValue)
    );
  if (control.kind === "date")
    return shown === dateValueFor(control.input, profileValue);
  const { binding } = control;
  if ("recipe" in binding && binding.recipe === englishNameRecipe)
    return shown.trim().toLowerCase() === profileValue.trim().toLowerCase();
  return shown.trim() === profileValue.trim();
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
  if (control.kind === "date") {
    const date = dateValueFor(control.input, value);
    return !!date && typeDate(control.input, date, current);
  }
  return writeText(control.input, value, current, (shown) =>
    shows(control, shown, value),
  );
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
