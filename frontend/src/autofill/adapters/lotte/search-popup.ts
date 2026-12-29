import { waitFor } from "../hplace/v1-basic-write";
import type { LotteWriteResult } from "./select";
import { setNativeValue } from "./text";

/** 검색 창 하나의 결과 대기 시간(Issue NFR 10초). 넘으면 그 칸만 실패로 남긴다. */
export const resultWaitMs = 10_000;

export const text = (element: Element) =>
  element.textContent?.replace(/\s+/g, " ").trim() ?? "";

export function only<T extends Element>(
  root: ParentNode,
  selector: string,
): T | undefined {
  const found = root.querySelectorAll<T>(selector);
  return found.length === 1 ? found[0] : undefined;
}

/** 결과 목록 하나와 그 목록에서 고를 항목의 조건. 조건에 맞는 항목이 하나여야 고른다. */
export interface SearchStep {
  list(popup: HTMLElement): Element | undefined;
  matches(label: string): boolean;
  /** 이 항목을 눌러도 다른 목록이 새로 오지 않는다. 앞 단계가 부른 목록을 다음 단계도 읽는다. */
  keepsLists?: boolean;
}

export const exactly = (target: string) => (label: string) => label === target;

/** 검색 창은 position fixed라 offsetParent로 판정할 수 없어 계산된 display로 본다. */
export const isShown = (element: Element | null | undefined) =>
  !!element &&
  element.ownerDocument.defaultView?.getComputedStyle(element).display !==
    "none";

export const footerButton = (popup: HTMLElement, label: string) =>
  Array.from(
    popup.querySelectorAll<HTMLButtonElement>("div.bttn-groups > button"),
  ).find((button) => text(button) === label);

export async function cancel(popup: HTMLElement, owned: () => boolean) {
  footerButton(popup, "취소")?.click();
  await waitFor(() => !isShown(popup), owned);
}

const entries = (list: Element | undefined) =>
  list ? Array.from(list.querySelectorAll(":scope > li")) : [];

/** 지금 창에 있는 결과 줄. 다음 클릭 뒤에 새로 나타난 줄만 읽으려고 기억한다. */
const snapshot = (popup: HTMLElement) =>
  new Set(popup.querySelectorAll("ul > li"));

/**
 * 새 결과 줄(항목 또는 사이트의 `li.no-result` 표시)이 나올 때까지 기다린 뒤 조건에 맞는
 * 항목 하나를 누른다. 시간 안에 결과가 오지 않으면 실패, 맞는 항목이 없으면
 * option-unmatched, 둘 이상이면 실패다.
 */
async function pick(
  popup: HTMLElement,
  step: SearchStep,
  stale: Set<Element>,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const fresh = () => entries(step.list(popup)).filter((li) => !stale.has(li));
  const arrived = await waitFor(() => fresh().length > 0, owned, resultWaitMs);
  if (!arrived || !owned()) return "failed";
  const found = fresh()
    .flatMap((li) =>
      li.classList.contains("list")
        ? Array.from(li.querySelectorAll<HTMLButtonElement>(":scope > button.btn"))
        : [],
    )
    .filter((button) => step.matches(text(button)));
  if (found.length !== 1) return found.length ? "failed" : "option-unmatched";
  if (!step.keepsLists) {
    const before = snapshot(popup);
    stale.clear();
    before.forEach((li) => stale.add(li));
  }
  found[0].click();
  return (await waitFor(() => found[0].classList.contains("on"), owned))
    ? "written"
    : "failed";
}

/**
 * 롯데 검색 창(2026-12-15 측정): 행의 검색 버튼으로 창을 열고 `query`로 검색한 뒤
 * 목록마다 조건에 맞는 항목 하나를 차례로 골라 "추가하기"를 누른다. 추가하기는 검색 버튼을 연 행의
 * 칸을 채운다. 고르지 못하면 "취소"로 창을 닫는다.
 */
export async function searchAndAdd(
  popup: HTMLElement | undefined,
  opener: HTMLButtonElement | undefined,
  query: string,
  steps: readonly SearchStep[],
  added: () => boolean,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  if (!popup || !opener || isShown(popup)) return "failed";
  opener.click();
  if (!(await waitFor(() => isShown(popup), owned))) return "failed";
  const input = only<HTMLInputElement>(popup, 'input[type="text"]');
  const search = only<HTMLButtonElement>(popup, "button.search-btn");
  const add = footerButton(popup, "추가하기");
  if (!input || !search || !add) {
    await cancel(popup, owned);
    return "failed";
  }
  setNativeValue(input, query);
  input.dispatchEvent(new Event("input", { bubbles: true }));
  const stale = snapshot(popup);
  search.click();
  for (const step of steps) {
    const result = await pick(popup, step, stale, owned);
    if (result !== "written") {
      await cancel(popup, owned);
      return result;
    }
  }
  add.click();
  return (await waitFor(() => !isShown(popup) && added(), owned))
    ? "written"
    : "failed";
}
