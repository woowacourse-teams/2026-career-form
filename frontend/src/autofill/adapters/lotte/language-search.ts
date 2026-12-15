import { waitFor } from "../hplace/v1-basic-write";
import { only } from "./search-popup";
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
 * 언어(사이트 코드)·시험명·점수·취득일을 채운다. 성적조회 버튼이 보이는 시험은 외부 성적
 * 확인이 필요해 쓰지 않는다. 행의 언어 칸은 사이트 코드라 프로필 언어와 비교할 수 없어서,
 * 시험명이 정확히 같은 시험이 있는 언어가 하나뿐일 때 그 언어를 고른다.
 */
const resultWaitMs = 5000;

const text = (element: Element) =>
  element.textContent?.replace(/\s+/g, " ").trim() ?? "";

export interface LotteLanguageRow {
  row: HTMLFieldSetElement;
  test: HTMLInputElement;
  score: HTMLInputElement;
  date: HTMLInputElement;
}

const isShown = (element: Element | null) =>
  !!element &&
  element.ownerDocument.defaultView?.getComputedStyle(element).display !==
    "none";

const nativeSelect = (popup: HTMLElement, id: string) => {
  const element = popup.querySelector(`#${id}`);
  return element ? customSelect(element) : undefined;
};

async function cancel(popup: HTMLElement, owned: () => boolean) {
  Array.from(popup.querySelectorAll<HTMLButtonElement>("div.bttn-groups > button"))
    .find((button) => text(button) === "취소")
    ?.click();
  await waitFor(() => !isShown(popup), owned);
}

/** 언어를 바꾸면 사이트가 시험명 목록을 새로 그린다. 새 목록이 나올 때까지 기다린다. */
async function chooseLanguage(
  language: CustomSelect,
  tests: () => HTMLOptionElement[],
  label: string,
  owned: () => boolean,
): Promise<boolean> {
  if (selectLabel(language) === label) return tests().length > 0;
  const previous = new Set(tests());
  if ((await writeCustomSelect(language, label, owned)) !== "written")
    return false;
  const refreshed = () => {
    const options = tests();
    return options.length > 0 && options.every((o) => !previous.has(o));
  };
  return waitFor(refreshed, owned, resultWaitMs);
}

export async function writeLotteLanguage(
  target: LotteLanguageRow,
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
  const language = nativeSelect(popup, "langTypeSel");
  const testSelect = () => nativeSelect(popup, "testId2");
  const tests = () => {
    const test = testSelect();
    return test ? selectOptions(test) : [];
  };
  if (!language || !testSelect()) return fail("failed");
  const languages: string[] = [];
  for (const option of selectOptions(language)) {
    if (!(await chooseLanguage(language, tests, text(option), owned)))
      return fail("failed");
    if (tests().filter((o) => text(o) === testName).length === 1)
      languages.push(text(option));
  }
  if (languages.length !== 1)
    return fail(languages.length ? "failed" : "option-unmatched");
  const test = (await chooseLanguage(language, tests, languages[0], owned))
    ? testSelect()
    : undefined;
  if (!test) return fail("failed");
  const picked = await writeCustomSelect(test, testName, owned);
  if (picked !== "written") return fail(picked);
  const textScore = popup.querySelector<HTMLElement>("#langscore-group1");
  const selectScore = popup.querySelector<HTMLElement>("#langscore-group2");
  if (
    !(await waitFor(() => isShown(textScore) || isShown(selectScore), owned)) ||
    isShown(popup.querySelector("#ybmshow"))
  )
    return fail("failed");
  const scoreInput = popup.querySelector<HTMLInputElement>("#score1");
  const scoreSelect = nativeSelect(popup, "score2Sel");
  const scored = isShown(textScore)
    ? !!scoreInput && (await writeLotteText(scoreInput, score, owned))
      ? "written"
      : "failed"
    : scoreSelect
      ? await writeCustomSelect(scoreSelect, score, owned)
      : "failed";
  if (scored !== "written") return fail(scored);
  const dateInput = popup.querySelector<HTMLInputElement>("#scoreDate");
  if (date && !(dateInput && (await writeLotteText(dateInput, date, owned))))
    return fail("failed");
  Array.from(popup.querySelectorAll<HTMLButtonElement>("div.bttn-groups > button"))
    .find((button) => text(button) === "추가하기")
    ?.click();
  const added = () =>
    !isShown(popup) &&
    target.test.value === testName &&
    target.score.value === score &&
    (!date || target.date.value === date);
  return (await waitFor(added, owned)) ? "written" : "failed";
}
