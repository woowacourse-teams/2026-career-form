import type { Profile, ProfileEntry } from "../../../profile/model";
import { isDisplayed } from "../../dom/write-target";
import {
  kindOfEntry,
  type EducationRowKind,
} from "../../profile/education-row-kind";
import { universityAdditionalMajors } from "../../profile/university-additional-majors";
import { waitFor } from "../hplace/v1-basic-write";
import { writeLotteText } from "../lotte/text";
import type { EntryIssue, EntryPlan, EntryReport } from "../workflow";
import { isSamsungDocument, samsungStep } from "./fingerprint";
import majorGroups from "./major-groups.json";
import {
  majorQueries,
  pickMajor,
  schoolQueries,
  schoolRegion,
  shortSchool,
} from "./names";
import { chooseFromSearch } from "./search";
import { chooseOption, selectMenu } from "./select";

const title = "학력";
const degrees: Partial<Record<EducationRowKind, string>> = {
  JUNIOR_COLLEGE: "전문학사",
  UNIVERSITY: "학사",
  MASTER: "석사",
  DOCTOR: "박사",
};
/** 재학중과 휴학은 화면에 같은 뜻의 선택지가 없다. */
const graduations: Readonly<Record<string, string>> = {
  졸업: "졸업",
  졸업예정: "졸업 예정",
  수료: "수료",
  중퇴: "중퇴",
};

/** 표의 줄 하나. 대학교 하나가 주전공과 복수전공, 부전공의 줄로 나뉜다. */
interface EducationRow {
  values: ProfileEntry["values"];
  degree: string;
  major: string;
  majorType: string;
}

function rowsOf(profile: Profile): {
  rows: EducationRow[];
  issues: EntryIssue[];
} {
  const rows: EducationRow[] = [];
  const issues: EntryIssue[] = [];
  for (const entry of profile.education) {
    if (entry.sectionId === "highSchool") continue;
    const { values } = entry;
    const degree = degrees[kindOfEntry(entry) ?? "HIGH_SCHOOL"];
    const extra = universityAdditionalMajors(values);
    if (!degree || !extra)
      issues.push({
        section: title,
        entry: values.schoolName?.trim() || "이름 없는 항목",
        reason: degree
          ? "프로필의 복수전공·부전공 여부와 이름이 맞지 않아 주전공만 넣었어요."
          : "학사, 석사, 박사 중 하나로 정할 수 없어 넣지 않았어요.",
      });
    if (!degree) continue;
    rows.push(
      ...[
        { name: values.majorName?.trim() ?? "", classification: "주전공" },
        ...(extra ?? []),
      ].map(({ name, classification }) => ({
        values,
        degree,
        major: name,
        majorType: classification,
      })),
    );
  }
  return { rows, issues };
}

/** 확장이 더한 줄. 페이지가 열려 있는 동안만 기억한다. */
const ownRows = new WeakSet<Element>();

const tableRows = (document: Document) => [
  ...document.querySelectorAll<HTMLElement>("#educationForm tbody tr.formBox"),
];
const addButton = (document: Document) =>
  document.querySelector<HTMLButtonElement>("#addEducationBtn");

/** 더할 학력 줄 수. 화면은 읽기만 한다. */
export function planSamsungEntries(
  document: Document,
  profile: Profile,
): EntryPlan {
  const nothing = { sections: [], total: 0 };
  if (!isSamsungDocument(document) || samsungStep(document) !== "car_schl")
    return { ...nothing, issues: [] };
  const { rows, issues } = rowsOf(profile);
  const button = addButton(document);
  if (!rows.length) return { ...nothing, issues };
  if (!button || !isDisplayed(button))
    return {
      ...nothing,
      issues: [
        ...issues,
        {
          section: title,
          reason: "최종학력을 고른 뒤 다시 자동 기입을 눌러 주세요.",
        },
      ],
    };
  const existing = tableRows(document);
  if (existing.length)
    return {
      ...nothing,
      issues: existing.every((row) => ownRows.has(row))
        ? issues
        : [
            ...issues,
            { section: title, reason: "이미 줄이 있어 추가하지 않았어요." },
          ],
    };
  return {
    sections: [{ title, count: rows.length }],
    total: rows.length,
    issues,
  };
}

const selectIn = (row: Element, name: string) =>
  row.querySelector<HTMLSelectElement>(`select.${name}`);

/** 사이트는 새 줄의 목록을 모두 받은 뒤에야 학력에 맞는 졸업구분을 불러온다. */
async function addRow(
  document: Document,
  current: () => boolean,
): Promise<HTMLElement | undefined> {
  const before = tableRows(document).length;
  addButton(document)?.click();
  const added = () => tableRows(document)[before];
  const loaded = (name: string) =>
    (selectIn(added(), name)?.options.length ?? 0) > 1;
  const ready = await waitFor(
    () =>
      !!added() &&
      ["schllocctry", "majgrp", "adtype"].every(loaded) &&
      !!selectMenu(selectIn(added(), "schlcarr")!),
    current,
    8000,
  );
  return ready ? added() : undefined;
}

async function choose(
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

const groupOf = (major: string) =>
  Object.entries(majorGroups).find(([, majors]) => majors.includes(major))?.[0];

/** 국내 학교는 입학과 졸업으로 받는 달이 정해져 있고(`data-month`), 다른 달은 저장할 때 막는다. */
async function writeMonth(
  row: Element,
  name: string,
  date: string | undefined,
  current: () => boolean,
): Promise<void> {
  const input = row.querySelector<HTMLInputElement>(`input[name="${name}"]`);
  const [, month, number] = /^(\d{4}-(\d{2}))/.exec(date?.trim() ?? "") ?? [];
  const accepted = input?.dataset.month?.split(" ").map(Number);
  if (
    input &&
    !input.disabled &&
    month &&
    (!accepted || accepted.includes(Number(number)))
  )
    await writeLotteText(input, month, current);
}

/** 사이트가 졸업구분에 맞춰 받는 달을 바꾸는 데 걸리는 시간. */
const graduationMs = 200;

/** 비운 칸은 결과 화면이 화면에서 직접 읽어 알린다. 학력을 바꾸면 학교가 지워지므로 차례를 지킨다. */
async function fillRow(
  row: HTMLElement,
  { values, degree, major, majorType }: EducationRow,
  current: () => boolean,
): Promise<void> {
  const input = (name: string) =>
    row.querySelector<HTMLInputElement>(`input[name="${name}"]`)!;
  await choose(row, "schlcarr", degree, current);
  const region = schoolRegion(values.schoolRegion);
  const place = ["광주", "전남"].includes(region) ? "전남광주" : region;
  await choose(row, "schllocctry", place && `대한민국(${place})`, current);
  const school = values.schoolName?.trim();
  if (school)
    await chooseFromSearch(
      input("schlcd"),
      schoolQueries(school),
      (names) => {
        const same = names.filter(
          (name) => shortSchool(name) === shortSchool(school),
        );
        return same.length === 1 ? same[0] : undefined;
      },
      current,
    );
  await choose(
    row,
    "grad",
    graduations[values.completionStatus?.trim() ?? ""],
    current,
  );
  const settled = Date.now() + graduationMs;
  if (
    major &&
    (await chooseFromSearch(
      input("majCd"),
      majorQueries(major),
      (names) => pickMajor(names, major),
      current,
    ))
  )
    await choose(row, "majgrp", groupOf(input("majCd").value.trim()), current);
  await waitFor(() => Date.now() >= settled, current);
  await writeMonth(row, "term_start", values.startDate, current);
  await writeMonth(row, "term_end", values.endDate, current);
  await choose(row, "adtype", majorType, current);
}

/** 승인받은 학력 줄을 프로필 순서로 더하고 채운다. 저장은 사용자가 한다. */
export async function* fillSamsungEntries(
  document: Document,
  profile: Profile,
  signal: AbortSignal,
  onProgress: (done: number, section: string) => void,
): AsyncGenerator<EntryReport, void, void> {
  const { issues } = planSamsungEntries(document, profile);
  const { rows } = rowsOf(profile);
  let added = 0;
  for (const planned of rows) {
    const row = await addRow(document, () => !signal.aborted);
    if (signal.aborted) return;
    if (!row) {
      issues.push({
        section: title,
        entry: planned.values.schoolName?.trim() || "이름 없는 항목",
        reason: "학력 줄이 추가되지 않았어요.",
      });
      break;
    }
    ownRows.add(row);
    await fillRow(row, planned, () => !signal.aborted && row.isConnected);
    onProgress(++added, title);
  }
  yield { saved: [{ section: title, count: added }], issues };
}
