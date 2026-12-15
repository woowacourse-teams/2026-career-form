import { waitFor } from "../hplace/v1-basic-write";
import type { LotteWriteResult } from "./select";
import { setNativeValue } from "./text";

/**
 * 롯데 학교 검색 창(2026-12-15 측정). 학교명으로 검색하면 `resultSchool`에 학교가,
 * 학교를 누르면 `resultMajor`에 그 학교의 전공 전체가 나온다. "추가하기"가 검색 버튼을 연
 * 행의 학교명·전공명과 숨은 코드 칸을 채운다. 전공을 고르지 않으면 학교만 채운다.
 */
const popupSelector = "div.popup-container.ui-popup-findschool-typ05";
const resultWaitMs = 5000;

const text = (element: Element) =>
  element.textContent?.replace(/\s+/g, " ").trim() ?? "";

export interface LotteSchoolRow {
  row: HTMLFieldSetElement;
  school: HTMLInputElement;
  major: HTMLInputElement;
}

function only<T extends Element>(root: ParentNode, selector: string): T | undefined {
  const found = root.querySelectorAll<T>(selector);
  return found.length === 1 ? found[0] : undefined;
}

const isOpen = (popup: HTMLElement) =>
  popup.ownerDocument.defaultView?.getComputedStyle(popup).display !== "none";

const choices = (
  popup: HTMLElement,
  list: "resultSchool" | "resultMajor",
  target: string,
) =>
  Array.from(
    popup.querySelectorAll<HTMLButtonElement>(
      `ul[name="${list}"] > li.list > button.btn`,
    ),
  ).filter((button) => text(button) === target);

const footerButton = (popup: HTMLElement, label: string) =>
  Array.from(
    popup.querySelectorAll<HTMLButtonElement>("div.bttn-groups > button"),
  ).filter((button) => text(button) === label);

/** 국내 학교만 검색한다. 해외가 골라져 있으면 쓰지 않는다. */
async function domestic(
  row: HTMLFieldSetElement,
  owned: () => boolean,
): Promise<boolean> {
  const radios = Array.from(
    row.querySelectorAll<HTMLInputElement>('input[type="radio"][name="univ-region"]'),
  );
  const label = (radio: HTMLInputElement) =>
    text(row.querySelector(`label[for="${CSS.escape(radio.id)}"]`) ?? radio);
  const local = radios.filter((radio) => label(radio) === "국내");
  if (radios.length !== 2 || local.length !== 1) return false;
  if (local[0].checked) return true;
  if (radios.some((radio) => radio.checked)) return false;
  local[0].click();
  return waitFor(() => local[0].checked, owned);
}

async function cancel(popup: HTMLElement, owned: () => boolean) {
  const [button] = footerButton(popup, "취소");
  button?.click();
  return waitFor(() => !isOpen(popup), owned);
}

async function pick(
  popup: HTMLElement,
  list: "resultSchool" | "resultMajor",
  target: string,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  await waitFor(() => choices(popup, list, target).length > 0, owned, resultWaitMs);
  const found = choices(popup, list, target);
  if (found.length !== 1) return found.length ? "failed" : "option-unmatched";
  found[0].click();
  return (await waitFor(() => found[0].classList.contains("on"), owned))
    ? "written"
    : "failed";
}

/**
 * 행의 검색 버튼으로 창을 열고 `school`과 글자가 같은 학교 하나(`major`가 있으면 그
 * 학교의 같은 전공 하나)를 골라 추가한다. 같은 이름이 없으면 option-unmatched, 둘 이상이면
 * 실패다. 실패하면 "취소"로 창을 닫는다.
 */
export async function writeLotteSchool(
  target: LotteSchoolRow,
  school: string,
  major: string | undefined,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const { row } = target;
  const popup = only<HTMLElement>(row.ownerDocument, popupSelector);
  const opener = only<HTMLButtonElement>(row, '[name="univDomastic"] button.bttn');
  if (!popup || !opener || isOpen(popup) || !(await domestic(row, owned)))
    return "failed";
  opener.click();
  if (!(await waitFor(() => isOpen(popup), owned))) return "failed";
  const query = only<HTMLInputElement>(popup, 'input[type="text"]');
  const search = only<HTMLButtonElement>(popup, "button.search-btn");
  const [add] = footerButton(popup, "추가하기");
  if (!query || !search || !add) {
    await cancel(popup, owned);
    return "failed";
  }
  setNativeValue(query, school);
  query.dispatchEvent(new Event("input", { bubbles: true }));
  search.click();
  let result = await pick(popup, "resultSchool", school, owned);
  if (result === "written" && major)
    result = await pick(popup, "resultMajor", major, owned);
  if (result !== "written") {
    await cancel(popup, owned);
    return result;
  }
  add.click();
  const shows = () =>
    !isOpen(popup) &&
    target.school.value === school &&
    (!major || target.major.value === major);
  return (await waitFor(shows, owned)) ? "written" : "failed";
}
