import {
  LANGUAGE_TEST_OPTIONS,
  languageGradeOptions,
} from "../../../profile/standard-values";
import { nameParts } from "../lotte/certificate-search";

/** 띄어쓰기, 기호, 대소문자만 다른 이름은 같은 이름이다. */
const key = (name: string) =>
  name
    .normalize("NFKC")
    .replace(/[\s\p{P}\p{S}]/gu, "")
    .toLowerCase();

const only = (names: readonly string[]) =>
  names.length === 1 ? names[0] : undefined;

/** 앞의 비교에서 하나라도 같으면 뒤의 느슨한 비교는 보지 않는다. */
function closest(
  names: readonly string[],
  ...same: ((name: string) => boolean)[]
): string | undefined {
  for (const matches of same) {
    const found = names.filter(matches);
    if (found.length) return only(found);
  }
  return undefined;
}

const examOption = (exam: string) =>
  LANGUAGE_TEST_OPTIONS.find(({ label, aliases = [] }) =>
    [label, ...aliases].some((name) => key(name) === key(exam)),
  );

/** 표준 이름과 글자가 다른 삼성의 시험 이름. */
const siteExamNames: Readonly<Record<string, string>> = {
  "toeic-speaking": "Toeic-Speaking Test",
};

export function examNames(exam: string): string[] {
  const option = examOption(exam);
  return [
    ...new Set([
      ...(option && siteExamNames[option.value]
        ? [siteExamNames[option.value]]
        : []),
      exam.trim(),
      ...(option ? [option.label, ...(option.aliases ?? [])] : []),
    ]),
  ];
}

/**
 * 같은 시험이 언어마다 따로 있으면 `OPIc(중국어)`처럼 언어가 붙고, 붙지 않은 `OPIc`은 영어다.
 * 언어가 다르거나 `TOEFL(IBT)`, `TOEFL(PBT)`처럼 종류를 알 수 없으면 고르지 않는다.
 */
export function pickExam(
  names: readonly string[],
  exam: string,
  language: string,
): string | undefined {
  const wanted = examNames(exam).map(key);
  const same = (name: string) => wanted.includes(key(name));
  const byLanguage = names.filter((name) => {
    const [base, inside] = nameParts(name);
    return !!inside && same(base) && inside.endsWith("어");
  });
  const own = byLanguage.filter((name) => nameParts(name)[1] === language);
  if (own.length) return only(own);
  if (byLanguage.length && language !== "영어") return undefined;
  return closest(
    names.filter((name) => !byLanguage.includes(name)),
    same,
    (name) => nameParts(name).some(same),
  );
}

/** 프로필의 IH와 화면의 Intermediate High는 같은 등급이다. */
export function pickGrade(
  labels: readonly string[],
  exam: string,
  grade: string,
): string | undefined {
  const option = languageGradeOptions(examOption(exam)?.value ?? "").find(
    ({ label, aliases = [] }) =>
      [label, ...aliases].some((name) => key(name) === key(grade)),
  );
  const wanted = [
    grade,
    ...(option ? [option.label, ...(option.aliases ?? [])] : []),
  ].map(key);
  return only(labels.filter((label) => wanted.includes(key(label))));
}

/** 이름 끝에 급수가 붙어 있으면 뗀다. 예: 네트워크관리사2급 */
function withoutLevel(name: string, grade: string): string {
  const level = grade.replace(/\s+/g, "");
  return /\d(?:급|종|단)$/.test(level) && name.endsWith(level)
    ? name.slice(0, -level.length).trim()
    : name;
}

/** 삼성은 `SQL개발자(SQLD)`, 프로필은 `SQLD(SQL개발자)`로 적기도 한다. */
const parts = (name: string) => nameParts(name).map(key).sort().join("|");

export const certificateQueries = (name: string, grade: string): string[] => [
  withoutLevel(nameParts(name)[0], grade),
];

/** 급수까지 붙은 이름이 목록에 있으면 그것이, 없으면 급수를 뺀 이름이 같은 자격이다. */
export function pickCertificate(
  names: readonly string[],
  name: string,
  grade: string,
): string | undefined {
  const bare = withoutLevel(name.trim(), grade);
  return closest(
    names,
    (shown) => bare !== name.trim() && key(shown) === key(name),
    (shown) => !!grade && key(shown) === key(bare + grade),
    (shown) => parts(shown) === parts(bare),
  );
}
