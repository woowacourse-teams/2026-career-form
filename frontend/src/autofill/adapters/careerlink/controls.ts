import { isVisibleWriteElement } from "../../dom/write-target";
import { formatProfileDate } from "../../profile/date-format";
import { waitFor } from "../hplace/v1-basic-write";
import { setNativeValue } from "../lotte/text";

/** 글 칸은 입력 뒤 약 250ms가 지나야 화면 상태에 반영된다. */
const typingCommitMs = 300;

export const compactText = (value: string | null | undefined) =>
  (value ?? "").replace(/[\s\u200b]+/g, "");

/** 라벨 글자. 필수 표시(*)는 뺀다. */
export const labelText = (label: Element | null | undefined) =>
  compactText(label?.textContent).replace(/\*$/, "");

export const isPressed = (button: Element) =>
  button.getAttribute("aria-pressed") === "true";

/** `root` 안에서 보이는 토글 버튼 묶음. */
export function toggleGroups(root: ParentNode): HTMLButtonElement[][] {
  return [...root.querySelectorAll<HTMLElement>('[role="group"]')]
    .filter(isVisibleWriteElement)
    .map((group) => [
      ...group.querySelectorAll<HTMLButtonElement>("button[aria-pressed]"),
    ])
    .filter((buttons) => buttons.length > 0);
}

/** 라벨이 `label`과 같은 버튼이 정확히 하나일 때만 돌려준다. */
export function toggleByLabel(
  buttons: readonly HTMLButtonElement[],
  label: string,
): HTMLButtonElement | undefined {
  const matches = buttons.filter(
    (button) => compactText(button.textContent) === compactText(label),
  );
  return matches.length === 1 ? matches[0] : undefined;
}

export async function pressToggle(
  button: HTMLButtonElement,
  current: () => boolean,
): Promise<boolean> {
  if (!isPressed(button)) button.click();
  return waitFor(() => isPressed(button), current);
}

type TextControl = HTMLInputElement | HTMLTextAreaElement;

/** 글 칸에 쓴다. 최대 길이를 넘는 값은 잘리므로 쓰지 않는다. */
export function typeText(control: TextControl, value: string): boolean {
  if (control.maxLength >= 0 && value.length > control.maxLength) return false;
  control.focus();
  setNativeValue(control, value);
  control.dispatchEvent(new Event("input", { bubbles: true }));
  control.blur();
  return true;
}

/** 입력이 화면 상태에 반영될 때까지 기다린다. 멈추면 false. */
export async function settleTyping(current: () => boolean): Promise<boolean> {
  const committedAt = Date.now() + typingCommitMs;
  return waitFor(() => Date.now() >= committedAt, current);
}

/** 날짜 칸의 안내 문구(YYYY.MM.DD 또는 YYYY/MM/DD) 형식으로 바꾼 프로필 날짜. */
export function dateValueFor(
  input: HTMLInputElement,
  profileDate: string,
): string | undefined {
  const format = input.placeholder;
  if (format !== "YYYY.MM.DD" && format !== "YYYY/MM/DD") return undefined;
  const formatted = formatProfileDate(profileDate.trim(), format);
  return formatted.status === "resolved" ? formatted.value : undefined;
}

/** 날짜 부품은 입력 이벤트의 data에 전체 날짜가 있어야 값을 받아들인다. */
export async function typeDate(
  input: HTMLInputElement,
  value: string,
  current: () => boolean,
): Promise<boolean> {
  input.focus();
  setNativeValue(input, value);
  input.dispatchEvent(new InputEvent("input", { bubbles: true, data: value }));
  input.blur();
  return waitFor(() => input.value === value, current);
}
