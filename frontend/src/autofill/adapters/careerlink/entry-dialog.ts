import type { ProfileEntry } from "../../../profile/model";
import { isDisplayed } from "../../dom/write-target";
import { waitFor } from "../hplace/v1-basic-write";
import { dialogButton, v1Text } from "../hplace/v1-dialog";
import {
  chooseSelect,
  dateValueFor,
  isPressed,
  labelText,
  pressToggle,
  readSelectOptions,
  selectText,
  toggleByLabel,
  toggleGroups,
  typeDate,
  writeText,
} from "./controls";
import { chooseFromSearch } from "./search-list";
import type { CareerlinkSection, EntryField } from "./sections";

const dialogOpenMs = 3000;
const fieldAppearMs = 1000;
const saveMs = 8000;
/** 저장·닫기 뒤 화면이 줄을 다시 읽는 동안 줄 수가 잠깐 달라진다. */
const rowsQuietMs = 500;
const always = () => true;

type EntryOutcome =
  | {
      status: "saved";
      entry: ProfileEntry;
      unfilled: string[];
      /** 화면이 정한 값이 프로필과 다른 칸. */
      differing: string[];
      /** 선택지가 정해진 구역에서 다른 항목도 선택지에 있다. */
      moreOffered: boolean;
    }
  /** 필수 칸이 비어 저장하지 않고 창을 열어 두었다. */
  | {
      status: "left-open";
      entry: ProfileEntry;
      missing: string[];
      unfilled: string[];
      differing: string[];
    }
  /** 저장하기를 눌렀지만 줄이 늘지 않았다. */
  | { status: "unconfirmed"; entry: ProfileEntry }
  /** 안내 창이 뜨거나 입력 창이 사라졌다. */
  | { status: "interrupted"; entry?: ProfileEntry }
  | { status: "stopped"; entry?: ProfileEntry }
  /** 추가 버튼으로 입력 창이 열리지 않았다. */
  | { status: "not-opened" }
  /** 화면의 선택지에 맞는 항목이 없어 저장 없이 닫았다. */
  | { status: "no-choice" };

const sectionCard = (document: Document, code: string): HTMLElement | null =>
  document.getElementById(`center-${code}`);

export const openDialogs = (document: Document): HTMLElement[] => [
  ...document.querySelectorAll<HTMLElement>(
    '[role="dialog"], [role="alertdialog"]',
  ),
];

/** 저장된 줄. 추가를 누른 순간 빈 줄이 생기므로 입력 창이 닫혀 있을 때만 센다. */
export function sectionRows(
  document: Document,
  { code, wrapsRows }: CareerlinkSection,
): Element[] {
  const content = sectionCard(document, code)?.querySelector(
    '[class*="CardContent-root"]',
  );
  const holder = wrapsRows ? content?.firstElementChild : content;
  return [...(holder?.children ?? [])];
}

/** 줄 수가 잠잠해질 때까지 기다린 값. */
async function settledRowCount(
  document: Document,
  section: CareerlinkSection,
): Promise<number> {
  let count = -1;
  let since = Date.now();
  await waitFor(
    () => {
      const now = sectionRows(document, section).length;
      if (now !== count) {
        count = now;
        since = Date.now();
      }
      return Date.now() - since >= rowsQuietMs;
    },
    always,
    saveMs,
  );
  return count;
}

async function openEntryDialog(
  document: Document,
  section: CareerlinkSection,
): Promise<HTMLElement | undefined> {
  const buttons = sectionCard(
    document,
    section.code,
  )?.querySelectorAll<HTMLButtonElement>('[class*="CardHeader-root"] button');
  if (openDialogs(document).length || buttons?.length !== 1) return undefined;
  buttons[0].click();
  await waitFor(() => openDialogs(document).length > 0, always, dialogOpenMs);
  const dialogs = openDialogs(document);
  // 삭제하기가 있으면 이미 저장된 줄의 창이다.
  return dialogs.length === 1 && !dialogButton(dialogs[0], "삭제하기")
    ? dialogs[0]
    : undefined;
}

type Control = HTMLInputElement | HTMLTextAreaElement;
type Located = { label: string } & (
  | { kind: "input"; input: Control }
  | { kind: "select"; trigger: HTMLElement }
  | { kind: "toggle"; buttons: HTMLButtonElement[] }
  | { kind: "rating"; stars: HTMLInputElement[] }
);

export const selectTrigger = (native: Element) =>
  native.parentElement?.querySelector<HTMLElement>(
    '[role="button"][aria-haspopup="listbox"]',
  ) ?? undefined;

/** 이름 있는 칸의 라벨은 입력과 연결돼 있지 않고 같은 묶음 안에 있다. */
export const labelFor = (control: Control): Element | null =>
  control.labels?.[0] ??
  control.closest('[class*="FormControl-root"]')?.querySelector("label") ??
  null;

const isStarred = (box: Element | null) =>
  [...(box?.querySelectorAll("p") ?? [])].some((text) => v1Text(text) === "*");

/** 별점은 라벨 요소 대신 묶음의 첫 문단에 이름이 있다. */
const ratingBox = (stars: readonly HTMLInputElement[]) =>
  stars[0].closest('[class*="FormControl-root"]');
const ratings = (dialog: HTMLElement): Located[] =>
  [...dialog.querySelectorAll<HTMLElement>('[class*="Rating-root"]')]
    .filter(isDisplayed)
    .map((root) => [
      ...root.querySelectorAll<HTMLInputElement>('input[type="radio"]'),
    ])
    // 저장된 줄은 수준을 입력 없는 별 그림으로만 보여 준다.
    .filter((stars) => stars.length > 0)
    .map((stars) => ({
      kind: "rating",
      stars,
      label: v1Text(ratingBox(stars)?.querySelector("p")),
    }));

/**
 * `root`에 그려진 입력 칸 전부. 자동 높이용으로 숨긴 복제 칸은 빠진다. 창이 열려 있으면 화면이
 * 본문을 aria-hidden으로 가리므로 그것만으로는 숨은 칸이 아니다.
 */
function visibleControls(root: HTMLElement): Located[] {
  const controls = [
    ...root.querySelectorAll<Control>(
      'input:not([type="radio"], [type="file"]), textarea',
    ),
  ].flatMap((control): Located[] => {
    const label = labelText(labelFor(control));
    const trigger = selectTrigger(control);
    if (control.getAttribute("aria-hidden") === "true")
      return trigger && isDisplayed(trigger)
        ? [{ kind: "select", trigger, label }]
        : [];
    return isDisplayed(control)
      ? [{ kind: "input", input: control, label }]
      : [];
  });
  const toggles = toggleGroups(root)
    .filter(([button]) => isDisplayed(button))
    .map((buttons): Located => ({
      kind: "toggle",
      buttons,
      label: buttons.map((button) => v1Text(button)).join("/"),
    }));
  return [...controls, ...toggles, ...ratings(root)];
}

const nativeOf = (located: Located): Control | undefined =>
  located.kind === "input"
    ? located.input
    : located.kind === "select"
      ? (located.trigger.parentElement?.querySelector<Control>(
          'input[aria-hidden="true"]',
        ) ?? undefined)
      : undefined;

function matchesField(located: Located, field: EntryField): boolean {
  switch (field.kind) {
    case "toggle":
      return (
        located.kind === "toggle" &&
        toggleByLabel(located.buttons, field.group) !== undefined
      );
    case "select":
      return (
        located.kind === "select" && nativeOf(located)?.name === field.name
      );
    case "rating":
      return located.kind === "rating" && located.stars[0].name === field.name;
    case "text":
      return located.kind === "input" && located.input.name === field.name;
    case "check":
      return (
        located.kind === "input" &&
        located.input.type === "checkbox" &&
        located.label === field.label
      );
    case "date":
      return (
        located.kind === "input" &&
        located.input.placeholder.startsWith("YYYY") &&
        field.label.test(located.label)
      );
    case "search":
      return (
        located.kind === "input" &&
        located.input.getAttribute("role") === "combobox" &&
        field.label.test(located.label)
      );
  }
}

/** 칸이 하나로 정해질 때만 돌려준다. 다른 칸에 따라 나타나는 칸은 잠시 기다린다. */
async function locate(
  dialog: HTMLElement,
  field: EntryField,
  current: () => boolean,
): Promise<Located | undefined> {
  const find = () =>
    visibleControls(dialog).filter((located) => matchesField(located, field));
  if ("appears" in field && field.appears)
    await waitFor(() => find().length > 0, current, fieldAppearMs);
  const found = find();
  return found.length === 1 ? found[0] : undefined;
}

const isEmpty = (located: Located) => {
  if (located.kind === "toggle") return !located.buttons.some(isPressed);
  if (located.kind === "rating")
    return !located.stars.some(({ checked, value }) => checked && value);
  if (located.kind === "select") return selectText(located.trigger) === "";
  return located.input instanceof HTMLInputElement &&
    located.input.type === "checkbox"
    ? !located.input.checked
    : located.input.value.trim() === "";
};

const isLocked = (located: Located) =>
  located.kind === "toggle" || located.kind === "rating"
    ? (located.kind === "toggle" ? located.buttons : located.stars).some(
        ({ disabled }) => disabled,
      )
    : nativeOf(located)?.disabled === true ||
      (located.kind === "select" &&
        located.trigger.getAttribute("aria-disabled") === "true");

async function write(
  located: Located,
  field: EntryField,
  current: () => boolean,
): Promise<boolean> {
  if (located.kind === "toggle") {
    const button =
      field.kind === "toggle" && toggleByLabel(located.buttons, field.choice);
    return !!button && pressToggle(button, current);
  }
  if (located.kind === "rating") {
    const star =
      field.kind === "rating" &&
      located.stars.find(({ value }) => value === field.value);
    if (!star) return false;
    star.click();
    return waitFor(() => star.checked, current);
  }
  if (located.kind === "select")
    return (
      field.kind === "select" &&
      chooseSelect(located.trigger, field.accepts, current)
    );
  const input = located.input;
  // 반영되기 전에 다음 칸을 바꾸면 화면이 다시 그리면서 넣은 글자를 잃을 수 있다.
  if (field.kind === "text") return writeText(input, field.value, current);
  if (!(input instanceof HTMLInputElement)) return false;
  if (field.kind === "check") {
    if (!input.checked) input.click();
    return waitFor(() => input.checked, current);
  }
  if (field.kind === "date") {
    const value = dateValueFor(input, field.value);
    return !!value && typeDate(input, value, current);
  }
  return (
    field.kind === "search" && chooseFromSearch(input, field.target, current)
  );
}

/** 기본값이 눌려 있는 토글을 빼면, 이미 값이 있는 칸은 화면이 채운 것이라 그대로 둔다. */
async function fill(
  dialog: HTMLElement,
  fields: readonly EntryField[],
  current: () => boolean,
): Promise<string[]> {
  const unfilled: string[] = [];
  for (const field of fields) {
    if (!current()) break;
    const located = await locate(dialog, field, current);
    if (!located || isLocked(located)) continue;
    if (located.kind !== "toggle" && !isEmpty(located)) continue;
    if (!(await write(located, field, current))) unfilled.push(located.label);
  }
  return unfilled;
}

function isRequired(located: Located): boolean {
  if (located.kind === "toggle") {
    const box = located.buttons[0].closest('[class*="FormControl-root"]');
    return (
      isStarred(box) ||
      box
        ?.querySelector('[class*="FormHelperText-root"]')
        ?.textContent?.trim()
        .startsWith("필수") === true
    );
  }
  if (located.kind === "rating") return isStarred(ratingBox(located.stars));
  const native = nativeOf(located);
  return (
    !!native &&
    (native.required || /\*\s*$/.test(labelFor(native)?.textContent ?? ""))
  );
}

/** 비어 있는 필수 칸. 화면이 채우는 잠긴 칸도 비어 있으면 저장되지 않는다. */
export const emptyRequired = (
  root: HTMLElement,
): { label: string; element: HTMLElement }[] =>
  visibleControls(root)
    .filter((located) => isRequired(located) && isEmpty(located))
    .map((located) => ({
      label: located.label,
      element:
        located.kind === "input"
          ? located.input
          : located.kind === "select"
            ? located.trigger
            : located.kind === "toggle"
              ? located.buttons[0]
              : located.stars[0],
    }));

/** 학교를 고르면 화면이 정하고 잠그는 선택 칸 가운데 프로필과 뜻이 다른 것. */
const differingValues = (dialog: HTMLElement, fields: readonly EntryField[]) =>
  fields.flatMap((field) => {
    if (field.kind !== "select") return [];
    const [located] = visibleControls(dialog).filter((control) =>
      matchesField(control, field),
    );
    return located?.kind === "select" &&
      !isEmpty(located) &&
      !field.accepts(selectText(located.trigger))
      ? [located.label]
      : [];
  });

/** 저장하기를 한 번만 누르고, 창이 닫히고 줄이 하나 늘었는지 본다. */
async function save(
  document: Document,
  section: CareerlinkSection,
  dialog: HTMLElement,
  rowsBefore: number,
): Promise<boolean> {
  const actions = dialog.querySelector('[class*="DialogActions-root"]');
  const button = actions && dialogButton(actions, "저장하기");
  if (!button) return false;
  button.click();
  return (
    (await waitFor(() => !openDialogs(document).length, always, saveMs)) &&
    (await settledRowCount(document, section)) === rowsBefore + 1
  );
}

/** 창 제목의 닫기만 누르고 사라지기를 기다린다. */
export async function dismissDialog(dialog: HTMLElement): Promise<void> {
  dialog.querySelector<HTMLButtonElement>('button[aria-label="닫기"]')?.click();
  await waitFor(() => !dialog.isConnected, always, saveMs);
}

/** 확장이 연 입력 창을 저장하지 않고 닫는다. 남은 창이 없으면 true. */
export async function closeWithoutSaving(
  document: Document,
  section: CareerlinkSection,
): Promise<boolean> {
  const [dialog] = openDialogs(document);
  if (dialog) await dismissDialog(dialog);
  await settledRowCount(document, section);
  return !openDialogs(document).length;
}

/** 창이 모두 닫히거나 멈출 때까지 화면이 바뀔 때만 확인한다. */
function dialogsClosed(document: Document, signal: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    const check = () => {
      if (!signal.aborted && openDialogs(document).length) return;
      observer.disconnect();
      signal.removeEventListener("abort", check);
      resolve();
    };
    const observer = new MutationObserver(check);
    observer.observe(document.body, { childList: true, subtree: true });
    signal.addEventListener("abort", check);
    check();
  });
}

/** 사용자가 창을 닫고 줄 수가 잠잠해질 때까지 시간 제한 없이 기다린다. 멈추면 false. */
export async function userClosesDialogs(
  document: Document,
  section: CareerlinkSection,
  signal: AbortSignal,
): Promise<boolean> {
  do {
    await dialogsClosed(document, signal);
    if (signal.aborted) return false;
    await settledRowCount(document, section);
  } while (openDialogs(document).length);
  return !signal.aborted;
}

/** 넣을 수 있는 항목. 선택지가 정해진 구역은 화면의 선택지에 있는 것만 남긴다. */
async function acceptedEntries(
  dialog: HTMLElement,
  { offered }: CareerlinkSection,
  candidates: readonly ProfileEntry[],
  current: () => boolean,
): Promise<readonly ProfileEntry[]> {
  if (!offered) return candidates;
  const select = visibleControls(dialog).find(
    (located) =>
      located.kind === "select" && nativeOf(located)?.name === offered.name,
  );
  if (select?.kind !== "select") return [];
  const labels = await readSelectOptions(select.trigger, current);
  return candidates.filter((entry) =>
    labels.some((label) => offered.matches(entry, label)),
  );
}

/**
 * 추가 버튼으로 입력 창을 열어 항목 하나를 채우고 저장한다. 필수 칸이 비면 저장하지 않고
 * 창을 열어 둔다. 저장하기는 이 창 안의 것만, 많아야 한 번 누른다. `saves`가 false면
 * 채우기만 하고 저장은 사용자에게 맡긴다.
 */
export async function addEntry(
  document: Document,
  section: CareerlinkSection,
  candidates: readonly ProfileEntry[],
  signal: AbortSignal,
  saves = true,
): Promise<EntryOutcome> {
  const rowsBefore = sectionRows(document, section).length;
  const dialog = await openEntryDialog(document, section);
  if (!dialog)
    return {
      status: openDialogs(document).length > 1 ? "interrupted" : "not-opened",
    };
  const alone = () => {
    const dialogs = openDialogs(document);
    return dialogs.length === 1 && dialogs[0] === dialog;
  };
  const current = () => !signal.aborted && alone();
  const halted = (entry?: ProfileEntry): EntryOutcome => ({
    status: alone() ? "stopped" : "interrupted",
    ...(entry ? { entry } : {}),
  });

  const accepted = await acceptedEntries(dialog, section, candidates, current);
  const [entry] = accepted;
  if (!current()) return halted(entry);
  if (!entry) {
    await closeWithoutSaving(document, section);
    return { status: "no-choice" };
  }
  const fields = section.fields(entry);
  const failed = await fill(dialog, fields, current);
  if (!current()) return halted(entry);
  const missing = emptyRequired(dialog).map(({ label }) => label);
  const differing = differingValues(dialog, fields);
  const unfilled = failed.filter((label) => !missing.includes(label));
  if (missing.length || !saves)
    return { status: "left-open", entry, missing, unfilled, differing };
  return (await save(document, section, dialog, rowsBefore))
    ? {
        status: "saved",
        entry,
        unfilled,
        differing,
        moreOffered: !!section.offered && accepted.length > 1,
      }
    : { status: "unconfirmed", entry };
}
