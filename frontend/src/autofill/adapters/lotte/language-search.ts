import { observedGradeLabel } from "../../policy/exam-grade-alias";
import { waitFor } from "../hplace/v1-basic-write";
import {
  cancel,
  footerButton,
  isShown,
  only,
  resultWaitMs,
  text,
} from "./search-popup";
import {
  customSelect,
  selectLabel,
  selectOptions,
  writeCustomSelect,
  type CustomSelect,
  type LotteWriteResult,
} from "./select";
import { writeLotteText } from "./text";

/**
 * 롯데 어학 검색 창(2026-12-15 측정). 언어를 고르면 그 언어의 시험명 목록이 바뀌고, 시험을
 * 고르면 점수가 글자 칸 또는 선택 칸으로 나타난다. 취득일은 8자리 날짜다. 추가하기는 행의
 * 언어 이름·시험명·점수·취득일을 채운다. 성적조회 버튼이 보이는 시험은 외부 성적
 * 확인이 필요해 쓰지 않는다. 글자 점수는 사이트가 점수 변경 처리 뒤 숨은 점수 코드 칸
 * (`#langpointidpopup`)을 채워야 추가하기가 받아들여진다. 범위를 벗어난 점수는 채워지지 않는다.
 * 같은 시험명이 여러 언어에 있으므로 언어는 프로필 언어와 글자가
 * 같은 선택지로 고르고, 그 언어에서 시험명이 같은 시험 하나를 고른다. 행의 언어 칸에는 고른
 * 언어 선택지의 이름이 들어간다(사이트 스크립트가 option text를 넣는다, 2026-12-16 확인).
 */
export interface LotteLanguageRow {
  row: HTMLFieldSetElement;
  language: HTMLInputElement;
  test: HTMLInputElement;
  score: HTMLInputElement;
  date: HTMLInputElement;
}

const nativeSelect = (popup: HTMLElement, id: string) => {
  const element = popup.querySelector(`#${id}`);
  return element ? customSelect(element) : undefined;
};

/**
 * 롯데는 OPIc 등급을 `줄임말(전체 이름)`으로 적는다(예: `IM2(Intermediate Mid 2)`). 글자가 같거나,
 * 줄임말과 프로필 등급이 공용 등급표에서 모두 그 전체 이름을 뜻할 때만 같은 등급이다.
 */
export function sameLanguageGrade(page: string, grade: string): boolean {
  if (page === grade) return true;
  const notation = /^([^()]+)\(([^()]+)\)$/.exec(page);
  if (!notation) return false;
  const [, short, full] = notation;
  const means = (value: string) => observedGradeLabel(value, [full]) === full;
  return means(short) && means(grade);
}

/** 프로필 등급으로 고를 선택지. 글자가 완전히 같은 선택지가 있으면 그것만 고른다. */
const gradeLabels = (labels: string[], grade: string) =>
  labels.includes(grade)
    ? [grade]
    : labels.filter((label) => sameLanguageGrade(label, grade));

/** 지금 선택지를 기억해 두고, 사이트가 목록을 모두 새 선택지로 바꿨는지 알려 준다. */
const replaced = (options: () => HTMLOptionElement[]) => {
  const previous = new Set(options());
  return () => {
    const current = options();
    return current.length > 0 && current.every((o) => !previous.has(o));
  };
};

/** 언어를 바꾸면 사이트가 시험명 목록을 새로 그린다. 새 목록이 나올 때까지 기다린다. */
async function chooseLanguage(
  language: CustomSelect,
  tests: () => HTMLOptionElement[],
  label: string,
  owned: () => boolean,
): Promise<boolean> {
  if (selectLabel(language) === label) return tests().length > 0;
  const refreshed = replaced(tests);
  if ((await writeCustomSelect(language, label, owned)) !== "written")
    return false;
  return waitFor(refreshed, owned, resultWaitMs);
}

export async function writeLotteLanguage(
  target: LotteLanguageRow,
  languageLabel: string,
  testName: string,
  score: string,
  date: string | undefined,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const document = target.row.ownerDocument;
  const popup = document
    .getElementById("langTypeSel")
    ?.closest<HTMLElement>("div.popup-container");
  const opener = only<HTMLButtonElement>(target.row, "button.bttn");
  if (!popup || !opener || isShown(popup)) return "failed";
  opener.click();
  if (!(await waitFor(() => isShown(popup), owned))) return "failed";
  const fail = async (result: LotteWriteResult) => {
    await cancel(popup, owned);
    return result;
  };
  // 창은 행마다 같이 쓴다. 앞 행의 점수·취득일이 남아 있으면 이 행에 섞일 수 있어 쓰지 않는다.
  if (
    ["#score1", "#scoreDate"].some(
      (selector) => !!popup.querySelector<HTMLInputElement>(selector)?.value,
    )
  )
    return fail("failed");
  const language = nativeSelect(popup, "langTypeSel");
  const testSelect = () => nativeSelect(popup, "testId2");
  const gradeSelect = () => nativeSelect(popup, "score2Sel");
  const optionsOf = (select: CustomSelect | undefined) =>
    select ? selectOptions(select) : [];
  const tests = () => optionsOf(testSelect());
  if (!language || !testSelect()) return fail("failed");
  if (!selectOptions(language).some((option) => text(option) === languageLabel))
    return fail("option-unmatched");
  if (!(await chooseLanguage(language, tests, languageLabel, owned)))
    return fail("failed");
  const matches = tests().filter((option) => text(option) === testName);
  if (matches.length !== 1)
    return fail(matches.length ? "failed" : "option-unmatched");
  const test = testSelect();
  if (!test) return fail("failed");
  const gradesArrived = replaced(() => optionsOf(gradeSelect()));
  const picked = await writeCustomSelect(test, testName, owned);
  if (picked !== "written") return fail(picked);
  const textScore = popup.querySelector<HTMLElement>("#langscore-group1");
  const selectScore = popup.querySelector<HTMLElement>("#langscore-group2");
  if (
    !(await waitFor(() => isShown(textScore) || isShown(selectScore), owned)) ||
    isShown(popup.querySelector("#ybmshow"))
  )
    return fail("failed");
  // 행에 들어갈 점수 표기. 등급 시험은 고른 선택지의 글자가 들어간다.
  let scoreLabel = score;
  if (isShown(textScore)) {
    const scoreInput = popup.querySelector<HTMLInputElement>("#score1");
    if (!scoreInput || !(await writeLotteText(scoreInput, score, owned)))
      return fail("failed");
  } else {
    // 사이트는 등급 칸을 먼저 보이고 목록은 응답이 온 뒤에 바꾼다. 그 전에는 앞 시험의 목록이 남아 있다.
    if (!(await waitFor(gradesArrived, owned, resultWaitMs)))
      return fail("failed");
    const grades = gradeSelect();
    if (!grades) return fail("failed");
    const labels = gradeLabels(selectOptions(grades).map(text), score);
    if (labels.length !== 1)
      return fail(labels.length ? "failed" : "option-unmatched");
    scoreLabel = labels[0];
    const graded = await writeCustomSelect(grades, scoreLabel, owned);
    if (graded !== "written") return fail(graded);
  }
  const scoreCode = popup.querySelector<HTMLInputElement>("#langpointidpopup");
  if (
    isShown(textScore) &&
    !(await waitFor(() => !!scoreCode?.value, owned, resultWaitMs))
  )
    return fail("failed");
  const dateInput = popup.querySelector<HTMLInputElement>("#scoreDate");
  if (date && !(dateInput && (await writeLotteText(dateInput, date, owned))))
    return fail("failed");
  footerButton(popup, "추가하기")?.click();
  const added = () =>
    !isShown(popup) &&
    target.language.value === languageLabel &&
    target.test.value === testName &&
    target.score.value === scoreLabel &&
    (!date || target.date.value === date);
  if (await waitFor(added, owned)) return "written";
  // 사이트가 점수 범위 같은 입력 검사에 걸리면 창을 연 채로 둔다. 닫고 실패로 끝낸다.
  if (isShown(popup)) await cancel(popup, owned);
  return "failed";
}
