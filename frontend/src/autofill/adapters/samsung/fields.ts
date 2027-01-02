import type { Profile } from "../../../profile/model";
import type { AddressIdentity } from "../../address/match";
import type { FieldAnalysis } from "../../api/types";
import type { FieldCandidateHandle } from "../../dom/types";
import { isDisplayed } from "../../dom/write-target";
import { withFallbackKey, withLookupKey } from "../../profile/fallback-key";
import { resolveValueBinding } from "../../profile/value-binding";
import type { ReviewPlanItem } from "../../review/review-plan";
import type { FailureReporter } from "../../write/failure";
import { v1Text } from "../hplace/v1-dialog";
import { lotteMutationAllowed, writeLotteText } from "../lotte/text";
import { searchSamsungAddress, showsSamsungAddress } from "./address";
import { basicSpecs } from "./basic-specs";
import { careerSpecs } from "./career-specs";
import { certificateTable, examTable } from "./certificate-rows";
import { educationSpecs } from "./education-specs";
import { isSamsungDocument, samsungStep } from "./fingerprint";
import { answerPassMonth } from "./qualification";
import { chooseFromSearch } from "./search";
import { chooseOption, selectedLabel, selectMenu } from "./select";
import type { SamsungSpec } from "./spec";
import type { SamsungTable } from "./table";

interface Step {
  section: string;
  prefix: string;
  specs: readonly SamsungSpec[];
  /** 열 이름이 같은 표가 여럿이면 빈 칸의 이름에 표의 이름을 붙인다. */
  tables?: readonly SamsungTable[];
}

const steps: Readonly<Record<string, Step>> = {
  car_basic: {
    section: "samsung-basic",
    prefix: "samsung.basic.",
    specs: basicSpecs,
  },
  car_schl: {
    section: "samsung-education",
    prefix: "samsung.education.",
    specs: educationSpecs,
  },
  car_carr: {
    section: "samsung-career",
    prefix: "samsung.career.",
    specs: careerSpecs,
  },
  // 줄밖에 없는 화면이라 서버에 보낼 칸이 없다.
  car_cert: {
    section: "samsung-certificate",
    prefix: "samsung.certificate.",
    specs: [],
    tables: [examTable, certificateTable],
  },
};

/** 확장이 아직 채우지 않는 단계도 첫 단계의 빈 섹션으로 보내 범용으로 가지 않게 한다. */
const currentStep = (document: Document): Step | undefined =>
  isSamsungDocument(document) ? steps[samsungStep(document) ?? ""] : undefined;

export const samsungSectionId = (document: Document): string =>
  (currentStep(document) ?? steps.car_basic).section;

export interface SamsungControl {
  name: string;
  spec: SamsungSpec;
  element: HTMLInputElement | HTMLSelectElement;
  /** 결과 화면과 표시가 가리키는 보이는 요소. 잠기는 칸은 감싼 요소다. */
  shown: HTMLElement;
}

function locate(
  document: Document,
  spec: SamsungSpec,
  name: string,
): SamsungControl | undefined {
  const element = document.querySelector(`#contents ${spec.selector}`);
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

/** 현재 단계에서 지금 보이는 칸. 명세가 없는 단계에서는 없다. */
export function samsungControls(document: Document): SamsungControl[] {
  const step = currentStep(document);
  return (
    step?.specs.flatMap(
      (spec) => locate(document, spec, step.prefix + spec.key) ?? [],
    ) ?? []
  );
}

/** handle이 지금도 같은 칸을 가리킬 때만 그 칸을 돌려준다. */
export function ownedSamsungControl(
  handle: FieldCandidateHandle,
): SamsungControl | undefined {
  if (!handle.sectionId?.startsWith("samsung-")) return undefined;
  const element = handle.elements[0] ?? handle.customElements?.[0];
  return element
    ? samsungControls(element.ownerDocument).find(
        ({ name, shown }) =>
          name === handle.candidate.domName && shown === element,
      )
    : undefined;
}

const shownValue = ({ element }: SamsungControl): string =>
  element instanceof HTMLSelectElement
    ? selectedLabel({ native: element })
    : element.value;

/** 글자를 직접 치지 않는 칸(선택 칸, 검색 칸, 잠긴 칸)의 화면 값. 다른 칸은 undefined. */
export function samsungCustomValue(
  handle: FieldCandidateHandle,
): string | undefined {
  const control = ownedSamsungControl(handle);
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
      ? binding?.type === "DERIVED" &&
        binding.recipe === expected.recipe &&
        binding.profileFieldKey === expected.profile
      : !!binding?.profileFieldKey &&
        [
          expected.profile,
          expected.fallback,
          expected.instead?.profile,
        ].includes(binding.profileFieldKey))
  );
}

function targetOf({ spec }: SamsungControl, value: string) {
  const trimmed = value.trim();
  return trimmed ? (spec.target ?? String)(trimmed) : undefined;
}

/** 칸의 값만으로 정할 수 없는 선택(주소의 우편번호, 고등학교의 소재지)에 쓰는 프로필. */
const profiles = new WeakMap<Document, Profile>();

export function prepareSamsung(document: Document, profile: Profile): void {
  profiles.set(document, profile);
}

function shows(
  { spec, element }: SamsungControl,
  shown: string,
  target: string,
): boolean {
  return spec.same
    ? spec.same(shown, target, profiles.get(element.ownerDocument))
    : shown.trim() === target;
}

/** 화면 값이 프로필 값과 같은 뜻인지. 이 어댑터의 칸이 아니면 undefined. */
export function samsungSameValue(
  handle: FieldCandidateHandle,
  item: Approval,
  shown: string,
  profileValue: string,
): boolean | undefined {
  const control = ownedSamsungControl(handle);
  if (!control || !approved(control, item)) return undefined;
  const target = targetOf(control, profileValue);
  return target !== undefined && shows(control, shown, target);
}

/**
 * 장애와 보훈은 종류와 해당없음을, 병역구분은 전역구분과 군복무중을, 고등학교 졸업구분은 재학
 * 상태와 검정고시를 한 칸에서 고른다.
 */
export function withSamsungStatus(
  analysis: FieldAnalysis,
  handle: FieldCandidateHandle | undefined,
  profile: Profile,
): FieldAnalysis {
  const binding = handle && ownedSamsungControl(handle)?.spec.binding;
  if (!binding || "recipe" in binding) return analysis;
  const { fallback, instead } = binding;
  if (instead) {
    const chosen = resolveValueBinding(profile, {
      type: "DIRECT",
      profileFieldKey: instead.profile,
    });
    if (chosen.status === "resolved" && chosen.value === instead.value)
      return withLookupKey(analysis, instead.profile);
  }
  return fallback ? withFallbackKey(analysis, profile, fallback) : analysis;
}

export function samsungStage(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): number | undefined {
  const control = ownedSamsungControl(handle);
  if (!control || !approved(control, item)) return undefined;
  return control.spec.second ? 2 : 1;
}

/** 주소를 고르려면 주소 칸에도 프로필의 우편번호가 필요하다. */
function expectedAddress(document: Document): AddressIdentity | undefined {
  const contact = profiles.get(document)?.contact;
  return (
    contact && {
      postalCode: contact.postalCode ?? "",
      address: contact.addressLine1 ?? "",
    }
  );
}

export function samsungRetained(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
): boolean {
  const control = ownedSamsungControl(handle);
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
export async function writeSamsungField(
  handle: FieldCandidateHandle,
  item: ReviewPlanItem,
  signal: AbortSignal,
  report?: FailureReporter,
  beforeMutation?: () => Promise<boolean>,
): Promise<boolean> {
  const control = ownedSamsungControl(handle);
  if (!control || !approved(control, item)) return false;
  if (samsungRetained(handle, item)) return true;
  const { spec, element } = control;
  const target = targetOf(control, item.profileValue ?? "");
  if (!target || shownValue(control) !== "" || spec.kind === "locked")
    return false;
  const document = element.ownerDocument;
  const expected = expectedAddress(document);
  const current = () =>
    !signal.aborted &&
    item.selected &&
    !item.disabled &&
    ownedSamsungControl(handle) !== undefined;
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
    const profile = profiles.get(document);
    if (result === "written" && profile && target === "검정고시")
      await answerPassMonth(document, profile, current);
    return result === "written" && samsungRetained(handle, item);
  }
  if (spec.kind === "address")
    return (
      !!expected && (await searchSamsungAddress(document, expected, current))
    );
  if (spec.kind === "search")
    return chooseFromSearch(
      element,
      spec.queries!(target),
      (names) => {
        const same = names.filter((name) => shows(control, name, target));
        return same.length === 1 ? same[0] : undefined;
      },
      current,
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
function requiredLabel(element: Element, tables: Step["tables"] = []): string {
  const cell = element.closest("td");
  const label = cell
    ? cell.closest("table")?.querySelectorAll("th")[cell.cellIndex]
    : element.closest(".formGroup")?.querySelector(".label");
  // 재학기간은 고른 졸업구분에 따라 이름이 바뀌어 따로 감싼다.
  const changing = label?.querySelector(".dateTermLabel");
  const name = [...((changing ?? label)?.childNodes ?? [])]
    .filter((node) => node.nodeType === Node.TEXT_NODE)
    .map((node) => node.textContent!.trim())
    .join("");
  // `점수/만점`처럼 한 열에 칸이 여럿이면 차례대로 나눈다.
  const controls = [...(cell?.querySelectorAll("input") ?? [])];
  const parts = name.split("/");
  const own =
    controls.length > 1 && controls.length === parts.length
      ? parts[controls.indexOf(element as HTMLInputElement)]
      : name;
  const row = cell?.closest("tr");
  const table = tables.find(({ form }) => element.closest(form));
  return row
    ? `${table ? `${table.title} ` : ""}${own} (${[...row.parentElement!.children].indexOf(row) + 1})`
    : name;
}

/** 화면에 보이는데 비어 있는 필수 칸. 확장이 시도하지 않는 칸도 화면 순서대로 모두 찾는다. */
export function samsungEmptyRequired(
  document: Document,
): { label: string; element: Element }[] {
  const owned = samsungControls(document);
  const tables = currentStep(document)?.tables;
  return [
    ...document.querySelectorAll<
      HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement
    >("#contents :is(input, select, textarea)[require]"),
  ].flatMap((element) => {
    // 첨부 입력은 숨어 있고, 올린 파일의 이름이 그 옆에 보인다.
    const upload = element.type === "file" && element.closest(".fileWrap");
    const visible =
      element instanceof HTMLSelectElement
        ? selectMenu(element)?.button
        : upload || element;
    if (
      !visible ||
      !isDisplayed(visible) ||
      element.value.trim() ||
      (upload && upload.parentElement!.querySelector(".attachedFile"))
    )
      return [];
    const control = owned.find((own) => own.element === element);
    return [
      {
        label:
          control?.spec.label ??
          uncollectedLabels[element.id] ??
          (requiredLabel(element, tables) || v1Text(visible)),
        element: control?.shown ?? visible,
      },
    ];
  });
}
