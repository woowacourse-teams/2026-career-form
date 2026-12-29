import { debugCollectionSkip } from "../../debug/structural-diagnostics";
import type {
  ActionCandidateHandle,
  FieldCandidateHandle,
} from "../../dom/types";
import type { EducationRowKind } from "../../profile/education-row-kind";
import { lotteStep } from "./fingerprint";
import { customSelect, selectLabel, type CustomSelect } from "./select";

export const lotteHistorySectionId = "lotte-history";

export type RowSpec = {
  /**
   * search: 화면의 학교·어학·자격 검색 창으로만 채우는 칸. amount: 만 원 단위 숫자 칸.
   */
  kind: "text" | "month" | "day" | "amount" | "textarea" | "select" | "search";
  /** 행 안의 선택자. 선택 칸은 `div.select-custom-group`을 가리킨다. */
  selector: string;
  label: string;
  profile: string;
  /**
   * 행 안의 검색 버튼. 칸 대신 이 버튼을 핸들로 등록한다. 검색 칸은 이 버튼으로 구분한다.
   * 사이트가 추가한 대학교 행의 학교명·전공은 읽기 전용이 아니다(2026-12-23 저장본).
   */
  opener?: string;
  /** 2: 같은 행의 학교·자격명·시험명이 채워진 뒤에 확인한다. */
  stage?: 2;
};

const input = (name: string) => `input[type="text"][name="${name}"]`;
const customGroup = (name: string) =>
  `div.select-custom-group[name="${name}"]`;
const spec = (
  kind: RowSpec["kind"],
  selector: string,
  label: string,
  profile: string,
): RowSpec => ({ kind, selector, label, profile });
/** 학교 검색 창을 여는 칸. 국내 학교 영역(`area`)의 검색 버튼으로만 연다. */
const schoolSearch = (
  area: string,
  field: string,
  label: string,
  profile: string,
  stage?: 2,
): RowSpec => ({
  ...spec("search", `[name="${area}"] input[name="${field}"]`, label, profile),
  opener: `[name="${area}"] button.bttn`,
  ...(stage ? { stage } : {}),
});
const rowSearch = (
  kind: RowSpec["kind"],
  field: string,
  label: string,
  profile: string,
  stage?: 2,
): RowSpec => ({
  ...spec(kind, input(field), label, profile),
  opener: "button.bttn",
  ...(stage ? { stage } : {}),
});

/** 학교 검색 창(화면 측정): 묶음마다 창, 국내·해외 라디오, 국내 학교 영역 이름이 다르다. */
export interface LotteSchoolSearch {
  popup: string;
  region: string;
  area: string;
}

export type LotteProfileRows = {
  category: "education" | "languages" | "certifications" | "careers" | "projects";
  section: string;
  /** 확인 필요에 항목 이름으로 적을 프로필 칸. */
  title: string;
  /** 프로필 섹션 항목 중 이 묶음의 행에 가는 항목(없으면 전부). */
  education?: (kind: EducationRowKind | undefined) => boolean;
};

type RowGroup = {
  root: string;
  /** 행 추가 동작의 이름. 켜기 버튼과 추가 버튼의 글자가 달라도 같은 동작으로 다시 찾는다. */
  label: string;
  /** 묶음 안 행 fieldset의 선택자. */
  rows: string;
  /** 항목 켜기 버튼이 있는 묶음. 꺼져 있으면 숨은 행 하나만 있다. */
  toggled: boolean;
  maxRows: number;
  /** 행에 차례로 가는 프로필 항목. 최종학력처럼 행이 아닌 칸은 없다. */
  profile?: LotteProfileRows;
  school?: LotteSchoolSearch;
  /** 골라져 있으면 묶음을 쓰지 않는 "해당없음" 상자. */
  notApplicable?: string;
  fields: Record<string, RowSpec>;
};

/**
 * 전문대학·대학교·대학원 행의 재학기간·학점 칸. 구조는 같고 학점 묶음 이름(`<prefix>Common2`)만
 * 다르다. 대학원은 프로필에 이수학점이 없다.
 */
const periodFields = (prefix: string, profile: string) => ({
  entranceMonth: spec("month", `div[name="entyyyymm"] input[type="text"]`, "입학년월", `${profile}.startDate`),
  entranceType: spec("select", customGroup("enttypecd"), "입학여부", `${profile}.${profile.endsWith("graduateSchool") ? "admissionType" : "transferStatus"}`),
  graduationMonth: spec("month", `div[name="gradyyyymm"] input[type="text"]`, "졸업년월", `${profile}.endDate`),
  graduationType: spec("select", customGroup("gradtypecd"), "졸업여부", `${profile}.completionStatus`),
  gpa: spec("text", input("creditavgpoint"), "학점", `${profile}.gpaScore`),
  gpaScale: spec("select", `div[name="${prefix}Common2"] div.select-custom-group`, "기준만점", `${profile}.gpaScale`),
});

const university = "education.university";
const graduate = "education.graduateSchool";
const language = "languages.languageTest";
const certificate = "certifications.certificate";
const career = "careers.career";
const project = "projects.project";

const notCollege = (kind: EducationRowKind | undefined) =>
  kind !== "JUNIOR_COLLEGE";
const isKind = (expected: EducationRowKind) => (kind: EducationRowKind | undefined) =>
  kind === expected;

/** 화면에서 확인한 행 묶음(2026-12-14·15 측정). 행마다 같은 id가 반복돼 칸은 행 안의 선택자로 찾는다. */
const groups = {
  finalEducation: {
    root: "div.eduInfo > div.form-field.none-bd",
    label: "최종학력",
    rows: ":scope > fieldset.form-field-body",
    toggled: false,
    maxRows: 1,
    fields: {
      level: spec("select", "div.select-custom-group", "최종학력", `${university}.latestEducationType`),
    },
  },
  highSchool: {
    root: "div.eduInfo > div.form-field.ancestor",
    label: "고등학교",
    rows: ":scope > fieldset.form-field-body",
    toggled: false,
    maxRows: 1,
    profile: { category: "education", section: "highSchool", title: "schoolName" },
    school: { popup: "ui-popup-findschool-typ01", region: "hs-region", area: "hsDomastic" },
    fields: {
      school: schoolSearch("hsDomastic", "schnmfull", "학교명", "education.highSchool.schoolName"),
      graduationMonth: spec("month", '[name="hsDomastic"] div[name="gradyyyymm"] input[type="text"]', "졸업일자", "education.highSchool.endDate"),
      location: spec("select", '[name="hsDomastic"] div.select-custom-group[name="location"]', "소재지", "education.highSchool.schoolRegion"),
    },
  },
  college: {
    root: 'div.eduInfo > div.form-field[name="collage"]',
    label: "전문대학",
    rows: ":scope > fieldset.form-field-body",
    toggled: false,
    maxRows: 1,
    profile: { category: "education", section: "university", title: "schoolName", education: isKind("JUNIOR_COLLEGE") },
    school: { popup: "ui-popup-findschool-typ02", region: "col-region", area: "colDomastic" },
    notApplicable: 'input[type="checkbox"][name="collageEnable"]',
    fields: {
      school: schoolSearch("colDomastic", "schnmfull", "학교명", `${university}.schoolName`),
      major: schoolSearch("colDomastic", "majornmfull", "전공명", `${university}.majorName`, 2),
      ...periodFields("col", university),
      credits: spec("text", input("finishpoint"), "이수학점", `${university}.totalCredits`),
    },
  },
  university: {
    root: 'div.eduInfo div.form-field[name="univ"]',
    label: "대학교 추가",
    rows: 'fieldset.form-field-body[name="univ"]',
    toggled: false,
    maxRows: 3,
    profile: { category: "education", section: "university", title: "schoolName", education: notCollege },
    school: { popup: "ui-popup-findschool-typ05", region: "univ-region", area: "univDomastic" },
    fields: {
      school: schoolSearch("univDomastic", "schnmfull", "학교명", `${university}.schoolName`),
      major: schoolSearch("univDomastic", "majornmfull", "주전공", `${university}.majorName`, 2),
      secondMajor: schoolSearch("univDomastic", "majornmfull2", "복수전공", `${university}.additionalMajorName`, 2),
      minor: schoolSearch("univDomastic", "majornmfull3", "부전공", `${university}.minorName`, 2),
      ...periodFields("univ", university),
      credits: spec("text", input("finishpoint"), "이수학점", `${university}.totalCredits`),
    },
  },
  master: {
    root: 'div.eduInfo > div.form-field[name="ms-group"]',
    label: "대학원(석사)",
    rows: 'fieldset.form-field-body[name="ms"]',
    toggled: false,
    maxRows: 1,
    profile: { category: "education", section: "graduateSchool", title: "schoolName", education: isKind("MASTER") },
    school: { popup: "ui-popup-findschool-typ08", region: "ms-region", area: "msDomastic" },
    fields: {
      school: schoolSearch("msDomastic", "schnmfull", "학교명", `${graduate}.schoolName`),
      major: schoolSearch("msDomastic", "majornmfull", "전공", `${graduate}.majorName`, 2),
      ...periodFields("ms", graduate),
      thesisTitle: spec("text", input("thesistitle"), "논문제목", `${graduate}.thesisTitle`),
      thesisSummary: spec("textarea", 'textarea[name="thesissummary"]', "논문내용", `${graduate}.thesisSummary`),
    },
  },
  doctor: {
    root: 'div.eduInfo > div.form-field[name="dr-group"]',
    label: "대학원(박사)",
    rows: 'fieldset.form-field-body[name="dr"]',
    toggled: false,
    maxRows: 1,
    profile: { category: "education", section: "graduateSchool", title: "schoolName", education: isKind("DOCTOR") },
    school: { popup: "ui-popup-findschool-typ11", region: "dr-region", area: "drDomastic" },
    fields: {
      school: schoolSearch("drDomastic", "schnmfull", "학교명", `${graduate}.schoolName`),
      major: schoolSearch("drDomastic", "majornmfull", "전공", `${graduate}.majorName`, 2),
      ...periodFields("dr", graduate),
      thesisTitle: spec("text", input("thesistitle"), "논문제목", `${graduate}.thesisTitle`),
      thesisSummary: spec("textarea", 'textarea[name="thesissummary"]', "논문내용", `${graduate}.thesisSummary`),
    },
  },
  language: {
    root: 'div.langInfo div.form-field[name="lang"]',
    label: "어학 추가",
    rows: 'fieldset.form-field-body[name="languageField"]',
    toggled: false,
    maxRows: 3,
    profile: { category: "languages", section: "languageTest", title: "testName" },
    fields: {
      language: rowSearch("search", "langType", "언어", `${language}.language`, 2),
      testName: rowSearch("search", "testNm", "시험명", `${language}.testName`),
      score: rowSearch("search", "scoreVal", "점수·등급", `${language}.grade`, 2),
      acquisitionDate: rowSearch("day", "examDate", "취득일자", `${language}.acquisitionDate`, 2),
    },
  },
  certificate: {
    root: 'div.qualInfo div.form-field[name="license"]',
    label: "자격 추가",
    rows: 'fieldset.form-field-body[name="licenseField"]',
    toggled: false,
    maxRows: 3,
    profile: { category: "certifications", section: "certificate", title: "name" },
    fields: {
      name: rowSearch("search", "licensename", "자격증명", `${certificate}.name`),
      issuer: rowSearch("search", "licenseorgnm", "발행기관", `${certificate}.issuer`, 2),
      acquisitionDate: spec("day", input("licensedate"), "취득일자", `${certificate}.acquisitionDate`),
      registrationNo: spec("text", input("input_licenseno"), "등록번호", `${certificate}.registrationNo`),
    },
  },
  // 경력사항을 켜지 않아도 보이는 칸이다.
  compensation: {
    root: "div.ui-form-section.careerInfo",
    label: "희망연봉·희망직급",
    rows: 'fieldset[name="career_master"]',
    toggled: false,
    maxRows: 1,
    fields: {
      salary: spec("amount", input("salary"), "희망연봉", "compensation.compensation.desiredSalary"),
      position: spec("select", customGroup("duty"), "희망직급", "compensation.compensation.desiredPosition"),
    },
  },
  career: {
    root: "div.ui-form-section.careerInfo",
    label: "경력 추가",
    rows: 'fieldset.form-field-body[name="career"]',
    toggled: true,
    maxRows: 10,
    profile: { category: "careers", section: "career", title: "companyName" },
    fields: {
      companyName: spec("text", input("compnm"), "회사명", `${career}.companyName`),
      employmentStatus: spec("select", customGroup("inofficecd"), "재직여부", `${career}.employmentStatus`),
      startMonth: spec("month", input("workstayyyymm"), "입사년월", `${career}.startDate`),
      endMonth: spec("month", input("workendyyyymm"), "퇴사년월", `${career}.endDate`),
      terminationReason: spec("text", input("changereason"), "이직사유", `${career}.terminationReason`),
      employmentType: spec("select", customGroup("hiretypecd"), "고용형태", `${career}.employmentType`),
      department: spec("text", input("deptnm"), "부서", `${career}.department`),
      responsibilities: spec("textarea", 'textarea[name="detaildesc"]', "수행업무", `${career}.responsibilities`),
    },
  },
  project: {
    root: "div.ui-form-section.projectInfo",
    label: "프로젝트 추가",
    rows: 'fieldset.form-field-body[name="project"]',
    toggled: true,
    maxRows: 10,
    profile: { category: "projects", section: "project", title: "projectName" },
    fields: {
      name: spec("text", input("projectnm"), "프로젝트명", `${project}.projectName`),
      details: spec("textarea", 'textarea[name="performdesc"]', "프로젝트 주요내용", `${project}.activityDetails`),
      organization: spec("text", input("projectorgnm"), "프로젝트 주관기관", `${project}.organization`),
      startMonth: spec("month", input("workstayyyymm"), "수행기간 시작년월", `${project}.startDate`),
      endMonth: spec("month", input("workendyyyymm"), "수행기간 종료년월", `${project}.endDate`),
      role: spec("text", input("role"), "프로젝트 담당업무", `${project}.role`),
    },
  },
} as const satisfies Record<string, RowGroup>;

export type LotteRowGroup = keyof typeof groups;
export const lotteRowGroups = Object.keys(groups) as LotteRowGroup[];

export const lotteRowGroup = (group: LotteRowGroup): RowGroup => groups[group];

export interface LotteHistoryControl {
  group: LotteRowGroup;
  row: number;
  key: string;
  /** `lotte.<group>.<row>.<key>`: 백엔드 규칙 이름과 같다. */
  name: string;
  spec: RowSpec;
  /** 행 fieldset. 검색 칸은 행 안의 검색 버튼을 쓴다. */
  rowElement: HTMLFieldSetElement;
  /** 입력 하나, 선택 칸의 숨은 native select, 또는 검색 칸의 검색 버튼. */
  elements: HTMLElement[];
  /** 글자·검색 칸의 화면 값이 들어 있는 입력. */
  valueElement?: HTMLInputElement | HTMLTextAreaElement;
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
  if (!match || !Object.hasOwn(groups, match[1])) return undefined;
  const group: RowGroup = groups[match[1] as LotteRowGroup];
  if (Number(match[2]) >= group.maxRows) return undefined;
  return Object.hasOwn(group.fields, match[3])
    ? group.fields[match[3]]
    : undefined;
}

function rootOf(document: Document, group: LotteRowGroup) {
  // `#step2 <root>` 한 선택자보다 step2 안에서만 찾는 편이 훨씬 빠르다(칸마다 불린다).
  return document.getElementById("step2")?.querySelector(groups[group].root) ?? null;
}

/** 묶음의 항목 켜기 버튼. 켜면 사이트가 버튼에 `display: none`을 단다. */
function enableButton(root: Element): HTMLButtonElement | undefined {
  const buttons = root.querySelectorAll<HTMLButtonElement>(
    'button[name="enableBtn"]',
  );
  return buttons.length === 1 ? buttons[0] : undefined;
}

/**
 * 보이는 행. 묶음 구조가 화면 계약과 다르면 undefined, 꺼져 있거나 "해당없음"이
 * 골라져 있거나 묶음이 숨겨져 있으면 []. 사이트는 대학원 묶음을 최종학력이 석사·박사일 때만
 * 보여 준다(2026-12-16 측정). 최종학력을 고른 뒤 다음 분석에서 나타나면 그때 쓴다.
 */
export function lotteRows(
  document: Document,
  group: LotteRowGroup,
): HTMLFieldSetElement[] | undefined {
  const config: RowGroup = groups[group];
  const root = rootOf(document, group);
  if (!root) return undefined;
  if (document.defaultView?.getComputedStyle(root).display === "none")
    return [];
  const rows = Array.from(
    root.querySelectorAll<HTMLFieldSetElement>(config.rows),
  );
  if (!rows.length) return undefined;
  if (config.notApplicable) {
    const box = only<HTMLInputElement>(root, config.notApplicable);
    if (!box) return undefined;
    if (box.checked) return [];
  }
  if (!config.toggled) return rows;
  const enable = enableButton(root);
  if (!enable) return undefined;
  return enable.style.display === "none" ? rows : [];
}

function only<T extends Element>(row: Element, selector: string): T | undefined {
  const found = row.querySelectorAll<T>(selector);
  return found.length === 1 ? found[0] : undefined;
}

function locate(
  row: HTMLFieldSetElement,
  spec: RowSpec,
): Pick<LotteHistoryControl, "elements" | "custom" | "options" | "select" | "valueElement"> | undefined {
  if (spec.kind === "select") {
    const group = only(row, spec.selector);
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
  const element = only<HTMLInputElement | HTMLTextAreaElement>(row, spec.selector);
  const editable =
    element instanceof HTMLTextAreaElement
      ? spec.kind === "textarea"
      : element instanceof HTMLInputElement &&
        element.type === "text" &&
        spec.kind !== "textarea" &&
        (!!spec.opener || !element.readOnly);
  if (!element || !editable || element.disabled) return undefined;
  const opener = spec.opener && only<HTMLButtonElement>(row, spec.opener);
  if (spec.opener && !opener) return undefined;
  return {
    elements: [opener || element],
    custom: [],
    options: new Map(),
    valueElement: element,
  };
}

/** 행 하나의 칸 하나. 칸 구조가 명세와 다르면 undefined. */
function rowControl(
  group: LotteRowGroup,
  row: number,
  key: string,
  rowElement: HTMLFieldSetElement,
): LotteHistoryControl | undefined {
  const spec: RowSpec = (groups[group] as RowGroup).fields[key];
  const found = locate(rowElement, spec);
  const name = lotteHistoryName(group, row, key);
  return found && { group, row, key, name, spec, rowElement, ...found };
}

export function lotteHistoryControls(
  document: Document,
): LotteHistoryControl[] {
  if (lotteStep(document) !== "history") return [];
  return lotteRowGroups.flatMap((group) => {
    const config: RowGroup = groups[group];
    const rows = lotteRows(document, group);
    if (!rows) {
      debugCollectionSkip(lotteAddName(group), "control-shape", "lotte-history-rows");
      return [];
    }
    return rows.slice(0, config.maxRows).flatMap((rowElement, row) =>
      Object.keys(config.fields).flatMap((key) => {
        const control = rowControl(group, row, key, rowElement);
        if (!control)
          debugCollectionSkip(
            lotteHistoryName(group, row, key),
            "control-shape",
            "lotte-history-contract",
          );
        return control ? [control] : [];
      }),
    );
  });
}

/**
 * 이름 하나의 칸. `lotteHistoryControls`에서 같은 이름을 찾은 것과 같지만 그 묶음의 그 행만
 * 읽는다. 소유 확인은 칸마다 자주 불려 표 전체를 매번 만들면 느리다.
 */
function lotteHistoryControl(
  document: Document,
  name: string,
): LotteHistoryControl | undefined {
  const match = /^lotte\.(\w+)\.(\d+)\.(\w+)$/.exec(name);
  if (!match || !lotteHistorySpec(name) || lotteStep(document) !== "history")
    return undefined;
  const group = match[1] as LotteRowGroup;
  const row = Number(match[2]);
  const rowElement = lotteRows(document, group)?.[row];
  return rowElement && rowControl(group, row, match[3], rowElement);
}

/** 화면 값. 사이트가 숫자 칸에 처음부터 넣어 두는 0은 빈 칸으로 읽는다. */
export function lotteHistoryValue(control: LotteHistoryControl): string {
  if (control.select) return selectLabel(control.select);
  const value = control.valueElement?.value ?? "";
  return control.spec.kind === "amount" && value === "0" ? "" : value;
}

/** 검색 칸의 화면 값. 핸들이 검색 버튼이라 검토 화면은 이 값을 읽는다. */
export function lotteSearchValue(
  handle: FieldCandidateHandle,
): string | undefined {
  if (handle.sectionId !== lotteHistorySectionId) return undefined;
  const control = ownedLotteHistoryControl(handle);
  return control?.spec.opener ? lotteHistoryValue(control) : undefined;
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
  const control = lotteHistoryControl(document, name);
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
  /** 켜진 묶음은 마지막 행의 추가 버튼, 꺼진 묶음은 항목 켜기. */
  element: HTMLButtonElement;
  count: number;
  label: string;
  /** 행마다 칸 값의 요약. 행을 더한 뒤 기존 행이 바뀌지 않았는지 비교한다. */
  state(): string[];
}

export function lotteAddActions(document: Document): LotteAddAction[] {
  if (lotteStep(document) !== "history") return [];
  return lotteRowGroups.flatMap((group) => {
    const rows = lotteRows(document, group);
    const root = rootOf(document, group);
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
    return [
      {
        group,
        name: lotteAddName(group),
        label: groups[group].label,
        element,
        count: rows.length,
        state,
      },
    ];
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
