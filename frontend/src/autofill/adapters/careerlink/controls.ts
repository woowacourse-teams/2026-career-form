import { isVisibleWriteElement } from "../../dom/write-target";
import { formatProfileDate } from "../../profile/date-format";
import { waitFor } from "../hplace/v1-basic-write";
import { setNativeValue } from "../lotte/text";

/** 글 칸은 입력 뒤 약 250ms가 지나야 화면 상태에 반영된다. */
const typingCommitMs = 300;

export const compactText = (value: string | null | undefined) =>
  (value ?? "").replace(/[\s\u200b]+/g, "");

/** 화면에 보이는 라벨. 필수 표시(*)는 뺀다. */
export const labelText = (label: Element | null | undefined) =>
  (label?.textContent ?? "")
    .replace(/\s+/g, " ")
    .trim()
    .replace(/\s*\*$/, "");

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

const menuWaitMs = 1500;
const openMenu = (document: Document) =>
  document.querySelector<HTMLElement>('[role="listbox"]');

/** 선택 칸의 화면 값. 비어 있으면 폭 없는 공백만 있다. */
export const selectText = (trigger: Element) =>
  (trigger.textContent ?? "").replace(/\u200b/g, "").trim();

async function openSelect(
  trigger: HTMLElement,
  current: () => boolean,
): Promise<HTMLElement[]> {
  const document = trigger.ownerDocument;
  trigger.dispatchEvent(
    new MouseEvent("mousedown", { bubbles: true, button: 0 }),
  );
  const options = () => [
    ...(openMenu(document)?.querySelectorAll<HTMLElement>('[role="option"]') ??
      []),
  ];
  await waitFor(() => options().length > 0, current, menuWaitMs);
  return options();
}

/** 고르지 않고 닫는다. 목록이 받은 Escape는 입력 창까지 가지 않는다. */
async function dismissSelect(document: Document): Promise<void> {
  openMenu(document)?.dispatchEvent(
    new KeyboardEvent("keydown", { key: "Escape", bubbles: true }),
  );
  await menuClosed(document);
}

/** 닫히는 동안에는 입력 창이 가려져 있어 다음 칸을 볼 수 없다. */
const menuClosed = (document: Document) =>
  waitFor(
    () => !openMenu(document),
    () => true,
    menuWaitMs,
  );

export async function readSelectOptions(
  trigger: HTMLElement,
  current: () => boolean,
): Promise<string[]> {
  const options = await openSelect(trigger, current);
  const labels = options.map((option) => option.textContent!.trim());
  await dismissSelect(trigger.ownerDocument);
  return labels;
}

/** 맞는 선택지가 정확히 하나일 때만 고르고 화면 값을 다시 읽는다. */
export async function chooseSelect(
  trigger: HTMLElement,
  accepts: (label: string) => boolean,
  current: () => boolean,
): Promise<boolean> {
  const document = trigger.ownerDocument;
  const matches = (await openSelect(trigger, current)).filter((option) =>
    accepts(option.textContent!.trim()),
  );
  if (matches.length !== 1 || !current()) {
    await dismissSelect(document);
    return false;
  }
  const label = compactText(matches[0].textContent);
  matches[0].click();
  await menuClosed(document);
  return waitFor(() => compactText(selectText(trigger)) === label, current);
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
