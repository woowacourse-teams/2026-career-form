import type { Profile, ProfileEntry } from "../../../profile/model";
import { kindOfEntry } from "../../profile/education-row-kind";
import type { EntryIssue, EntryPlan, EntryReport } from "../workflow";
import {
  addEntry,
  openDialogs,
  sectionCard,
  sectionRows,
  type EntryOutcome,
} from "./entry-dialog";
import {
  careerlinkSection,
  matchesCertificate,
  type CareerlinkSection,
} from "./sections";

const requiredCertificates = "LIMIT_LCNS_1_INFO";
const additionalCertificates = "LCNS_INFO";

/** 확장이 이 구역에 만든 줄. 페이지가 열려 있는 동안만 기억하고 저장하지 않는다. */
interface SectionMemory {
  rows: number;
  /** 줄이 생긴 항목. */
  saved: ReadonlySet<string>;
  /** 사용자가 저장하지 않고 닫은 항목. */
  skipped: ReadonlySet<string>;
  /** 창을 열어 둔 채 멈췄거나 저장을 확인하지 못한 항목. */
  pending?: string;
}
const noRows: SectionMemory = { rows: 0, saved: new Set(), skipped: new Set() };

const pages = new WeakMap<
  Document,
  { url: string; sections: Map<string, SectionMemory> }
>();

function memoryOf(document: Document): Map<string, SectionMemory> {
  const known = pages.get(document);
  if (known?.url === document.URL) return known.sections;
  const sections = new Map<string, SectionMemory>();
  pages.set(document, { url: document.URL, sections });
  return sections;
}

/** 지금 줄 수로 지난 실행의 결과를 정한다. 확장이 만들지 않은 줄이 있으면 undefined. */
function reconciled(
  memory: SectionMemory,
  rows: number,
): SectionMemory | undefined {
  const { pending, saved, skipped } = memory;
  if (pending !== undefined && rows === memory.rows + 1)
    return { rows, saved: new Set([...saved, pending]), skipped };
  if (rows !== memory.rows) return undefined;
  return pending === undefined
    ? memory
    : { rows, saved, skipped: new Set([...skipped, pending]) };
}

interface PageSection {
  section: CareerlinkSection;
  title: string;
}

/** 화면 순서. 필수 자격은 추가 자격보다 먼저 넣어야 같은 자격이 두 번 들어가지 않는다. */
function pageSections(document: Document): PageSection[] {
  const found = [
    ...document.querySelectorAll<HTMLElement>('[id^="center-"][id$="_INFO"]'),
  ].flatMap((card): PageSection[] => {
    const section = careerlinkSection(card.id.replace("center-", ""));
    const title = card
      .querySelector('[class*="CardHeader-root"] p')
      ?.textContent?.trim();
    return section ? [{ section, title: title || section.code }] : [];
  });
  const indexOf = (code: string) =>
    found.findIndex(({ section }) => section.code === code);
  const required = indexOf(requiredCertificates);
  const additional = indexOf(additionalCertificates);
  if (additional >= 0 && additional < required)
    found.splice(additional, 0, ...found.splice(required, 1));
  return found;
}

const knownRows = (document: Document, section: CareerlinkSection) =>
  reconciled(
    memoryOf(document).get(section.code) ?? noRows,
    sectionRows(document, section).length,
  );

/** 필수 자격 줄에 이미 있는 자격은 추가 자격에 다시 넣지 않는다. */
function sectionEntries(
  document: Document,
  section: CareerlinkSection,
  profile: Profile,
): ProfileEntry[] {
  const entries = section.entries(profile);
  const required = careerlinkSection(requiredCertificates);
  if (section.code !== additionalCertificates || !required) return entries;
  const saved = knownRows(document, required)?.saved;
  // 페이지를 다시 열면 기억이 없어 줄 제목으로 본다. 제목에는 발급기관이 없으므로 같다고 본다.
  const titles = sectionRows(document, required).map(
    (row) => row.querySelector("h6")?.textContent ?? "",
  );
  return entries.filter(
    (entry) =>
      !saved?.has(entry.id) &&
      !titles.some((title) =>
        matchesCertificate(entry, `${title} | ${entry.values.issuer ?? ""}`),
      ),
  );
}

interface SectionState {
  /** 확장이 만들지 않은 줄이 있으면 없다. */
  memory: SectionMemory | undefined;
  remaining: ProfileEntry[];
  issues: EntryIssue[];
}

const issueFor = (
  { section, title }: PageSection,
  entry: ProfileEntry,
  reason: string,
): EntryIssue => ({
  section: title,
  entry: section.title(entry) || "이름 없는 항목",
  reason,
});

function sectionState(
  document: Document,
  page: PageSection,
  profile: Profile,
): SectionState {
  const { section, title } = page;
  const entries = sectionEntries(document, section, profile);
  const memory = knownRows(document, section);
  if (!memory)
    return {
      memory,
      remaining: [],
      issues: entries.length
        ? [{ section: title, reason: "이미 줄이 있어 추가하지 않았어요." }]
        : [],
    };
  return {
    memory,
    remaining: entries.filter(
      ({ id }) => !memory.saved.has(id) && !memory.skipped.has(id),
    ),
    issues: entries
      .filter(({ id }) => memory.skipped.has(id))
      .map((entry) =>
        issueFor(page, entry, "저장하지 않고 닫아 건너뛰었어요."),
      ),
  };
}

const openDialogIssue: EntryIssue = {
  section: "입력 창",
  reason: "열려 있는 창을 저장하거나 닫은 뒤 다시 눌러 주세요.",
};

/** 전문대학인지 대학교인지 모르는 항목은 어느 구역에도 넣지 않는다. */
function unknownSchools(document: Document, profile: Profile): EntryIssue[] {
  if (
    !sectionCard(document, "UNIV_INFO") &&
    !sectionCard(document, "COLLEGE_INFO")
  )
    return [];
  return profile.education
    .filter((entry) => entry.sectionId === "university" && !kindOfEntry(entry))
    .map((entry) => ({
      section: "학력",
      entry: entry.values.schoolName?.trim() || "이름 없는 항목",
      reason: "프로필에 학교 유형이 없어 넣지 않았어요.",
    }));
}

/** 승인 화면에 보일 구역별 줄 수. 화면은 읽기만 한다. */
export function planCareerlinkEntries(
  document: Document,
  profile: Profile,
): EntryPlan {
  if (openDialogs(document).length)
    return { sections: [], total: 0, issues: [openDialogIssue] };
  const states = pageSections(document).map((page) => ({
    ...page,
    ...sectionState(document, page, profile),
  }));
  const addable = states.filter(({ remaining }) => remaining.length > 0);
  return {
    sections: addable.map(({ section, title, remaining }) => ({
      title,
      // 필수 자격의 선택지는 입력 창을 열어야 보인다.
      ...(section.offered ? {} : { count: remaining.length }),
    })),
    total: addable
      .filter(({ section }) => !section.offered)
      .reduce((sum, { remaining }) => sum + remaining.length, 0),
    issues: [
      ...states.flatMap(({ issues }) => issues),
      ...unknownSchools(document, profile),
    ],
  };
}

const stopReasons = {
  "left-open": "빈 필수 칸을 채워 저장한 뒤 다시 자동 기입을 눌러 주세요.",
  unconfirmed: "저장을 확인하지 못했어요. 입력 창을 확인해 주세요.",
  interrupted: "입력 창을 끝까지 채우지 못했어요. 창을 확인해 주세요.",
  stopped: "중단해서 끝까지 넣지 못했어요.",
  "not-opened": "입력 창이 열리지 않았어요. 최대 개수를 확인해 주세요.",
} as const;
const notReached = "앞 항목에서 멈춰 넣지 않았어요.";

const outcomeEntry = (outcome: EntryOutcome) =>
  "entry" in outcome ? outcome.entry : undefined;

/** 구역 하나를 채운다. 저장되지 않은 항목에서 멈추고 남은 항목을 이유와 함께 돌려준다. */
async function fillSection(
  document: Document,
  page: PageSection,
  state: SectionState & { memory: SectionMemory },
  signal: AbortSignal,
  onSaved: () => void,
): Promise<{ saved: number; issues: EntryIssue[] }> {
  const { section } = page;
  const issues: EntryIssue[] = [];
  let { memory, remaining } = state;
  let saved = 0;
  const remember = (next: SectionMemory) => {
    memory = next;
    memoryOf(document).set(section.code, next);
  };
  remember(memory);
  while (remaining.length && !signal.aborted) {
    const outcome = await addEntry(document, section, remaining, signal);
    const entry = outcomeEntry(outcome);
    if (outcome.status === "saved") {
      remember({
        ...memory,
        rows: memory.rows + 1,
        saved: new Set([...memory.saved, outcome.entry.id]),
      });
      saved++;
      onSaved();
      remaining = remaining.filter(({ id }) => id !== outcome.entry.id);
      if (outcome.unfilled.length)
        issues.push(
          issueFor(
            page,
            outcome.entry,
            `저장했지만 못 채운 칸이 있어요: ${outcome.unfilled.join(", ")}`,
          ),
        );
      if (section.offered && !outcome.moreOffered) break;
      continue;
    }
    // 선택지에 없거나 최대 개수를 넘은 자격은 추가 자격 구역에서 넣는다.
    if (
      outcome.status === "no-choice" ||
      (section.offered && outcome.status === "not-opened")
    )
      break;
    const stopped = entry ?? remaining[0];
    if (entry) remember({ ...memory, pending: entry.id });
    issues.push({
      ...issueFor(page, stopped, stopReasons[outcome.status]),
      ...(outcome.status === "left-open" ? { missing: outcome.missing } : {}),
    });
    issues.push(
      ...remaining
        .filter(({ id }) => id !== stopped.id)
        .map((next) =>
          issueFor(
            page,
            next,
            outcome.status === "not-opened"
              ? stopReasons["not-opened"]
              : notReached,
          ),
        ),
    );
    break;
  }
  return { saved, issues };
}

/**
 * 줄이 0개이거나 확장이 만든 줄만 있는 구역에 프로필 항목을 하나씩 등록한다.
 * 입력 창이 열린 채 멈추면 뒤의 구역도 멈춘다.
 */
export async function fillCareerlinkEntries(
  document: Document,
  profile: Profile,
  signal: AbortSignal,
  onProgress: (done: number, section: string) => void,
): Promise<EntryReport> {
  if (openDialogs(document).length)
    return { saved: [], issues: [openDialogIssue] };
  const report: EntryReport = { saved: [], issues: [] };
  let done = 0;
  for (const page of pageSections(document)) {
    if (signal.aborted) break;
    const state = sectionState(document, page, profile);
    report.issues.push(...state.issues);
    if (!state.memory || !state.remaining.length) continue;
    if (openDialogs(document).length) {
      if (!page.section.offered)
        report.issues.push(
          ...state.remaining.map((entry) => issueFor(page, entry, notReached)),
        );
      continue;
    }
    onProgress(done, page.title);
    const { saved, issues } = await fillSection(
      document,
      page,
      { ...state, memory: state.memory },
      signal,
      () => onProgress(++done, page.title),
    );
    if (saved) report.saved.push({ section: page.title, count: saved });
    report.issues.push(...issues);
  }
  report.issues.push(...unknownSchools(document, profile));
  return report;
}
