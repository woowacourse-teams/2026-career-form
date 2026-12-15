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
 * 확인이 필요해 쓰지 않는다. 글자 점수는 사이트가 점수 변경 처리 뒤 숨은 점수 코드 칸
 * (`#langpointidpopup`)을 채워야 추가하기가 받아들여진다. 범위를 벗어난 점수는 채워지지 않는다.
 * 같은 시험명이 여러 언어에 있으므로 언어는 프로필 언어와 글자가
 * 같은 선택지로 고르고, 그 언어에서 시험명이 같은 시험 하나를 고른다. 행의 언어 칸에는 사이트
 * 코드가 들어간다.
 */
const resultWaitMs = 5000;

const text = (element: Element) =>
  element.textContent?.replace(/\s+/g, " ").trim() ?? "";

export interface LotteLanguageRow {
  row: HTMLFieldSetElement;
  language: HTMLInputElement;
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
  const tests = () => {
    const test = testSelect();
    return test ? selectOptions(test) : [];
  };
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
  const scoreCode = popup.querySelector<HTMLInputElement>("#langpointidpopup");
  if (
    isShown(textScore) &&
    !(await waitFor(() => !!scoreCode?.value, owned, resultWaitMs))
  )
    return fail("failed");
  const dateInput = popup.querySelector<HTMLInputElement>("#scoreDate");
  if (date && !(dateInput && (await writeLotteText(dateInput, date, owned))))
    return fail("failed");
  Array.from(popup.querySelectorAll<HTMLButtonElement>("div.bttn-groups > button"))
    .find((button) => text(button) === "추가하기")
    ?.click();
  const added = () =>
    !isShown(popup) &&
    target.language.value !== "" &&
    target.test.value === testName &&
    target.score.value === score &&
    (!date || target.date.value === date);
  if (await waitFor(added, owned)) return "written";
  // 사이트가 점수 범위 같은 입력 검사에 걸리면 창을 연 채로 둔다. 닫고 실패로 끝낸다.
  if (isShown(popup)) await cancel(popup, owned);
  return "failed";
}
