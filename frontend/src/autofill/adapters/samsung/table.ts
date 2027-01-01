import type { Profile } from "../../../profile/model";
import { waitFor } from "../hplace/v1-basic-write";
import { writeLotteText } from "../lotte/text";
import type { EntryIssue } from "../workflow";
import { chooseOption, selectMenu } from "./select";

export interface SamsungRow {
  /** 줄을 넣지 못했을 때 알리는 이름. */
  name: string;
  /** 비운 칸은 결과 화면이 화면에서 직접 읽어 알린다. */
  fill(row: HTMLElement, current: () => boolean): Promise<void>;
}

/** 단추를 눌러 줄을 더하는 표. */
export interface SamsungTable {
  title: string;
  form: string;
  addButton: string;
  /** 더한 줄의 목록이 모두 와서 칸을 쓸 수 있는지. */
  ready(row: HTMLElement): boolean;
  rows(profile: Profile): { rows: SamsungRow[]; issues: EntryIssue[] };
}

export const selectIn = (row: Element, name: string) =>
  row.querySelector<HTMLSelectElement>(`select.${name}`);

export async function chooseIn(
  row: Element,
  name: string,
  label: string | undefined,
  current: () => boolean,
): Promise<void> {
  const select = selectIn(row, name);
  const menu = select && selectMenu(select);
  if (!menu || !label) return;
  await waitFor(() => menu.native.options.length > 1, current, 5000);
  await chooseOption(menu, label, current);
}

/** 사이트가 정한 글자 수를 넘으면 자르지 않고 비운다. */
export async function writeIn(
  row: Element,
  name: string,
  value: string | undefined,
  current: () => boolean,
): Promise<void> {
  const control = row.querySelector<HTMLInputElement | HTMLTextAreaElement>(
    `[name="${name}"]`,
  );
  const target = value?.trim();
  if (control && !control.disabled && target)
    await writeLotteText(control, target, current);
}

/** 받는 달이 정해진 칸(`data-month`)에는 다른 달을 쓰지 않는다. 쓰면 저장할 때 막힌다. */
export async function writeMonthIn(
  row: Element,
  name: string,
  date: string | undefined,
  current: () => boolean,
): Promise<void> {
  const [, month, number] = /^(\d{4}-(\d{2}))/.exec(date?.trim() ?? "") ?? [];
  const accepted = row
    .querySelector<HTMLInputElement>(`input[name="${name}"]`)
    ?.dataset.month?.split(" ")
    .map(Number);
  if (month && (!accepted || accepted.includes(Number(number))))
    await writeIn(row, name, month, current);
}
