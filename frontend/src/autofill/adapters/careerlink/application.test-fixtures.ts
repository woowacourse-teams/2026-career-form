import { createEmptyProfile, type Profile } from "../../../profile/model";
import { setHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  careerlinkUrl,
  countForbiddenClicks,
  emptySectionCard,
  pageActions,
  personalCard,
  personalFields,
  toggleGroup,
  wireDates,
  wireToggles,
} from "./careerlink.test-fixtures";

/**
 * 커리어링크 지원서의 합성 화면. 저장본과 공개 화면 코드에서 확인한 동작만 흉내 낸다:
 * 추가를 누르면 빈 줄과 입력 창이 함께 생기고, 저장하면 창이 닫히며 줄이 남는다.
 */
type FieldKind =
  "date" | "toggle" | "search" | "select" | "text" | "area" | "check";
interface FieldModel {
  kind: FieldKind;
  name?: string;
  options?: readonly string[];
  locked?: true;
  /** 다른 칸의 값에 따라 보인다. */
  shownWhen?: (values: Values) => boolean;
}
type Values = Record<string, string>;

const regions = ["서울", "부산", "경기"];
const secondMajor = ["부전공", "복수전공", "이중전공", "해당없음"];
const fields = {
  start: { kind: "date" },
  end: { kind: "date" },
  acquired: { kind: "date" },
  origin: { kind: "toggle", options: ["국내", "국외"] },
  country: { kind: "search", shownWhen: (v) => v.origin === "국외" },
  school: { kind: "search" },
  major: { kind: "search" },
  second: { kind: "toggle", options: secondMajor },
  secondName: {
    kind: "search",
    shownWhen: (v) => !!v.second && v.second !== "해당없음",
  },
  transfer: { kind: "toggle", options: ["신규입학", "편입"] },
  completion: {
    kind: "select",
    name: "grdt_gbcd",
    options: ["졸업", "졸업예정", "재학중", "휴학중", "수료", "중퇴"],
  },
  scale: {
    kind: "select",
    name: "bsic_grd_scrg_gbcd",
    options: ["4.0", "4.3", "4.5", "100"],
  },
  gpa: { kind: "text", name: "GRD_SCRG" },
  attendance: { kind: "select", name: "dnn_gbcd", options: ["주간", "야간"] },
  region: { kind: "select", name: "sido_gbcd", options: regions },
  branch: { kind: "select", name: "schl_brn_gbcd", options: ["본교", "분교"] },
  line: {
    kind: "select",
    name: "univ_line_gbcd",
    options: ["공학계열", "인문계열"],
  },
  degree: { kind: "select", name: "grdscl_gbcd", options: ["석사", "박사"] },
  ged: { kind: "check" },
  language: { kind: "select", name: "lang_gbcd", options: ["영어", "중국어"] },
  exam: { kind: "search" },
  score: {
    kind: "text",
    name: "max_scrg",
    shownWhen: (v) => v.exam === "TOEIC" || v.exam === "TOEIC Speaking",
  },
  level: {
    kind: "select",
    name: "lvl_list",
    options: ["Intermediate Mid3", "Intermediate High", "Advanced Low"],
    shownWhen: (v) => v.exam === "OPIc" || v.exam === "TOEIC Speaking",
  },
  examNo: { kind: "text", name: "EXAM_REG_NO" },
  certificate: { kind: "search" },
  requiredCertificate: {
    kind: "select",
    name: "lcns_cd",
    options: ["합성안전기사"],
  },
  issuer: { kind: "text", name: "LCNS_PBLC", locked: true },
  certificateNo: { kind: "text", name: "LCNS_REG_NO" },
  company: { kind: "search" },
  department: { kind: "text", name: "CARR_DEPT" },
  hire: {
    kind: "select",
    name: "hire_form_gbcd",
    options: ["정규직", "계약직", "인턴직", "파견직", "기타"],
  },
  position: { kind: "text", name: "PSTN" },
  tasks: { kind: "area", name: "RSPT_TSK" },
  status: {
    kind: "select",
    name: "hlof_gbcd",
    options: ["재직 중", "퇴사"],
  },
  reason: { kind: "text", name: "RETR_RSN" },
  salary: { kind: "text", name: "CARR_ANIC" },
} satisfies Record<string, FieldModel>;
type FieldKey = keyof typeof fields;

/** 검색 목록. 선택지 글자와, 고르면 화면이 스스로 채우는 칸. */
type ListItem = {
  text: string;
  label?: string;
  fills?: Values;
  /** 직접입력 선택지. 목록에 있는 항목과 달리 구분 칩이 없다. */
  direct?: true;
};
const fillers = (name: string) =>
  Array.from({ length: 40 }, (_, i) => ({ text: `${name} ${i + 1}분원` }));
export const lists: Record<string, ListItem[]> = {
  highSchool: [
    {
      text: "가상고등학교(부산)",
      label: "가상고등학교",
      fills: { region: "부산" },
    },
    {
      text: "가상고등학교(서울)",
      label: "가상고등학교",
      fills: { region: "서울" },
    },
  ],
  university: [
    ...fillers("합성대학교"),
    { text: "합성대학교", fills: { region: "경기", branch: "본교" } },
    { text: "가상전문대학", fills: { region: "부산", branch: "본교" } },
    { text: "합성대학원", fills: { region: "서울", branch: "본교" } },
  ],
  major: [
    { text: "컴퓨터공학과", fills: { line: "공학계열" } },
    { text: "국어국문학과" },
    { text: "기계과", fills: { line: "공학계열" } },
  ],
  exam: [{ text: "OPIc" }, { text: "TOEIC" }, { text: "TOEIC Speaking" }],
  certificate: [
    {
      text: "가상개발자(가상자격) | 가상공단",
      label: "가상개발자",
      fills: { issuer: "가상공단" },
    },
    {
      text: "합성기사 | 가상공단",
      label: "합성기사",
      fills: { issuer: "가상공단" },
    },
    {
      text: "합성기사 | 다른협회",
      label: "합성기사",
      fills: { issuer: "다른협회" },
    },
    {
      text: "모의기사 | 가상공단",
      label: "모의기사",
      fills: { issuer: "가상공단" },
    },
  ],
  company: [{ text: "가상상사" }],
  country: [{ text: "미국" }],
};
const listOf = (code: string, key: FieldKey) =>
  key === "school"
    ? code === "HISC_INFO"
      ? "highSchool"
      : "university"
    : key === "major" || key === "secondName"
      ? "major"
      : key;

/** [칸, 라벨, 필수 여부] */
type Layout = readonly [FieldKey, string, boolean?];
interface SectionShape {
  title: string;
  max?: number;
  fields: readonly Layout[];
}
export type PageShape = Record<string, SectionShape>;

const dates = (required = true): Layout[] => [
  ["start", "재학기간(시작일)", required],
  ["end", "재학기간(종료일)", required],
];
const worked: Layout[] = [
  ["start", "근무기간(시작일)", true],
  ["end", "근무기간(종료일)", true],
];
const grade: Layout[] = [
  ["scale", "기준 학점", true],
  ["gpa", "학점", true],
];
const origin: Layout[] = [
  ["origin", "국내/국외"],
  ["country", "국가", true],
];
const second: Layout[] = [
  ["second", "제2전공 여부", true],
  ["secondName", "부전공/복수전공", true],
];

/** 비교한 회사 네 곳의 구역 순서, 칸 순서, 라벨, 필수 여부. */
export const pageShapes = {
  datesFirst: {
    HISC_INFO: {
      title: "고등학교",
      fields: [
        ...dates(),
        ["school", "학교명", true],
        ["ged", "검정고시"],
        ["completion", "졸업구분", true],
        ["region", "학교소재지", true],
      ],
    },
    COLLEGE_INFO: {
      title: "전문대학",
      fields: [
        ...dates(),
        ...origin,
        ["school", "학교명", true],
        ["major", "주전공", true],
        ...second,
        ["completion", "졸업 구분", true],
        ...grade,
        ["attendance", "주/야간", true],
        ["transfer", "편입여부", true],
        ["region", "학교소재지", true],
      ],
    },
    UNIV_INFO: {
      title: "대학교",
      fields: [
        ...dates(),
        ...origin,
        ["school", "학교명", true],
        ["major", "주전공", true],
        ...second,
        ["completion", "졸업 구분", true],
        ...grade,
        ["attendance", "주/야간", true],
        ["transfer", "편입여부", true],
        ["region", "학교소재지", true],
      ],
    },
    GRDSCL_INFO: {
      title: "대학원",
      fields: [
        ...dates(),
        ...origin,
        ["school", "학교명", true],
        ["degree", "대학원 구분", true],
        ["major", "주전공", true],
        ["completion", "졸업 구분", true],
        ...grade,
        ["attendance", "주/야간", true],
        ["region", "학교소재지", true],
      ],
    },
    LANG_EXAM_INFO: {
      title: "어학능력",
      fields: [
        ["language", "언어구분", true],
        ["exam", "시험명", true],
        ["score", "점수", true],
        ["level", "등급", true],
        ["acquired", "취득일자", true],
      ],
    },
    LIMIT_LCNS_1_INFO: {
      title: "필수 자격사항",
      max: 1,
      fields: [
        ["requiredCertificate", "자격증명", true],
        ["issuer", "발행처", true],
        ["acquired", "취득일자", true],
        ["certificateNo", "자격증번호"],
      ],
    },
    LCNS_INFO: {
      title: "추가 자격사항",
      fields: [
        ["certificate", "자격증명", true],
        ["issuer", "발행처", true],
        ["acquired", "취득일자", true],
        ["certificateNo", "자격증번호"],
      ],
    },
    CARR_INFO: {
      title: "경력사항",
      fields: [
        ...worked,
        ["company", "회사명", true],
        ["department", "근무부서", true],
        ["hire", "고용형태", true],
        ["position", "직책(직급)", true],
        ["tasks", "담당업무", true],
        ["status", "재직 여부"],
        ["reason", "퇴직 사유"],
      ],
    },
  },
  schoolFirst: {
    HISC_INFO: {
      title: "고등학교",
      fields: [
        ["school", "학교명", true],
        ["region", "학교소재지", true],
        ["ged", "검정고시"],
        ["completion", "졸업구분", true],
        ...dates(),
      ],
    },
    COLLEGE_INFO: {
      title: "전문대학",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ["major", "주전공", true],
        ["line", "전공계열", true],
        ...second,
        ["region", "학교소재지", true],
        ...grade,
        ["completion", "졸업 구분", true],
        ...dates(),
        ["attendance", "주/야간", true],
        ["branch", "본/분교", true],
        ["transfer", "편입여부", true],
      ],
    },
    UNIV_INFO: {
      title: "대학교",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ["major", "주전공", true],
        ["line", "전공계열", true],
        ...second,
        ["region", "학교소재지", true],
        ...grade,
        ["completion", "졸업 구분", true],
        ...dates(),
        ["attendance", "주/야간", true],
        ["branch", "본/분교", true],
        ["transfer", "편입여부", true],
      ],
    },
    GRDSCL_INFO: {
      title: "대학원",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ["degree", "대학원 구분", true],
        ["line", "전공계열", true],
        ["major", "주전공", true],
        ["region", "학교소재지", true],
        ...grade,
        ["completion", "졸업 구분", true],
        ...dates(),
        ["attendance", "주/야간", true],
        ["branch", "본/분교", true],
      ],
    },
    CARR_INFO: {
      title: "경력사항",
      fields: [
        ["company", "회사명", true],
        ...worked,
        ["department", "부서명", true],
        ["position", "최종직위", true],
        ["hire", "고용형태", true],
        ["salary", "연봉", true],
        ["reason", "퇴직 사유"],
        ["tasks", "담당업무", true],
      ],
    },
    LCNS_INFO: {
      title: "자격사항",
      fields: [
        ["certificate", "자격증명", true],
        ["certificateNo", "자격증번호", true],
        ["acquired", "취득일", true],
        ["issuer", "발행처", true],
      ],
    },
    LANG_EXAM_INFO: {
      title: "외국어시험",
      fields: [
        ["language", "언어구분", true],
        ["exam", "시험명", true],
        ["score", "점수", true],
        ["level", "등급", true],
        ["acquired", "취득시기", true],
        ["examNo", "등록번호", true],
      ],
    },
  },
  latestFirst: {
    GRDSCL_INFO: {
      title: "대학원",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ...dates(),
        ["degree", "대학원 구분", true],
        ["major", "주전공", true],
        ...grade,
        ["attendance", "주/야간", true],
        ["branch", "본/분교", true],
        ["completion", "졸업 구분", true],
        ["region", "학교소재지", true],
      ],
    },
    UNIV_INFO: {
      title: "대학교",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ...dates(),
        ["major", "주전공", true],
        ...grade,
        ["completion", "졸업 구분", true],
        ["attendance", "주/야간", true],
        ["branch", "본/분교", true],
        ["region", "학교소재지", true],
        ["transfer", "편입여부", true],
      ],
    },
    COLLEGE_INFO: {
      title: "전문대학",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ...dates(),
        ["major", "주전공", true],
        ...grade,
        ["completion", "졸업 구분", true],
        ["attendance", "주/야간", true],
        ["branch", "본/분교", true],
        ["transfer", "편입여부", true],
        ["region", "학교소재지", true],
      ],
    },
    HISC_INFO: {
      title: "고등학교",
      fields: [
        ["school", "학교명", true],
        ...dates(),
        ["ged", "검정고시"],
        ["completion", "졸업구분", true],
        ["region", "학교소재지", true],
      ],
    },
    CARR_INFO: {
      title: "경력사항",
      fields: [
        ["company", "회사명", true],
        ...worked,
        ["hire", "고용형태", true],
        ["position", "직급", true],
        ["status", "재직 여부", true],
        ["reason", "퇴직 사유", true],
        ["salary", "연봉", true],
        ["tasks", "담당업무", true],
      ],
    },
    LCNS_INFO: {
      title: "자격증",
      fields: [
        ["certificate", "자격증명", true],
        ["issuer", "발행처", true],
        ["acquired", "취득시기", true],
        ["certificateNo", "등록번호"],
      ],
    },
    LANG_EXAM_INFO: {
      title: "외국어시험",
      fields: [
        ["language", "언어구분", true],
        ["exam", "시험명", true],
        ["score", "점수", true],
        ["level", "등급", true],
        ["acquired", "취득시기", true],
        ["examNo", "등록번호"],
      ],
    },
  },
  statusFirst: {
    HISC_INFO: {
      title: "고등학교",
      fields: [
        ["completion", "졸업구분", true],
        ["ged", "검정고시"],
        ["school", "학교명"],
        ["region", "학교소재지", true],
        ...dates(),
      ],
    },
    COLLEGE_INFO: {
      title: "전문대학",
      fields: [
        ...origin,
        ["school", "학교명"],
        ["region", "학교소재지", true],
        ["branch", "본/분교"],
        ["completion", "졸업 구분", true],
        ...dates(),
        ["major", "주전공", true],
        ["transfer", "편입여부"],
        ...grade,
      ],
    },
    UNIV_INFO: {
      title: "대학교",
      fields: [
        ...origin,
        ["school", "학교명", true],
        ["region", "학교소재지", true],
        ["branch", "본/분교"],
        ["completion", "졸업 구분", true],
        ...dates(),
        ["major", "주전공", true],
        ["transfer", "편입여부"],
        ...grade,
      ],
    },
    CARR_INFO: {
      title: "경력사항",
      fields: [
        ["hire", "고용형태", true],
        ["status", "재직 여부"],
        ...worked,
        ["company", "회사명", true],
        ["department", "근무부서"],
        ["position", "직급"],
        ["tasks", "담당업무"],
      ],
    },
    LANG_EXAM_INFO: {
      title: "외국어시험",
      fields: [
        ["language", "언어구분", true],
        ["exam", "시험명", true],
        ["examNo", "등록번호"],
        ["acquired", "취득시기"],
        ["level", "등급", true],
        ["score", "점수", true],
      ],
    },
    LCNS_INFO: {
      title: "자격증",
      fields: [
        ["certificate", "자격증명", true],
        ["issuer", "발행처", true],
        ["acquired", "취득시기"],
        ["certificateNo", "등록번호"],
      ],
    },
  },
} as const satisfies Record<string, PageShape>;

/** 줄을 감싸는 요소가 하나 더 있는 구역(공개 화면 코드에서 확인). */
const wrappedRows = new Set([
  "LANG_EXAM_INFO",
  "LIMIT_LCNS_1_INFO",
  "LCNS_INFO",
  "CARR_INFO",
]);

export interface PageOptions {
  /** 필수 자격 구역의 선택지. */
  requiredCertificate?: string;
  /** 쓸 수 있는 기본정보 칸. */
  personal?: readonly (keyof typeof personalFields)[];
  /** 이 구역의 저장은 실패한다: 알림만 뜨고 창이 남는다. */
  failSave?: string;
  /** 직접입력을 허용하지 않는 화면. */
  directEntry?: boolean;
  /** 이 시험을 고르면 외부 기관 조회 안내 창이 뜬다. */
  noticeExam?: string;
}

export interface CareerlinkPage {
  rows(code: string): Values[];
  dialog(): HTMLElement | null;
  /** 창 안의 칸에 사용자가 직접 넣는다. */
  userFills(key: FieldKey, value: string): void;
  userSaves(): void;
  userCloses(): void;
  userAddsRow(code: string, values: Values): void;
  counts: { add: number; save: number; close: number };
  forbiddenClicks(): number;
}

const listRowHeight = 40;
const renderedOptions = 13;

let postings = 0;

export function mountApplication(
  shape: PageShape,
  options: PageOptions = {},
): CareerlinkPage {
  // jsdom은 문서를 다시 쓴다. 공고 주소를 바꿔 새로 연 페이지로 만든다.
  setHplacePage(`${careerlinkUrl}${++postings}`);
  document.head.replaceChildren();
  document.body.innerHTML = `<div id="root">
    ${personalCard(
      (options.personal ?? ["koreanName"])
        .map((key) => personalFields[key])
        .join(""),
    )}
    ${Object.entries(shape)
      .map(([code, { title }]) => emptySectionCard(code, title))
      .join("")}
    ${pageActions}</div>`;
  wireToggles(document.body);
  wireDates(document.body);
  const forbiddenClicks = countForbiddenClicks();
  const saved = new Map<string, Values[]>();
  const counts = { add: 0, save: 0, close: 0 };
  let open:
    | { code: string; root: HTMLElement; values: Values; draw(): void }
    | undefined;
  let listsLoaded = false;

  const drawRows = (code: string, draft = false) => {
    const card = document.getElementById(`center-${code}`)!;
    card.querySelector('[class*="CardContent-root"]')?.remove();
    const rows = saved.get(code) ?? [];
    const count = rows.length + (draft ? 1 : 0);
    (card.querySelector(".resume-card-empty-text") as HTMLElement).hidden =
      count > 0;
    if (!count) return;
    const content = document.createElement("div");
    content.className = "CareerCardContent-root";
    const holder = wrappedRows.has(code)
      ? content.appendChild(document.createElement("div"))
      : content;
    for (let row = 0; row < count; row++) {
      const element = holder.appendChild(document.createElement("div"));
      const values = rows[row];
      element.innerHTML = `<h6></h6><button type="button"><svg></svg></button>`;
      // 필수 자격 줄의 제목에는 발급기관이 없다.
      element.querySelector("h6")!.textContent =
        values?.requiredCertificate?.split(" | ")[0] ??
        values?.certificate ??
        values?.school ??
        "";
    }
    card.append(content);
  };

  const toast = (text: string) => {
    const element = document.createElement("div");
    element.setAttribute("role", "alert");
    element.textContent = text;
    document.body.append(element);
  };

  const closeDialog = () => {
    const code = open!.code;
    open!.root.remove();
    open = undefined;
    document.getElementById("root")!.removeAttribute("aria-hidden");
    drawRows(code);
  };

  const save = () => {
    counts.save++;
    const { code, values, root } = open!;
    const missing = shape[code].fields.filter(
      ([key, , required]) =>
        required &&
        !values[key] &&
        !root.querySelector<HTMLElement>(`[data-key="${key}"]`)!.hidden,
    );
    if (missing.length || options.failSave === code) {
      toast("저장하지 못했습니다.");
      return;
    }
    saved.set(code, [...(saved.get(code) ?? []), { ...values }]);
    closeDialog();
  };

  const openDialog = (code: string) => {
    const values: Values = {};
    const layout = shape[code].fields;
    const root = document.createElement("div");
    root.innerHTML = `<div class="CareerPaper-root" role="dialog" aria-labelledby="dialog-title">
      <h2 id="dialog-title">${shape[code].title}<button type="button" aria-label="닫기"><svg></svg></button></h2>
      <div class="CareerDialogContent-root">${layout.map((entry) => fieldHtml(entry)).join("")}</div>
      <div class="CareerDialogActions-root"><button type="button">저장하기</button></div></div>`;
    document.body.append(root);
    // 창이 열려 있는 동안 화면은 뒤의 본문을 보조 기술에서 숨긴다.
    document.getElementById("root")!.setAttribute("aria-hidden", "true");
    const wrapper = (key: string) =>
      root.querySelector<HTMLElement>(`[data-key="${key}"]`)!;
    const draw = () => {
      for (const [key] of layout) {
        const field: FieldModel = fields[key];
        wrapper(key).hidden = field.shownWhen?.(values) === false;
        const control = wrapper(key).querySelector<HTMLInputElement>(
          "input:not([aria-hidden]):not([type=checkbox]), textarea",
        );
        if (control && document.activeElement !== control)
          control.value = values[key] ?? "";
        const shown = wrapper(key).querySelector('[aria-haspopup="listbox"]');
        if (shown) shown.textContent = values[key] || "\u200b";
      }
    };
    const set = (key: string, value: string) => {
      values[key] = value;
      draw();
    };
    open = { code, root, values, draw };
    if (layout.some(([key]) => key === "origin")) {
      values.origin = "국내";
      wrapper("origin")
        .querySelector("button")!
        .setAttribute("aria-pressed", "true");
    }
    wireToggles(root);
    wireDates(root);
    for (const [key] of layout) {
      const field: FieldModel = fields[key];
      const host = wrapper(key);
      const input = host.querySelector<HTMLInputElement>("input, textarea");
      if (field.kind === "toggle")
        host.addEventListener("click", () =>
          set(
            key,
            host.querySelector('[aria-pressed="true"]')?.textContent ?? "",
          ),
        );
      if (field.kind === "check")
        input!.addEventListener("change", () =>
          set(key, input!.checked ? "예" : ""),
        );
      if (field.kind === "date")
        input!.addEventListener("input", () => set(key, input!.value));
      if (field.kind === "text" || field.kind === "area") {
        let timer: ReturnType<typeof setTimeout> | undefined;
        input!.addEventListener("input", () => {
          clearTimeout(timer);
          timer = setTimeout(() => (values[key] = input!.value), 250);
        });
      }
      if (field.kind === "select") {
        const trigger = host.querySelector<HTMLElement>('[role="button"]')!;
        trigger.addEventListener("mousedown", () => {
          const menu = document.createElement("div");
          const labels =
            key === "requiredCertificate" && options.requiredCertificate
              ? [options.requiredCertificate]
              : field.options!;
          menu.innerHTML = `<ul role="listbox">${labels
            .map((label) => `<li role="option">${label}</li>`)
            .join("")}</ul>`;
          menu.addEventListener("keydown", (event) => {
            if (event.key === "Escape") menu.remove();
          });
          for (const option of menu.querySelectorAll("li"))
            option.addEventListener("click", () => {
              if (key === "scale") values.gpa = "";
              if (key === "requiredCertificate") values.issuer = "가상공단";
              set(key, option.textContent!);
              setTimeout(() => menu.remove(), 200);
            });
          document.body.append(menu);
        });
      }
      if (field.kind === "search")
        wireSearch(input!, lists[listOf(code, key)], {
          direct:
            options.directEntry !== false &&
            key !== "exam" &&
            key !== "certificate",
          unmarkedDirect: listOf(code, key) === "university",
          loaded: () => listsLoaded,
          load: () => (listsLoaded = true),
          asksForQuery: key === "company",
          current: () => values[key] ?? "",
          choose: (item) => {
            if (key === "exam")
              Object.assign(values, {
                score: "",
                level: "",
                acquired: "",
                examNo: "",
              });
            for (const [filled, value] of Object.entries(item?.fills ?? {}))
              if (layout.some(([other]) => other === filled))
                values[filled] = value;
            set(key, item ? (item.label ?? item.text) : "");
            if (item && item.text === options.noticeExam) {
              const notice = document.createElement("div");
              notice.setAttribute("role", "dialog");
              notice.innerHTML =
                '<p>성적을 조회하시겠습니까?</p><button type="button" class="notice">확인</button>';
              document.body.append(notice);
            }
          },
        });
    }
    root.querySelector('[aria-label="닫기"]')!.addEventListener("click", () => {
      counts.close++;
      closeDialog();
    });
    root
      .querySelector('[class*="DialogActions"] button')!
      .addEventListener("click", save);
    draw();
  };

  for (const code of Object.keys(shape)) {
    const add = document.querySelector(
      `#center-${code} [class*="CardHeader-root"] button`,
    )!;
    add.addEventListener("click", () => {
      counts.add++;
      if ((saved.get(code)?.length ?? 0) >= (shape[code].max ?? 10)) {
        toast("최대 등록 가능한 개수를 넘었습니다.");
        return;
      }
      drawRows(code, true);
      openDialog(code);
    });
  }

  return {
    rows: (code) => saved.get(code) ?? [],
    dialog: () =>
      open?.root.querySelector<HTMLElement>('[role="dialog"]') ?? null,
    userFills: (key, value) => {
      open!.values[key] = value;
      open!.draw();
    },
    userSaves: save,
    userCloses: closeDialog,
    userAddsRow: (code, values) => {
      saved.set(code, [...(saved.get(code) ?? []), values]);
      drawRows(code);
    },
    counts,
    forbiddenClicks,
  };
}

let nextId = 0;
function fieldHtml([key, label, required = false]: Layout): string {
  const field: FieldModel = fields[key];
  const id = `:f${nextId++}:`;
  const star = required ? '<span aria-hidden="true"> *</span>' : "";
  const control = {
    date: `<label for="${id}"><div>${label}</div>${star}</label><input id="${id}" type="text" placeholder="YYYY/MM/DD">`,
    toggle: `${toggleGroup(field.options ?? [])}<p class="CareerFormHelperText-root">${required ? "필수 - " : ""}${label}를 선택해 주세요.</p>`,
    search: `<label for="${id}">${label}${star}</label><input id="${id}" type="text" role="combobox" aria-expanded="false"${required ? " required" : ""}>`,
    select: `<label>${label}${star}</label><div class="CareerInputBase-root"><div tabindex="0" role="button" aria-haspopup="listbox"></div><input name="${field.name}" aria-hidden="true" tabindex="-1"${required ? " required" : ""}></div>`,
    text: `<label>${label}${star}</label><input name="${field.name}" type="text"${required ? " required" : ""}${field.locked ? " disabled" : ""}>`,
    area: `<label>${label}${star}</label><textarea name="${field.name}" maxlength="1000"${required ? " required" : ""}></textarea><textarea aria-hidden="true" readonly tabindex="-1"></textarea>`,
    check: `<label class="CareerFormControlLabel-root"><input type="checkbox"><span>${label}</span></label>`,
  }[field.kind];
  return `<div class="CareerFormControl-root" data-key="${key}">${control}</div>`;
}

interface SearchModel {
  direct: boolean;
  /** 직접입력 선택지가 안내 문구 없이 입력한 글자만 보인다(대학교 학교명). */
  unmarkedDirect: boolean;
  asksForQuery: boolean;
  loaded(): boolean;
  load(): void;
  current(): string;
  choose(item: ListItem | undefined): void;
}

/** 검색 칸: 보이는 줄만 문서에 두는 목록, 늦게 오는 목록, 고르지 않으면 지워지는 글자. */
function wireSearch(
  input: HTMLInputElement,
  list: ListItem[],
  model: SearchModel,
) {
  let popup: HTMLElement | undefined;
  let scrollTop = 0;
  const matches = (): ListItem[] => {
    const query = input.value.trim();
    if (model.asksForQuery && !query) return [];
    const found = model.loaded()
      ? list.filter(({ text }) =>
          text.toLowerCase().includes(query.toLowerCase()),
        )
      : [];
    if (model.direct && model.unmarkedDirect && query)
      return [{ text: query, direct: true }, ...found];
    return model.direct &&
      query &&
      !found.some(({ label, text }) => (label ?? text) === query)
      ? [
          {
            text: `직접입력시 클릭 "${query}"`,
            label: query,
            direct: true,
          },
          ...found,
        ]
      : found;
  };
  const close = () => {
    popup?.remove();
    popup = undefined;
    scrollTop = 0;
    input.setAttribute("aria-expanded", "false");
  };
  const draw = () => {
    if (!popup) return;
    const found = matches();
    popup.replaceChildren();
    if (!found.length) {
      popup.innerHTML = `<div class="CareerAutocomplete-noOptions">${model.asksForQuery && !input.value ? "검색어를 입력해 주세요." : "검색 결과가 없습니다."}</div>`;
      return;
    }
    const listbox = document.createElement("div");
    listbox.setAttribute("role", "listbox");
    const limit = Math.max(0, (found.length - 8) * listRowHeight);
    Object.defineProperties(listbox, {
      clientHeight: { value: 8 * listRowHeight },
      scrollTop: {
        get: () => scrollTop,
        set: (value: number) => {
          scrollTop = Math.min(Math.max(0, value), limit);
          setTimeout(draw, 10);
        },
      },
    });
    const first = Math.max(0, Math.floor(scrollTop / listRowHeight) - 5);
    found.slice(first, first + renderedOptions).forEach((item, offset) => {
      const option = document.createElement("div");
      option.setAttribute("role", "option");
      option.dataset.optionIndex = String(first + offset);
      option.innerHTML = `<div><p></p>${item.direct ? "" : "<span>본교</span>"}</div>`;
      option.querySelector("p")!.textContent = item.text;
      option.addEventListener("click", () => {
        close();
        model.choose(item);
        input.value = model.current();
      });
      listbox.append(option);
    });
    popup.append(listbox);
  };
  const show = () => {
    if (!popup) {
      popup = document.createElement("div");
      popup.className = "CareerAutocomplete-popper";
      document.body.append(popup);
      input.setAttribute("aria-expanded", "true");
    }
    draw();
    if (!model.loaded())
      setTimeout(() => {
        if (model.loaded()) return draw();
        model.load();
        // 목록이 늦게 도착하면 화면이 입력한 글자를 지운다.
        input.value = model.current();
        draw();
      }, 300);
  };
  input.addEventListener("mousedown", show);
  input.addEventListener("input", () => {
    scrollTop = 0;
    if (!input.value) model.choose(undefined);
    show();
  });
  input.addEventListener("blur", () => {
    close();
    input.value = model.current();
  });
}

let nextEntry = 0;
const entry = (sectionId: string, values: Values) => ({
  id: `entry-${++nextEntry}`,
  sectionId,
  values,
});

export const entries = {
  highSchool: (values: Values = {}) =>
    entry("highSchool", {
      schoolName: "가상고등학교",
      schoolRegion: "region:seoul",
      completionStatus: "졸업",
      startDate: "2012-03-02",
      endDate: "2015-02-10",
      ...values,
    }),
  college: (values: Values = {}) =>
    entry("university", {
      schoolType: "전문대학",
      schoolName: "가상전문대학",
      schoolRegion: "region:busan",
      majorName: "기계과",
      completionStatus: "졸업",
      startDate: "2015-03-02",
      endDate: "2017-02-10",
      gpaScale: "4.30",
      gpaScore: "3.9",
      attendanceType: "attendance:day",
      transferStatus: "비해당",
      doubleMajorStatus: "없음",
      minorStatus: "없음",
      ...values,
    }),
  university: (values: Values = {}) =>
    entry("university", {
      schoolType: "대학교",
      schoolName: "합성대학교",
      schoolRegion: "region:gyeonggi",
      majorName: "컴퓨터공학과",
      majorField: "공학계열",
      completionStatus: "졸업예정",
      startDate: "2017-03-02",
      endDate: "2021-02-26",
      gpaScale: "4.50",
      gpaScore: "4.12",
      attendanceType: "attendance:day",
      transferStatus: "비해당",
      doubleMajorStatus: "있음",
      additionalMajorName: "국어국문학과",
      minorStatus: "없음",
      ...values,
    }),
  graduateSchool: (values: Values = {}) =>
    entry("graduateSchool", {
      degreeLevel: "석사",
      schoolName: "합성대학원",
      schoolRegion: "region:seoul",
      majorName: "컴퓨터공학과",
      majorField: "공학계열",
      completionStatus: "수료",
      startDate: "2021-03-02",
      endDate: "2023-02-24",
      gpaScale: "4.5",
      gpaScore: "4.3",
      attendanceType: "attendance:night",
      ...values,
    }),
  language: (values: Values = {}) =>
    entry("languageTest", {
      language: "영어",
      testName: "오픽",
      grade: "IH",
      acquisitionDate: "2024-05-01",
      registrationNo: "FAKE-1",
      ...values,
    }),
  certificate: (values: Values = {}) =>
    entry("certificate", {
      name: "합성기사",
      issuer: "가상공단",
      acquisitionDate: "2023-06-01",
      registrationNo: "FAKE-2",
      ...values,
    }),
  career: (values: Values = {}) =>
    entry("career", {
      companyName: "모의회사",
      employmentType: "계약",
      employmentStatus: "퇴직",
      startDate: "2023-03-02",
      endDate: "2024-02-28",
      department: "가상부서",
      position: "사원",
      responsibilities: "합성 업무",
      terminationReason: "계약 종료",
      ...values,
    }),
};

export function profileOf(parts: Partial<Profile>): Profile {
  return { ...createEmptyProfile(), ...parts };
}
