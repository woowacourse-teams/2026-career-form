import { debugCollectionSkip } from "../../debug/structural-diagnostics";
import type { FieldCandidateHandle } from "../../dom/types";
import { lotteStep } from "./fingerprint";
import { customSelect, selectLabel, type CustomSelect } from "./select";

export const lottePersonalSectionId = "lotte-personal";

type Spec =
  | { kind: "text"; id: string; label: string; profile?: string }
  | { kind: "address"; id: string; label: string; profile: string }
  | {
      kind: "date";
      id: string;
      label: string;
      profile: string;
      service: true;
    }
  | {
      kind: "select";
      id: string;
      label: string;
      profile: string;
      service?: true;
    }
  | {
      kind: "radio";
      name: string;
      label: string;
      options: Record<string, string>;
      profile: string;
    };

/** 화면에서 확인한 개인정보 패널 칸. 병역 하위 칸(`service`)은 복무 형태를 고른 뒤에만 쓴다. */
export const lottePersonalSpecs = {
  englishName: { kind: "text", id: "nmeng", label: "영문이름" },
  nationality: {
    kind: "select",
    id: "nationcd",
    label: "국적",
    profile: "personal.personal.nationality",
  },
  address: {
    kind: "address",
    id: "address",
    label: "주소",
    profile: "contact.contact.addressLine1",
  },
  addressDetail: {
    kind: "address",
    id: "addrdetail",
    label: "상세주소",
    profile: "contact.contact.addressLine2",
  },
  veteranRate: {
    kind: "radio",
    name: "veteransrate",
    label: "보훈",
    options: { "0": "비대상", "5": "5% 가점대상", "10": "10% 가점대상" },
    profile: "veteran.veteran.veteranStatus",
  },
  disability: {
    kind: "radio",
    name: "defectyn",
    label: "장애",
    options: { N: "비대상", Y: "대상" },
    profile: "disability.disability.disabilityStatus",
  },
  militaryType: {
    kind: "select",
    id: "armytypecd",
    label: "병역여부",
    profile: "military.military.militaryType",
  },
  militaryBranch: {
    kind: "select",
    id: "warloadcd",
    label: "군별",
    profile: "military.military.militaryBranch",
    service: true,
  },
  militarySpecialty: {
    kind: "select",
    id: "armybranchcd",
    label: "병과",
    profile: "military.military.militarySpecialty",
    service: true,
  },
  militaryRank: {
    kind: "select",
    id: "armyrankcd",
    label: "계급",
    profile: "military.military.militaryRank",
    service: true,
  },
  serviceStartDate: {
    kind: "date",
    id: "armysta",
    label: "입대년월일",
    profile: "military.military.serviceStartDate",
    service: true,
  },
  serviceEndDate: {
    kind: "date",
    id: "armyend",
    label: "전역년월일",
    profile: "military.military.serviceEndDate",
    service: true,
  },
} as const satisfies Record<string, Spec>;

export type LottePersonalKey = keyof typeof lottePersonalSpecs;
export const lottePersonalSpec = (key: LottePersonalKey): Spec =>
  lottePersonalSpecs[key];
export const lottePersonalName = (key: LottePersonalKey) =>
  `lotte.personal.${key}`;
const keys = Object.keys(lottePersonalSpecs) as LottePersonalKey[];

/** 복무 형태 선택지: 이 값일 때만 병역 하위 칸이 의미를 가진다(화면 라벨 그대로). */
const servedTypes = /\(전역\(예정\)\)$/;

export interface LottePersonalControl {
  key: LottePersonalKey;
  /** text·date: 입력 하나, radio: 같은 name의 입력들, select: 숨은 native select, address: 주소찾기 버튼. */
  elements: HTMLElement[];
  /** address: 잠긴 입력. */
  valueElement?: HTMLInputElement;
  custom: HTMLButtonElement[];
  /** radio 값 -> 입력, select 값 -> native option. */
  options: Map<string, HTMLElement>;
  select?: CustomSelect;
}

type Located =
  | { status: "absent" }
  | {
      status: "malformed";
      reason: Parameters<typeof debugCollectionSkip>[1];
    }
  | { status: "ok"; control: LottePersonalControl };

const text = (element: Element | null | undefined) =>
  element?.textContent?.replace(/\s+/g, " ").trim() ?? "";

export interface LotteAddressInputs {
  opener: HTMLButtonElement;
  postalCode: HTMLInputElement;
  address: HTMLInputElement;
  addressDetail: HTMLInputElement;
}

/** 사이트의 주소 창이 채우는 세 칸과 그 창을 여는 버튼. 세 칸은 모두 잠겨 있다. */
export function lotteAddressInputs(
  document: Document,
): LotteAddressInputs | undefined {
  const opener = document.getElementById("goPopAddr");
  const [postalCode, address, addressDetail] = [
    "zipcd",
    lottePersonalSpecs.address.id,
    lottePersonalSpecs.addressDetail.id,
  ].map((id) => document.getElementById(id));
  return opener instanceof HTMLButtonElement &&
    !opener.disabled &&
    postalCode instanceof HTMLInputElement &&
    address instanceof HTMLInputElement &&
    addressDetail instanceof HTMLInputElement
    ? { opener, postalCode, address, addressDetail }
    : undefined;
}

function locate(document: Document, key: LottePersonalKey): Located {
  const spec = lottePersonalSpec(key);
  if (spec.kind === "radio") return locateRadio(document, key, spec);
  const element = document.getElementById(spec.id);
  if (!element) return { status: "absent" };
  if (key === "address" || key === "addressDetail") {
    const inputs = lotteAddressInputs(document);
    return inputs
      ? {
          status: "ok",
          control: {
            key,
            elements: [inputs.opener],
            custom: [],
            options: new Map(),
            valueElement: inputs[key],
          },
        }
      : { status: "malformed", reason: "control-shape" };
  }
  if (spec.kind === "select") {
    const select = customSelect(element);
    if (!select) return { status: "malformed", reason: "control-shape" };
    return {
      status: "ok",
      control: {
        key,
        elements: [select.native],
        custom: [select.trigger],
        options: new Map(
          [...select.native.options].map((option) => [option.value, option]),
        ),
        select,
      },
    };
  }
  if (
    !(element instanceof HTMLInputElement) ||
    element.type !== "text" ||
    element.readOnly ||
    element.disabled
  )
    return { status: "malformed", reason: "control-shape" };
  return {
    status: "ok",
    control: { key, elements: [element], custom: [], options: new Map() },
  };
}

function locateRadio(
  document: Document,
  key: LottePersonalKey,
  spec: Extract<Spec, { kind: "radio" }>,
): Located {
  const inputs = Array.from(
    document.querySelectorAll<HTMLInputElement>(
      `input[type="radio"][name="${spec.name}"]`,
    ),
  );
  if (!inputs.length) return { status: "absent" };
  const options = new Map<string, HTMLElement>();
  for (const input of inputs) {
    const label = input.id
      ? document.querySelector(`label[for="${CSS.escape(input.id)}"]`)
      : null;
    if (
      spec.options[input.value as keyof typeof spec.options] !== text(label) ||
      options.has(input.value) ||
      input.disabled
    )
      return { status: "malformed", reason: "label-mismatch" };
    options.set(input.value, input);
  }
  if (options.size !== Object.keys(spec.options).length)
    return { status: "malformed", reason: "label-mismatch" };
  return {
    status: "ok",
    control: { key, elements: inputs, custom: [], options },
  };
}

export function lottePersonalControls(
  document: Document,
): LottePersonalControl[] {
  if (lotteStep(document) !== "personal") return [];
  return keys.flatMap((key) => {
    const found = locate(document, key);
    if (found.status === "malformed")
      debugCollectionSkip(
        lottePersonalName(key),
        found.reason,
        "lotte-personal-contract",
      );
    return found.status === "ok" ? [found.control] : [];
  });
}

/** 화면 값(프로필 라벨 기준). 비어 있으면 "", 읽을 수 없으면 undefined. */
export function lottePersonalValue(
  control: LottePersonalControl,
): string | undefined {
  const spec = lottePersonalSpec(control.key);
  if (spec.kind === "select") return selectLabel(control.select!);
  if (spec.kind === "radio") {
    const checked = (control.elements as HTMLInputElement[]).filter(
      (input) => input.checked,
    );
    if (checked.length > 1) return undefined;
    return checked.length
      ? spec.options[checked[0].value as keyof typeof spec.options]
      : "";
  }
  return (control.valueElement ?? (control.elements[0] as HTMLInputElement))
    .value;
}

/** 주소 칸의 화면 값. 핸들이 주소찾기 버튼이라 검토와 결과 화면은 이 값을 읽는다. */
export function lotteAddressValue(
  handle: FieldCandidateHandle,
): string | undefined {
  return ownedLottePersonalControl(handle)?.valueElement?.value;
}

export function lotteServiceSelected(document: Document): boolean {
  const type = lottePersonalControls(document).find(
    (control) => control.key === "militaryType",
  );
  return !!type && servedTypes.test(lottePersonalValue(type) ?? "");
}

export const isLotteServiceKey = (key: LottePersonalKey) =>
  "service" in lottePersonalSpec(key);

/** handle이 지금도 같은 롯데 개인정보 칸을 가리킬 때만 그 칸을 돌려준다. */
export function ownedLottePersonalControl(
  handle: FieldCandidateHandle,
): LottePersonalControl | undefined {
  const domName = handle.candidate.domName;
  if (
    handle.sectionId !== lottePersonalSectionId ||
    !domName ||
    handle.candidate.domId !== domName
  )
    return undefined;
  const key = keys.find((k) => lottePersonalName(k) === domName);
  const document = handle.elements[0]?.ownerDocument;
  if (!key || !document) return undefined;
  const control = lottePersonalControls(document).find((c) => c.key === key);
  const custom = handle.customElements ?? [];
  return control &&
    control.elements.length === handle.elements.length &&
    control.elements.every((e, i) => e === handle.elements[i]) &&
    control.custom.length === custom.length &&
    control.custom.every((e, i) => e === custom[i])
    ? control
    : undefined;
}
