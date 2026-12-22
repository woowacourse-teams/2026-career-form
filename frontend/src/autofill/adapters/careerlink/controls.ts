import { displayState } from "../../dom/read-pass";
import { formatProfileDate } from "../../profile/date-format";
import { waitFor } from "../hplace/v1-basic-write";
import { normalizedCatalogLabel } from "../../profile/catalog-match";
import { v1Text } from "../hplace/v1-dialog";
import { setNativeValue, writeLotteText } from "../lotte/text";

/** 글 칸은 입력 뒤 약 250ms가 지나야 화면 상태에 반영된다. */
const typingCommitMs = 300;

/** 화면에 보이는 라벨. 필수 표시(*)는 뺀다. */
export const labelText = (label: Element | null | undefined) =>
  v1Text(label).replace(/\s*\*$/, "");

export const isPressed = (button: Element) =>
  button.getAttribute("aria-pressed") === "true";

/** 입력 창이 본문을 aria-hidden으로 가려도 화면에 그려지는 칸이면 true. */
export function isDisplayed(element: Element): boolean {
  for (let node: Element | null = element; node; node = node.parentElement) {
    const { display, visibility } = displayState(node);
    if (display === "none" || visibility === "hidden") return false;
  }
  return true;
}

/** `root` 안의 토글 버튼 묶음. */
export function toggleGroups(root: ParentNode): HTMLButtonElement[][] {
  return [...root.querySelectorAll<HTMLElement>('[role="group"]')]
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
    (button) =>
      normalizedCatalogLabel(button.textContent!) ===
      normalizedCatalogLabel(label),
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

/** 글 칸에 쓰고 화면 상태에 반영된 뒤 다시 읽는다. */
export async function writeText(
  control: HTMLInputElement | HTMLTextAreaElement,
  value: string,
  current: () => boolean,
  shows: (shown: string) => boolean = (shown) => shown === value,
): Promise<boolean> {
  if (!(await writeLotteText(control, value, current, shows))) return false;
  const committedAt = Date.now() + typingCommitMs;
  return (
    (await waitFor(() => Date.now() >= committedAt, current)) &&
    shows(control.value)
  );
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
  const label = matches[0].textContent!.trim();
  matches[0].click();
  await menuClosed(document);
  return waitFor(() => selectText(trigger) === label, current);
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

/** 날짜·검색 부품은 입력 이벤트의 data에 전체 글자가 있어야 값을 받아들인다. */
export function typeWithData(input: HTMLInputElement, value: string): void {
  setNativeValue(input, value);
  input.dispatchEvent(new InputEvent("input", { bubbles: true, data: value }));
}

export async function typeDate(
  input: HTMLInputElement,
  value: string,
  current: () => boolean,
): Promise<boolean> {
  input.focus();
  typeWithData(input, value);
  input.blur();
  return waitFor(() => input.value === value, current);
}
