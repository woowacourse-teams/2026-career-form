import type { Profile, ProfileEntry } from "../../../profile/model";
import {
  LANGUAGE_TEST_OPTIONS,
  languageGradeOptions,
  schoolRegionOption,
  schoolRegionSearchValues,
  standardValueLabel,
} from "../../../profile/standard-values";
import { sameIssuer } from "../../../profile/certificate-issuer";
import {
  approveCatalogMatch,
  normalizedCatalogLabel,
} from "../../profile/catalog-identity";
import {
  kindOfEntry,
  type EducationRowKind,
} from "../../profile/education-row-kind";
import { buildLocalSearchValuePlan } from "../../profile/search-value-plan";
import { nameParts, sameCertificateName } from "../lotte/certificate-search";
import type { SearchTarget } from "./search-list";

/** 입력 창의 칸 하나와 넣을 값. 이름이 없는 날짜·검색 칸만 라벨로 찾는다. */
export type EntryField =
  | { kind: "text"; name: string; value: string; appears?: true }
  | {
      kind: "select";
      name: string;
      accepts: (label: string) => boolean;
      appears?: true;
    }
  | { kind: "date"; label: RegExp; value: string }
  | { kind: "search"; label: RegExp; target: SearchTarget; appears?: true }
  /** `group` 라벨의 버튼이 있는 묶음에서 `choice`를 누른다. */
  | { kind: "toggle"; group: string; choice: string }
  | { kind: "check"; label: string }
  /** 별점. `value`는 1부터 5까지의 숫자다. */
  | { kind: "rating"; name: string; value: string };

export interface CareerlinkSection {
  code: string;
  /** 줄들이 CardContent 바로 아래가 아니라 그 안의 요소 하나에 모여 있다. */
  wrapsRows: boolean;
  entries(profile: Profile): ProfileEntry[];
  /** 확인 필요에 적을 항목 이름. */
  title(entry: ProfileEntry): string;
  /** 넣는 순서대로. 다른 칸을 바꾸거나 지우는 칸이 먼저다. */
  fields(entry: ProfileEntry): EntryField[];
  /** 고르면 외부 기관 조회 안내 창이 떠 사용자가 이어서 채워야 하는 항목. */
  asksAgency?(entry: ProfileEntry): boolean;
  /** 선택지에 있는 항목만 받는 구역: 그 선택 칸과 비교 방법. */
  offered?: {
    name: string;
    matches(entry: ProfileEntry, label: string): boolean;
  };
}

type Optional = EntryField | undefined | false;
const present = (fields: readonly Optional[]): EntryField[] =>
  fields.filter((field): field is EntryField => !!field);

const valueOf = (entry: ProfileEntry, key: string) =>
  entry.values[key]?.trim() ?? "";
/** 저장된 표준값 id를 라벨로 바꾼다. */
const labelOf = (entry: ProfileEntry, key: string) => {
  const value = valueOf(entry, key);
  return standardValueLabel(value) ?? value;
};
/** 띄어쓰기와 대소문자만 다른 이름은 같은 이름이다. */
const sameName = (names: readonly string[]) => (option: string) =>
  names.some(
    (name) => normalizedCatalogLabel(name) === normalizedCatalogLabel(option),
  );

const text = (name: string, value: string): Optional =>
  !!value && { kind: "text", name, value };
const date = (label: RegExp, value: string): Optional =>
  !!value && { kind: "date", label, value };
const select = (name: string, label: string | undefined): Optional =>
  !!label && { kind: "select", name, accepts: sameName([label]) };

const unique = (values: readonly string[]) => [
  ...new Set(values.map((value) => value.trim()).filter(Boolean)),
];
/** 프로필 이름과, 카탈로그에서 고른 항목이면 그 항목으로 확인된 다른 표기. */
function catalogNames(
  entry: ProfileEntry,
  fieldKey: string,
  name: string,
): string[] {
  const approval = approveCatalogMatch(entry.identity, fieldKey, name);
  return unique([
    name,
    ...(approval.status === "selected" ? approval.match.labels : []),
  ]);
}

const nameSearch = (names: readonly string[]): SearchTarget | undefined =>
  names.length
    ? { queries: names, matches: sameName(names), narrows: () => false }
    : undefined;
const search = (label: RegExp, target: SearchTarget | undefined): Optional =>
  target && { kind: "search", label, target };

/** 고등학교 선택지는 "이름(시도)", 대학교 선택지는 이름만 보인다. */
function schoolSearch(entry: ProfileEntry): SearchTarget | undefined {
  const names = catalogNames(
    entry,
    `education.${entry.sectionId}.schoolName`,
    valueOf(entry, "schoolName"),
  );
  const parts = (option: string) => {
    const match = /^(.+)\(([^()]+)\)$/.exec(option);
    return entry.sectionId === "highSchool" && match
      ? { name: match[1], region: match[2] }
      : { name: option, region: "" };
  };
  const inRegion = sameName(
    schoolRegionSearchValues(valueOf(entry, "schoolRegion")),
  );
  return names.length
    ? {
        queries: names,
        matches: (option) => sameName(names)(parts(option).name),
        narrows: (option) => {
          const { region } = parts(option);
          return !!region && inRegion(region);
        },
      }
    : undefined;
}

const completionLabels: Readonly<Record<string, string>> = {
  졸업: "졸업",
  졸업예정: "졸업예정",
  재학중: "재학중",
  휴학: "휴학중",
  수료: "수료",
  중퇴: "중퇴",
};

function gradeScale(entry: ProfileEntry): Optional {
  const scale = Number(valueOf(entry, "gpaScale"));
  return (
    scale > 0 && {
      kind: "select",
      name: "bsic_grd_scrg_gbcd",
      accepts: (label) => Number(label) === scale,
    }
  );
}

function origin(entry: ProfileEntry): Optional {
  const region = schoolRegionOption(valueOf(entry, "schoolRegion"));
  return (
    region && {
      kind: "toggle",
      group: "국내",
      choice: region.value === "region:overseas" ? "국외" : "국내",
    }
  );
}

function schoolRegion(entry: ProfileEntry): Optional {
  const region = schoolRegionOption(valueOf(entry, "schoolRegion"));
  return (
    region && {
      kind: "select",
      name: "sido_gbcd",
      accepts: sameName(schoolRegionSearchValues(region.value)),
    }
  );
}

/** 국외를 고르면 나타난다. 프로필에는 대학원에만 국가가 있다. */
function overseasCountry(entry: ProfileEntry): Optional {
  const target = nameSearch(unique([valueOf(entry, "country")]));
  return (
    schoolRegionOption(valueOf(entry, "schoolRegion"))?.value ===
      "region:overseas" &&
    target && { kind: "search", label: /^국가/, target, appears: true }
  );
}

const schoolPeriod = (entry: ProfileEntry): Optional[] => [
  date(/시작일/, valueOf(entry, "startDate")),
  date(/종료일/, valueOf(entry, "endDate")),
];

/** 복수전공과 부전공이 둘 다 있거나 있는지 모르면 고르지 않는다. */
function secondMajor(entry: ProfileEntry): Optional[] {
  const double = valueOf(entry, "doubleMajorStatus");
  const minor = valueOf(entry, "minorStatus");
  const chosen =
    double === "없음" && minor === "없음"
      ? { choice: "해당없음", name: "" }
      : double === "있음" && minor === "없음"
        ? { choice: "복수전공", name: valueOf(entry, "additionalMajorName") }
        : double === "없음" && minor === "있음"
          ? { choice: "부전공", name: valueOf(entry, "minorName") }
          : undefined;
  if (!chosen) return [];
  const target = nameSearch(unique([chosen.name]));
  // 회사에 따라 버튼과 검색 칸 대신 글자 칸 하나만 있다.
  return [
    text("ADD_1_NM", chosen.name),
    { kind: "toggle", group: "복수전공", choice: chosen.choice },
    target && {
      kind: "search",
      label: /부전공|복수전공/,
      target,
      appears: true,
    },
  ];
}

const transferChoices: Readonly<Record<string, string>> = {
  비해당: "신규입학",
  해당: "편입",
};

function transfer(entry: ProfileEntry): Optional {
  const choice = transferChoices[valueOf(entry, "transferStatus")];
  return !!choice && { kind: "toggle", group: "편입", choice };
}

/** 프로필의 계열 이름과 뜻이 같은 화면의 다른 이름. */
const majorFieldAliases: Readonly<Record<string, string>> = {
  의약학계열: "의학계열",
};

function majorField(entry: ProfileEntry): Optional {
  const name = valueOf(entry, "majorField");
  return (
    !!name && {
      kind: "select",
      name: "univ_line_gbcd",
      accepts: sameName(unique([name, majorFieldAliases[name] ?? ""])),
    }
  );
}

/** 학교를 고르면 화면이 소재지·본분교·주야간을, 전공을 고르면 계열을 채운다. */
const collegeFields = (entry: ProfileEntry): EntryField[] =>
  present([
    origin(entry),
    overseasCountry(entry),
    search(/학교명/, schoolSearch(entry)),
    schoolRegion(entry),
    select("grdscl_gbcd", valueOf(entry, "degreeLevel")),
    search(/주전공/, nameSearch(unique([valueOf(entry, "majorName")]))),
    majorField(entry),
    ...secondMajor(entry),
    transfer(entry),
    select("grdt_gbcd", completionLabels[valueOf(entry, "completionStatus")]),
    gradeScale(entry),
    text("GRD_SCRG", valueOf(entry, "gpaScore")),
    select("dnn_gbcd", labelOf(entry, "attendanceType")),
    ...schoolPeriod(entry),
  ]);

const highSchoolFields = (entry: ProfileEntry): EntryField[] =>
  present([
    valueOf(entry, "academicProcess") === "대입 검정고시" && {
      kind: "check",
      label: "검정고시",
    },
    search(/학교명/, schoolSearch(entry)),
    schoolRegion(entry),
    select("grdt_gbcd", completionLabels[valueOf(entry, "completionStatus")]),
    ...schoolPeriod(entry),
  ]);

const testOption = (name: string) =>
  LANGUAGE_TEST_OPTIONS.find((option) =>
    sameName([option.label, ...(option.aliases ?? [])])(name),
  );

/** 프로필 등급(IH)과 화면 등급(Intermediate High)은 시험별 표준 등급의 다른 표기다. */
function gradeNames(testName: string, grade: string): string[] {
  const test = testOption(testName);
  const standard = languageGradeOptions(test?.value ?? "").find((option) =>
    sameName([option.value, option.label, ...(option.aliases ?? [])])(grade),
  );
  return unique([grade, standard?.label ?? "", ...(standard?.aliases ?? [])]);
}

function testNames(entry: ProfileEntry): string[] {
  const testName = valueOf(entry, "testName");
  const test = testOption(testName);
  return unique([testName, test?.label ?? "", ...(test?.aliases ?? [])]);
}

/** 공개 시험 목록을 하나씩 골라 확인한, 주관사 조회 안내가 뜨는 시험. */
const agencyExams = ["TOEIC", "TOEIC Speaking", "TOEIC Writing Test"];

function languageFields(entry: ProfileEntry): EntryField[] {
  const testName = valueOf(entry, "testName");
  const grade = valueOf(entry, "grade");
  const result: Optional = /^\d+(?:\.\d+)?$/.test(grade)
    ? { kind: "text", name: "max_scrg", value: grade, appears: true }
    : !!grade && {
        kind: "select",
        name: "lvl_list",
        accepts: sameName(gradeNames(testName, grade)),
        appears: true,
      };
  // 시험을 고르면 화면이 점수·등급·취득일·등록번호를 비운다.
  return present([
    select("lang_gbcd", labelOf(entry, "language")),
    search(/시험명/, nameSearch(testNames(entry))),
    result,
    text("EXAM_REG_NO", valueOf(entry, "registrationNo")),
    date(/^취득/, valueOf(entry, "acquisitionDate")),
  ]);
}

/** 자격 선택지는 "이름 | 발급기관"으로 적는다. */
const certificateParts = (option: string) => {
  const [name, issuer = ""] = option.split("|").map((part) => part.trim());
  return { name, issuer };
};

function certificateNames(entry: ProfileEntry): string[] {
  const name = valueOf(entry, "name");
  const plan = buildLocalSearchValuePlan({
    profileEntryId: entry.id,
    originalName: name,
    gradeCandidates: [
      { profileEntryId: entry.id, grade: valueOf(entry, "grade") },
    ],
  });
  return unique([
    name,
    ...plan.forms
      .filter((form) => form.kind === "name-with-grade")
      .map((form) => form.name),
    ...catalogNames(entry, "certifications.certificate.name", name),
  ]);
}

const aliasSuffix = /자격$/;

/**
 * 화면은 "SQL개발자(SQLD자격)"처럼 약칭을 괄호로 덧붙이고, 프로필은 "SQLD(SQL개발자)"처럼 괄호
 * 안팎을 바꿔 적기도 한다. 남은 쪽까지 같아야 급수나 종류가 같은 자격이다. 프로필 이름에 괄호가
 * 없으면 화면의 괄호는 약칭이거나 프로필에 적힌 급수일 때만 받아들인다.
 */
function sameBracketedName(entry: ProfileEntry, listed: string): boolean {
  const bare = (part: string) =>
    normalizedCatalogLabel(part).replace(aliasSuffix, "");
  const [outside, inside = ""] = nameParts(listed);
  const parts = nameParts(valueOf(entry, "name"));
  return parts.some(
    (part, index) =>
      sameName([part])(outside) &&
      (bare(inside) === bare(parts[1 - index] ?? valueOf(entry, "grade")) ||
        (parts.length === 1 && aliasSuffix.test(inside))),
  );
}

/**
 * 화면의 자격 이름이 프로필 자격과 같은지. 괄호까지 같지 않으면 다른 자격일 수 있어
 * 발급기관까지 같을 때만 같은 자격이다.
 */
export function matchesCertificate(
  entry: ProfileEntry,
  option: string,
): boolean {
  const { name, issuer } = certificateParts(option);
  const names = certificateNames(entry);
  return (
    sameName(names)(name) ||
    names.some((candidate) => sameCertificateName(candidate, name)) ||
    (sameBracketedName(entry, name) &&
      sameIssuer(issuer, valueOf(entry, "issuer")))
  );
}

function certificateSearch(entry: ProfileEntry): SearchTarget | undefined {
  const names = certificateNames(entry);
  const name = valueOf(entry, "name");
  return names.length
    ? {
        // 화면은 글자가 그대로 들어 있는 줄만 보여 준다. 띄어쓰기가 다르면 넓혀 찾는다.
        queries: unique([
          ...names.flatMap((candidate) => [candidate, candidate.split("(")[0]]),
          name.replace(/\s+/g, ""),
          name.split(/\s+/)[0],
        ]),
        matches: (option) => matchesCertificate(entry, option),
        narrows: (option) =>
          sameIssuer(certificateParts(option).issuer, valueOf(entry, "issuer")),
      }
    : undefined;
}

/** 발급기관(LCNS_PBLC)은 잠겨 있고 자격을 고르면 화면이 채운다. */
const certificateDetails = (entry: ProfileEntry): Optional[] => [
  date(/^취득/, valueOf(entry, "acquisitionDate")),
  text("LCNS_REG_NO", valueOf(entry, "registrationNo")),
];

const hireLabels: Readonly<Record<string, string>> = {
  정규: "정규직",
  계약: "계약직",
  인턴: "인턴직",
  파견: "파견직",
  기타: "기타",
};
const employmentLabels: Readonly<Record<string, string>> = {
  재직중: "재직 중",
  퇴직: "퇴사",
};

function careerFields(entry: ProfileEntry): EntryField[] {
  const status = valueOf(entry, "employmentStatus");
  return present([
    search(/회사명/, nameSearch(unique([valueOf(entry, "companyName")]))),
    select("hire_form_gbcd", hireLabels[valueOf(entry, "employmentType")]),
    select("hlof_gbcd", employmentLabels[status]),
    date(/시작일/, valueOf(entry, "startDate")),
    // 재직 중이면 화면이 공고 마감일만 받는다. 사용자가 넣는다.
    status !== "재직중" && date(/종료일/, valueOf(entry, "endDate")),
    text("CARR_DEPT", valueOf(entry, "department")),
    text("PSTN", valueOf(entry, "position")),
    text("RSPT_TSK", valueOf(entry, "responsibilities")),
    text("RETR_RSN", valueOf(entry, "terminationReason")),
  ]);
}

/** 활동 구분은 프로필에 없어 사용자가 고른다. */
function projectFields(entry: ProfileEntry): EntryField[] {
  const project = valueOf(entry, "projectName");
  const organization = valueOf(entry, "organization");
  return present([
    text("EXPC_TITL", organization || project),
    date(/시작일/, valueOf(entry, "startDate")),
    date(/종료일/, valueOf(entry, "endDate")),
    text("EXPC_MAIN_TSK", valueOf(entry, "role")),
    // 기관명을 제목에 쓰면 프로젝트 이름이 남을 곳이 없다.
    text(
      "EXPC_CNTN",
      [organization && project, valueOf(entry, "activityDetails")]
        .filter(Boolean)
        .join("\n"),
    ),
  ]);
}

/** 회화 수준은 1~5 숫자로 적었을 때만 별점으로 옮긴다. 작문과 독해는 프로필에 없다. */
function languageSkillFields(entry: ProfileEntry): EntryField[] {
  const level = valueOf(entry, "conversationalLevel");
  return present([
    select("lang_gbcd", labelOf(entry, "language")),
    /^[1-5]$/.test(level) && { kind: "rating", name: "CNVS_LVL", value: level },
  ]);
}

const ofKind =
  (...kinds: EducationRowKind[]) =>
  ({ education }: Profile) =>
    education.filter((entry) => {
      const kind = kindOfEntry(entry);
      return kind !== undefined && kinds.includes(kind);
    });
const ofSection =
  (
    category:
      "education" | "languages" | "certifications" | "careers" | "projects",
    id: string,
  ) =>
  (profile: Profile) =>
    profile[category].filter((entry) => entry.sectionId === id);
const titled = (key: string) => (entry: ProfileEntry) => valueOf(entry, key);

const school = {
  wrapsRows: false,
  title: titled("schoolName"),
  fields: collegeFields,
};
const certificate = {
  wrapsRows: true,
  entries: ofSection("certifications", "certificate"),
  title: titled("name"),
};

const sections: readonly CareerlinkSection[] = [
  {
    ...school,
    code: "HISC_INFO",
    entries: ofKind("HIGH_SCHOOL"),
    fields: highSchoolFields,
  },
  { ...school, code: "COLLEGE_INFO", entries: ofKind("JUNIOR_COLLEGE") },
  { ...school, code: "UNIV_INFO", entries: ofKind("UNIVERSITY") },
  {
    ...school,
    code: "GRDSCL_INFO",
    entries: ofSection("education", "graduateSchool"),
  },
  {
    code: "LANG_EXAM_INFO",
    wrapsRows: true,
    entries: ofSection("languages", "languageTest"),
    title: titled("testName"),
    fields: languageFields,
    asksAgency: (entry) => agencyExams.some(sameName(testNames(entry))),
  },
  {
    ...certificate,
    code: "LIMIT_LCNS_1_INFO",
    fields: (entry) =>
      present([
        {
          kind: "select",
          name: "lcns_cd",
          accepts: (label) => matchesCertificate(entry, label),
        },
        ...certificateDetails(entry),
      ]),
    offered: { name: "lcns_cd", matches: matchesCertificate },
  },
  {
    ...certificate,
    code: "LCNS_INFO",
    fields: (entry) =>
      present([
        search(/자격증명/, certificateSearch(entry)),
        ...certificateDetails(entry),
      ]),
  },
  {
    code: "CARR_INFO",
    wrapsRows: true,
    entries: ofSection("careers", "career"),
    title: titled("companyName"),
    fields: careerFields,
  },
  {
    code: "EXPC_INFO",
    wrapsRows: true,
    entries: ofSection("projects", "project"),
    title: titled("projectName"),
    fields: projectFields,
  },
  {
    code: "LANG_USE_INFO",
    wrapsRows: true,
    entries: ofSection("languages", "languageSkill"),
    title: (entry) => labelOf(entry, "language"),
    fields: languageSkillFields,
  },
];

export const careerlinkSection = (
  code: string,
): CareerlinkSection | undefined =>
  sections.find((section) => section.code === code);
