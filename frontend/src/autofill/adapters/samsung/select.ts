import { waitFor } from "../hplace/v1-basic-write";
import { v1Text } from "../hplace/v1-dialog";

/**
 * 삼성 화면의 선택 칸(jQuery UI selectmenu): 숨은 native select와 보이는 단추 `<id>-button`이
 * 짝이다. 사이트는 목록을 누를 때만 고른 코드를 기억하고, 저장할 때 그 코드를 보낸다.
 */
export interface SelectMenu {
  native: HTMLSelectElement;
  button: HTMLElement;
}

export type SelectResult = "written" | "failed" | "option-unmatched";

export function selectMenu(native: HTMLSelectElement): SelectMenu | undefined {
  const button = native.ownerDocument.getElementById(`${native.id}-button`);
  return button ? { native, button } : undefined;
}

/** 고른 선택지의 이름. 단추에는 국가번호처럼 줄인 글자가 보일 수 있어 native select에서 읽는다. */
export const selectedLabel = ({
  native,
}: Pick<SelectMenu, "native">): string =>
  native.value ? v1Text(native.selectedOptions[0]) : "";

/** 마우스로 누르는 것과 같은 차례로 이벤트를 낸다. 목록은 마우스가 올라간 항목만 고른다. */
function press(element: HTMLElement, ...before: string[]): void {
  for (const type of [...before, "mousedown", "mouseup", "click"])
    element.dispatchEvent(
      new MouseEvent(type, { bubbles: true, cancelable: true, button: 0 }),
    );
}

/** 목록을 열고 이름이 `label`인 항목이 하나일 때만 누른다. */
export async function chooseOption(
  menu: SelectMenu,
  label: string,
  current: () => boolean,
): Promise<SelectResult> {
  const { native, button } = menu;
  const same = [...native.options].filter(
    (option) => option.value && v1Text(option) === label,
  );
  if (same.length !== 1) return same.length ? "failed" : "option-unmatched";
  press(button);
  const items = () => [
    ...(native.ownerDocument
      .getElementById(button.getAttribute("aria-owns") ?? "")
      ?.querySelectorAll<HTMLElement>('[role="option"]') ?? []),
  ];
  const item = () => items().find((element) => v1Text(element) === label);
  if (!(await waitFor(() => !!item(), current))) {
    if (button.getAttribute("aria-expanded") === "true") press(button);
    return "failed";
  }
  press(item()!, "mouseover", "mousemove");
  return (await waitFor(() => selectedLabel(menu) === label, current))
    ? "written"
    : "failed";
}
