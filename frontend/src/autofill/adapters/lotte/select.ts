import { waitFor } from "../hplace/v1-basic-write";

/**
 * 롯데 화면의 선택 칸: `div.select-custom-group` 안에 숨은 native select,
 * `button[role=combobox]`, `[role=listbox] > [role=option]`이 하나씩 있다.
 * 지원서가 보내는 값은 native select이고 사용자는 버튼과 목록을 쓴다.
 */
export interface CustomSelect {
  native: HTMLSelectElement;
  trigger: HTMLButtonElement;
  listbox: HTMLElement;
}

export type LotteWriteResult = "written" | "failed" | "option-unmatched";

const text = (element: Element | null | undefined) =>
  element?.textContent?.replace(/\s+/g, " ").trim() ?? "";

export function customSelect(element: Element): CustomSelect | undefined {
  if (!(element instanceof HTMLSelectElement)) return undefined;
  const group = element.parentElement;
  if (!group?.classList.contains("select-custom-group")) return undefined;
  const triggers = Array.from(group.children).filter(
    (child): child is HTMLButtonElement =>
      child instanceof HTMLButtonElement &&
      child.getAttribute("role") === "combobox",
  );
  const listboxes = Array.from(group.children).filter(
    (child): child is HTMLElement =>
      child instanceof HTMLElement && child.getAttribute("role") === "listbox",
  );
  if (
    triggers.length !== 1 ||
    listboxes.length !== 1 ||
    triggers[0].disabled ||
    element.disabled
  )
    return undefined;
  return { native: element, trigger: triggers[0], listbox: listboxes[0] };
}

/**
 * 안내 문구 선택지: 값이 비었거나, 첫 줄이면서 값과 글자가 같다(예: "군별"). 희망직급은 고를 수 있는
 * 선택지도 모두 값과 글자가 같다.
 */
export function isPlaceholder(option: HTMLOptionElement): boolean {
  return (
    option.value === "" || (option.index === 0 && option.value === text(option))
  );
}

/** 선택된 라벨. 안내 문구만 선택돼 있으면 "". */
export function selectLabel(select: CustomSelect): string {
  const option = select.native.options[select.native.selectedIndex];
  return !option || isPlaceholder(option) ? "" : text(option);
}

export function selectOptions(select: CustomSelect): HTMLOptionElement[] {
  return [...select.native.options].filter((option) => !isPlaceholder(option));
}

/** 버튼을 누른다. 사이트는 누르는 즉시 `aria-expanded`를 바꾼다. 그대로면 동작이 없는 버튼이다. */
function pressTrigger({ trigger }: CustomSelect): boolean {
  const before = trigger.getAttribute("aria-expanded");
  trigger.click();
  return trigger.getAttribute("aria-expanded") !== before;
}

/**
 * 버튼으로 목록을 열고 `target`과 글자가 같은 항목 하나를 누른다. native
 * select와 버튼 글자가 모두 `target`이 돼야 성공이다. 목록에 없으면
 * option-unmatched, 둘 이상이면 실패다.
 *
 * 사이트는 행을 복사한 뒤 임의 번호로 만든 id로 칸을 찾아 버튼을 새로 만든다. 번호가 다른 칸과
 * 겹치면 복사된 버튼이 동작 없이 남는다(CF-641). 그때는 사이트가 하는 것처럼 select와 버튼
 * 글자를 직접 바꾼다.
 */
export async function writeCustomSelect(
  select: CustomSelect,
  target: string,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const option = selectOptions(select).find((o) => text(o) === target);
  if (!option) return "option-unmatched";
  const matches = Array.from(
    select.listbox.querySelectorAll<HTMLElement>('[role="option"]'),
  ).filter((option) => text(option) === target);
  if (matches.length !== 1) return "failed";
  const responds = pressTrigger(select);
  if (!owned()) return "failed";
  if (responds) matches[0].click();
  else {
    select.native.selectedIndex = option.index;
    select.trigger.textContent = target;
    select.native.dispatchEvent(new Event("change", { bubbles: true }));
  }
  const shows = () =>
    selectLabel(select) === target && text(select.trigger) === target;
  const done = await waitFor(shows, owned);
  if (select.trigger.getAttribute("aria-expanded") === "true")
    select.trigger.click();
  return done ? "written" : "failed";
}
