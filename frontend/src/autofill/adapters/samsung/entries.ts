import type { Profile } from "../../../profile/model";
import { isDisplayed } from "../../dom/write-target";
import { waitFor } from "../hplace/v1-basic-write";
import type { EntryIssue, EntryPlan, EntryReport } from "../workflow";
import { careerTable } from "./career-rows";
import { certificateTable, examTable } from "./certificate-rows";
import { educationTable } from "./education-rows";
import { isSamsungDocument, samsungStep } from "./fingerprint";
import type { SamsungRow, SamsungTable } from "./table";

const tables: Readonly<Record<string, readonly SamsungTable[]>> = {
  car_schl: [educationTable],
  car_carr: [careerTable],
  car_cert: [examTable, certificateTable],
};

/** 확장이 더한 줄. 페이지가 열려 있는 동안만 기억한다. */
const ownRows = new WeakSet<Element>();

const tableRows = (document: Document, { form }: SamsungTable) => [
  ...document.querySelectorAll<HTMLElement>(`${form} tbody tr.formBox`),
];
const addButton = (document: Document, table: SamsungTable) =>
  document.querySelector<HTMLElement>(table.addButton);

interface TablePlan {
  table: SamsungTable;
  rows: SamsungRow[];
  issues: EntryIssue[];
}

function planTable(
  document: Document,
  table: SamsungTable,
  profile: Profile,
): TablePlan {
  const { rows, issues } = table.rows(profile);
  const without = (reason?: string): TablePlan => ({
    table,
    rows: [],
    issues: reason ? [...issues, { section: table.title, reason }] : issues,
  });
  if (!rows.length) return without();
  const button = addButton(document, table);
  // 학력 표는 최종학력을 골라야 나타난다.
  if (!button || !isDisplayed(button))
    return without("최종학력을 고른 뒤 다시 자동 기입을 눌러 주세요.");
  const existing = tableRows(document, table);
  if (existing.length)
    return without(
      existing.every((row) => ownRows.has(row))
        ? undefined
        : "이미 줄이 있어 추가하지 않았어요.",
    );
  return { table, rows, issues };
}

const planTables = (document: Document, profile: Profile): TablePlan[] =>
  isSamsungDocument(document)
    ? (tables[samsungStep(document) ?? ""] ?? []).map((table) =>
        planTable(document, table, profile),
      )
    : [];

/** 표마다 더할 줄 수. 화면은 읽기만 한다. */
export function planSamsungEntries(
  document: Document,
  profile: Profile,
): EntryPlan {
  const plans = planTables(document, profile);
  const sections = plans
    .filter(({ rows }) => rows.length)
    .map(({ table, rows }) => ({ title: table.title, count: rows.length }));
  return {
    sections,
    total: sections.reduce((sum, { count }) => sum + count, 0),
    issues: plans.flatMap(({ issues }) => issues),
  };
}

async function addRow(
  document: Document,
  table: SamsungTable,
  current: () => boolean,
): Promise<HTMLElement | undefined> {
  const before = tableRows(document, table).length;
  addButton(document, table)?.click();
  const added = () => tableRows(document, table)[before];
  const ready = await waitFor(
    () => !!added() && table.ready(added()),
    current,
    8000,
  );
  return ready ? added() : undefined;
}

/** 승인받은 줄을 프로필 순서로 더하고 채운다. 저장은 사용자가 한다. */
export async function* fillSamsungEntries(
  document: Document,
  profile: Profile,
  signal: AbortSignal,
  onProgress: (done: number, section: string) => void,
): AsyncGenerator<EntryReport, void, void> {
  const plans = planTables(document, profile);
  const issues = plans.flatMap((plan) => plan.issues);
  const saved: EntryReport["saved"] = [];
  let done = 0;
  for (const { table, rows } of plans) {
    const { title: section } = table;
    let count = 0;
    for (const planned of rows) {
      const row = await addRow(document, table, () => !signal.aborted);
      if (signal.aborted) return;
      if (!row) {
        issues.push({
          section,
          entry: planned.name,
          reason: "줄이 추가되지 않았어요.",
        });
        break;
      }
      ownRows.add(row);
      await planned.fill(row, () => !signal.aborted && row.isConnected);
      count += 1;
      onProgress(++done, section);
    }
    if (count) saved.push({ section, count });
  }
  yield { saved, issues };
}
