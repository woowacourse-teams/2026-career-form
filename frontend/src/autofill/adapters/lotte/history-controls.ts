import { debugCollectionSkip } from "../../debug/structural-diagnostics";
import type {
  ActionCandidateHandle,
  FieldCandidateHandle,
} from "../../dom/types";
import { lotteStep } from "./fingerprint";
import { customSelect, selectLabel, type CustomSelect } from "./select";

export const lotteHistorySectionId = "lotte-history";

/** 화면 안내의 최대 행 수: 경력 10개, 프로젝트 10개. */
export const lotteMaxRows = 10;

export type RowSpec = {
  kind: "text" | "month" | "textarea" | "select";
  /** 행 안의 `name`. 선택 칸은 `div.select-custom-group`의 `name`이다. */
  name: string;
  label: string;
  profile: string;
};

/**
 * 화면에서 확인한 행 묶음. 묶음은 `div.ui-form-section.<section>`이고 행은
 * `fieldset.form-field-body[name=<body>]`이다. 꺼진 묶음은 숨은 행 하나만 있다.
 */
const groups = {
  career: {
    section: "careerInfo",
    body: "career",
    profileSection: "career",
    fields: {
      companyName: { kind: "text", name: "compnm", label: "회사명", profile: "careers.career.companyName" },
      employmentStatus: { kind: "select", name: "inofficecd", label: "재직여부", profile: "careers.career.employmentStatus" },
      startMonth: { kind: "month", name: "workstayyyymm", label: "입사년월", profile: "careers.career.startDate" },
      endMonth: { kind: "month", name: "workendyyyymm", label: "퇴사년월", profile: "careers.career.endDate" },
      terminationReason: { kind: "text", name: "changereason", label: "이직사유", profile: "careers.career.terminationReason" },
      employmentType: { kind: "select", name: "hiretypecd", label: "고용형태", profile: "careers.career.employmentType" },
      department: { kind: "text", name: "deptnm", label: "부서", profile: "careers.career.department" },
      responsibilities: { kind: "textarea", name: "detaildesc", label: "수행업무", profile: "careers.career.responsibilities" },
    },
  },
  project: {
    section: "projectInfo",
    body: "project",
    profileSection: "project",
    fields: {
      name: { kind: "text", name: "projectnm", label: "프로젝트명", profile: "projects.project.projectName" },
      details: { kind: "textarea", name: "performdesc", label: "프로젝트 주요내용", profile: "projects.project.activityDetails" },
      organization: { kind: "text", name: "projectorgnm", label: "프로젝트 주관기관", profile: "projects.project.organization" },
      startMonth: { kind: "month", name: "workstayyyymm", label: "수행기간 시작년월", profile: "projects.project.startDate" },
      endMonth: { kind: "month", name: "workendyyyymm", label: "수행기간 종료년월", profile: "projects.project.endDate" },
      role: { kind: "text", name: "role", label: "프로젝트 담당업무", profile: "projects.project.role" },
    },
  },
} as const satisfies Record<
  string,
  {
    section: string;
    body: string;
    profileSection: string;
    fields: Record<string, RowSpec>;
  }
>;

export type LotteRowGroup = keyof typeof groups;
export const lotteRowGroups = Object.keys(groups) as LotteRowGroup[];

export const lotteRowProfileSection = (group: LotteRowGroup) =>
  groups[group].profileSection;

export interface LotteHistoryControl {
  group: LotteRowGroup;
  row: number;
  key: string;
  /** `lotte.<group>.<row>.<key>`: 백엔드 규칙 이름과 같다. */
  name: string;
  spec: RowSpec;
  /** 입력 하나, 또는 선택 칸의 숨은 native select. */
  elements: HTMLElement[];
  custom: HTMLButtonElement[];
  options: Map<string, HTMLElement>;
  select?: CustomSelect;
}

export const lotteHistoryName = (
  group: LotteRowGroup,
  row: number,
  key: string,
) => `lotte.${group}.${row}.${key}`;

export const lotteAddName = (group: LotteRowGroup) => `lotte.${group}.add`;

/** `lotte.<group>.<row>.<key>` 이름의 칸 명세. 행 번호가 화면 한도 밖이면 undefined. */
export function lotteHistorySpec(name: string | undefined): RowSpec | undefined {
  const match = /^lotte\.(\w+)\.(\d+)\.(\w+)$/.exec(name ?? "");
  if (!match || Number(match[2]) >= lotteMaxRows) return undefined;
  const fields: Record<string, RowSpec> | undefined =
    groups[match[1] as LotteRowGroup]?.fields;
  return fields && Object.hasOwn(fields, match[3]) ? fields[match[3]] : undefined;
}

function section(document: Document, group: LotteRowGroup) {
  return document.querySelector(
    `#step2 div.ui-form-section.${groups[group].section}`,
  );
}

/** 묶음의 항목 켜기 버튼. 켜면 사이트가 버튼에 `display: none`을 단다. */
function enableButton(root: Element): HTMLButtonElement | undefined {
  const buttons = root.querySelectorAll<HTMLButtonElement>(
    'button[name="enableBtn"]',
  );
  return buttons.length === 1 ? buttons[0] : undefined;
}

/** 보이는 행. 묶음 구조가 화면 계약과 다르면 undefined, 꺼져 있으면 []. */
export function lotteRows(
  document: Document,
  group: LotteRowGroup,
): HTMLFieldSetElement[] | undefined {
  const root = section(document, group);
  const enable = root && enableButton(root);
  if (!root || !enable) return undefined;
  const rows = Array.from(
    root.querySelectorAll<HTMLFieldSetElement>(
      `fieldset.form-field-body[name="${groups[group].body}"]`,
    ),
  );
  if (!rows.length) return undefined;
  return enable.style.display === "none" ? rows : [];
}

function only<T extends Element>(row: Element, selector: string): T | undefined {
  const found = row.querySelectorAll<T>(selector);
  return found.length === 1 ? found[0] : undefined;
}

function locate(
  row: HTMLFieldSetElement,
  spec: RowSpec,
): Pick<LotteHistoryControl, "elements" | "custom" | "options" | "select"> | undefined {
  if (spec.kind === "select") {
    const group = only(row, `div.select-custom-group[name="${spec.name}"]`);
    const native = group && only<HTMLSelectElement>(group, ":scope > select");
    const select = native && customSelect(native);
    if (!select) return undefined;
    return {
      elements: [select.native],
      custom: [select.trigger],
      options: new Map(
        [...select.native.options].map((option) => [option.value, option]),
      ),
      select,
    };
  }
  const element =
    spec.kind === "textarea"
      ? only<HTMLTextAreaElement>(row, `textarea[name="${spec.name}"]`)
      : only<HTMLInputElement>(row, `input[type="text"][name="${spec.name}"]`);
  if (!element || element.readOnly || element.disabled) return undefined;
  return { elements: [element], custom: [], options: new Map() };
}

export function lotteHistoryControls(
  document: Document,
): LotteHistoryControl[] {
  if (lotteStep(document) !== "history") return [];
  return lotteRowGroups.flatMap((group) => {
    const rows = lotteRows(document, group);
    if (!rows) {
      debugCollectionSkip(lotteAddName(group), "control-shape", "lotte-history-rows");
      return [];
    }
    return rows.slice(0, lotteMaxRows).flatMap((rowElement, row) =>
      Object.entries(groups[group].fields).flatMap(([key, spec]) => {
        const name = lotteHistoryName(group, row, key);
        const found = locate(rowElement, spec);
        if (!found) {
          debugCollectionSkip(name, "control-shape", "lotte-history-contract");
          return [];
        }
        return [{ group, row, key, name, spec, ...found }];
      }),
    );
  });
}

export function lotteHistoryValue(control: LotteHistoryControl): string {
  return control.select
    ? selectLabel(control.select)
    : (control.elements[0] as HTMLInputElement | HTMLTextAreaElement).value;
}

/** handle이 지금도 같은 행의 같은 칸을 가리킬 때만 그 칸을 돌려준다. */
export function ownedLotteHistoryControl(
  handle: FieldCandidateHandle,
): LotteHistoryControl | undefined {
  const name = handle.candidate.domName;
  const document = handle.elements[0]?.ownerDocument;
  if (
    handle.sectionId !== lotteHistorySectionId ||
    !name ||
    handle.candidate.domId !== name ||
    !document
  )
    return undefined;
  const control = lotteHistoryControls(document).find((c) => c.name === name);
  const custom = handle.customElements ?? [];
  return control &&
    control.elements.length === handle.elements.length &&
    control.elements.every((e, i) => e === handle.elements[i]) &&
    control.custom.length === custom.length &&
    control.custom.every((e, i) => e === custom[i])
    ? control
    : undefined;
}

export interface LotteAddAction {
  group: LotteRowGroup;
  name: string;
  /** 행이 없으면 항목 켜기, 있으면 마지막 행의 추가 버튼. */
  element: HTMLButtonElement;
  count: number;
  /** 행마다 칸 값의 요약. 행을 더한 뒤 기존 행이 바뀌지 않았는지 비교한다. */
  state(): string[];
}

export function lotteAddActions(document: Document): LotteAddAction[] {
  if (lotteStep(document) !== "history") return [];
  return lotteRowGroups.flatMap((group) => {
    const rows = lotteRows(document, group);
    const root = section(document, group);
    if (!rows || !root) return [];
    const last = rows.at(-1);
    const element = last
      ? only<HTMLButtonElement>(last, 'button[name="addBtn"]')
      : enableButton(root);
    if (!element) return [];
    const state = () =>
      (lotteRows(document, group) ?? []).map((row) =>
        JSON.stringify(
          Array.from(
            row.querySelectorAll<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>(
              "input, textarea, select",
            ),
            (control) => control.value,
          ),
        ),
      );
    return [{ group, name: lotteAddName(group), element, count: rows.length, state }];
  });
}

export function ownedLotteAddAction(
  handle: Pick<ActionCandidateHandle, "sectionId" | "candidate" | "element">,
): LotteAddAction | undefined {
  if (handle.sectionId !== lotteHistorySectionId) return undefined;
  const document = handle.element.ownerDocument;
  const action = lotteAddActions(document).find(
    (a) => a.name === handle.candidate.domName,
  );
  return action?.element === handle.element ? action : undefined;
}
