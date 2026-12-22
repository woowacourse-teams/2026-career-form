import type { Profile, ProfileEntry } from "../../../profile/model";
import { kindOfEntry } from "../../profile/education-row-kind";
import type { EntryIssue, EntryPlan, EntryReport } from "../workflow";
import {
  addEntry,
  closeWithoutSaving,
  openDialogs,
  sectionRows,
  userClosesDialogs,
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
      .map((entry) => issueFor(page, entry, skippedReason)),
  };
}

const skippedReason = "저장하지 않고 닫아 건너뛰었어요.";
const openDialogIssue: EntryIssue = {
  section: "입력 창",
  reason: "열려 있는 창을 저장하거나 닫은 뒤 다시 눌러 주세요.",
};

/** 전문대학인지 대학교인지 모르는 항목은 어느 구역에도 넣지 않는다. */
function unknownSchools(document: Document, profile: Profile): EntryIssue[] {
  if (!document.querySelector("#center-UNIV_INFO, #center-COLLEGE_INFO"))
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

const reasons = {
  deferred: "빈 필수 칸이 있어 마지막에 열어요.",
  refused: "화면이 저장하지 않아 마지막에 열어요.",
  open: "열린 창에서 빈 필수 칸을 채워 저장해 주세요.",
  complete: "열린 창을 확인하고 저장해 주세요.",
  agency: "외부 기관 조회가 필요해 마지막에 열어요.",
  notice: "안내 창을 확인한 뒤 저장해 주세요.",
  skipped: skippedReason,
  changedRows: "줄 수가 달라져 넣지 않았어요.",
  unconfirmed: "저장을 확인하지 못했어요. 지원서의 줄을 확인해 주세요.",
  notReached: "앞 항목의 저장을 확인하지 못해 넣지 않았어요.",
  notOpened: "입력 창이 열리지 않았어요. 최대 개수를 확인해 주세요.",
} as const;

/** 나머지를 모두 저장한 뒤 다시 열 항목. */
interface Deferred {
  page: PageSection;
  entry: ProfileEntry;
  reason: string;
  missing?: string[];
  /** 화면이 정한 값이 프로필과 다른 칸. */
  differing?: string[];
  /** 아직 닫은 적이 없어, 필수 칸이 다 차면 확장이 저장해도 되는 항목. */
  saves: boolean;
}

interface Run {
  document: Document;
  signal: AbortSignal;
  saved: Map<string, number>;
  issues: EntryIssue[];
  deferred: Deferred[];
  onSaved(page: PageSection): void;
}

const deferredIssue = ({ page, entry, reason, missing }: Deferred) => ({
  ...issueFor(page, entry, reason),
  ...(missing?.length ? { missing } : {}),
});

/** `open`은 사용자가 지금 채우고 있는 항목이다. */
function reportOf(
  { saved, issues, deferred }: Run,
  open?: Deferred,
): EntryReport {
  return {
    saved: [...saved].map(([section, count]) => ({ section, count })),
    issues: [
      ...issues,
      ...[...(open ? [open] : []), ...deferred].map(deferredIssue),
    ],
    ...(open
      ? {
          waiting: {
            remaining: deferred.length + 1,
            ...(open.missing ? { missing: open.missing } : {}),
          },
        }
      : {}),
  };
}

function remember(
  { document }: Run,
  { section }: PageSection,
  memory: SectionMemory,
) {
  memoryOf(document).set(section.code, memory);
}

/** 창을 연 항목. 줄 수를 다시 보기 전에는 저장됐는지 모른다. */
const markPending = (run: Run, page: PageSection, entry: ProfileEntry) =>
  remember(run, page, {
    ...(memoryOf(run.document).get(page.section.code) ?? noRows),
    pending: entry.id,
  });

/** 닫힌 창의 줄 수를 기억에 옮긴다. 다르게 바뀐 줄이 있으면 undefined. */
function settle(run: Run, page: PageSection): SectionMemory | undefined {
  const memory = knownRows(run.document, page.section);
  if (memory) remember(run, page, memory);
  return memory;
}

function countSaved(run: Run, page: PageSection) {
  run.saved.set(page.title, (run.saved.get(page.title) ?? 0) + 1);
}

/** 사용자도 고칠 수 없는 칸이라 저장은 하고 다르다는 것만 알린다. */
function noteDiffering(
  run: Run,
  page: PageSection,
  entry: ProfileEntry,
  differing: readonly string[] = [],
) {
  if (differing.length)
    run.issues.push(
      issueFor(
        page,
        entry,
        `화면이 정한 값이 프로필과 달라요: ${differing.join(", ")}`,
      ),
    );
}

/** 열린 창을 사용자가 저장하거나 닫을 때까지 결과를 보여 주며 기다린다. */
async function* waitForUser(
  run: Run,
  open: Deferred,
): AsyncGenerator<EntryReport, void, void> {
  const { page, entry } = open;
  markPending(run, page, entry);
  yield reportOf(run, open);
  if (!(await userClosesDialogs(run.document, page.section, run.signal)))
    return;
  const memory = settle(run, page);
  if (memory?.saved.has(entry.id)) {
    countSaved(run, page);
    noteDiffering(run, page, entry, open.differing);
    return;
  }
  run.issues.push(
    deferredIssue({
      ...open,
      reason: memory ? reasons.skipped : reasons.changedRows,
    }),
  );
}

/** 저장을 눌렀지만 줄이 늘지 않은 항목. 화면이 거절한 것이 분명할 때만 뒤로 미룬다. */
async function resolveUnconfirmed(
  run: Run,
  page: PageSection,
  entry: ProfileEntry,
): Promise<"saved" | "deferred" | "unknown"> {
  const refused = openDialogs(run.document).length > 0;
  markPending(run, page, entry);
  const closed = await closeWithoutSaving(run.document, page.section);
  const before = memoryOf(run.document).get(page.section.code)!;
  const memory = knownRows(run.document, page.section);
  if (memory?.saved.has(entry.id)) {
    remember(run, page, memory);
    return "saved";
  }
  if (!refused || !closed || !memory) return "unknown";
  remember(run, page, { ...before, pending: undefined });
  return "deferred";
}

/** 구역 하나에서 저장할 수 있는 항목을 모두 저장하고, 막힌 항목은 닫아 뒤로 미룬다. */
async function* fillSection(
  run: Run,
  page: PageSection,
  entries: readonly ProfileEntry[],
): AsyncGenerator<EntryReport, void, void> {
  const { document, signal, issues, deferred } = run;
  const { section } = page;
  const asksAgency = (entry: ProfileEntry) =>
    section.asksAgency?.(entry) === true;
  deferred.push(
    ...entries
      .filter(asksAgency)
      .map((entry) => ({ page, entry, reason: reasons.agency, saves: true })),
  );
  let remaining = entries.filter((entry) => !asksAgency(entry));
  const giveUp = (reason: string) =>
    issues.push(...remaining.map((entry) => issueFor(page, entry, reason)));
  while (remaining.length && !signal.aborted) {
    const memory = settle(run, page);
    if (!memory) {
      giveUp(reasons.changedRows);
      return;
    }
    const outcome = await addEntry(document, section, remaining, signal);
    // 선택지에 없거나 최대 개수를 넘은 자격은 추가 자격 구역에서 넣는다.
    if (
      outcome.status === "no-choice" ||
      (section.offered && outcome.status === "not-opened")
    )
      return;
    if (outcome.status === "not-opened") {
      giveUp(reasons.notOpened);
      return;
    }
    const entry = outcome.entry ?? remaining[0];
    if (outcome.status === "stopped") {
      markPending(run, page, entry);
      return;
    }
    remaining = remaining.filter(({ id }) => id !== entry.id);
    if (outcome.status === "interrupted") {
      yield* waitForUser(run, {
        page,
        entry,
        reason: reasons.notice,
        saves: false,
      });
      continue;
    }
    if (outcome.status === "left-open") {
      const { missing, differing } = outcome;
      const blocked = { page, entry, missing, differing, saves: false };
      if (await closeWithoutSaving(document, section))
        deferred.push({ ...blocked, reason: reasons.deferred });
      else yield* waitForUser(run, { ...blocked, reason: reasons.open });
      continue;
    }
    if (outcome.status === "unconfirmed") {
      const result = await resolveUnconfirmed(run, page, entry);
      if (result === "unknown") {
        issues.push(issueFor(page, entry, reasons.unconfirmed));
        giveUp(reasons.notReached);
        return;
      }
      if (result === "saved") run.onSaved(page);
      else
        deferred.push({ page, entry, reason: reasons.refused, saves: false });
      continue;
    }
    recordSaved(run, page, memory, outcome);
    if (section.offered && !outcome.moreOffered) return;
  }
}

function recordSaved(
  run: Run,
  page: PageSection,
  memory: SectionMemory,
  {
    entry,
    unfilled,
    differing,
  }: { entry: ProfileEntry; unfilled: string[]; differing: string[] },
) {
  remember(run, page, {
    ...memory,
    rows: memory.rows + 1,
    saved: new Set([...memory.saved, entry.id]),
  });
  run.onSaved(page);
  if (unfilled.length)
    run.issues.push(
      issueFor(
        page,
        entry,
        `저장했지만 못 채운 칸이 있어요: ${unfilled.join(", ")}`,
      ),
    );
  noteDiffering(run, page, entry, differing);
}

/** 미룬 항목을 하나씩 다시 열어 아는 칸을 채워 둔다. 닫힌 적이 있는 항목은 저장하지 않는다. */
async function* openDeferred(
  run: Run,
): AsyncGenerator<EntryReport, void, void> {
  const { document, signal, issues, deferred } = run;
  while (deferred.length && !signal.aborted) {
    const item = deferred.shift()!;
    const { page, entry, saves } = item;
    const memory = settle(run, page);
    if (!memory) {
      issues.push(deferredIssue({ ...item, reason: reasons.changedRows }));
      continue;
    }
    const outcome = await addEntry(
      document,
      page.section,
      [entry],
      signal,
      saves,
    );
    switch (outcome.status) {
      case "saved":
        recordSaved(run, page, memory, outcome);
        break;
      case "stopped":
        markPending(run, page, entry);
        return;
      case "not-opened":
      case "no-choice":
        issues.push(deferredIssue({ ...item, reason: reasons.notOpened }));
        break;
      case "interrupted":
        yield* waitForUser(run, {
          ...item,
          reason: reasons.notice,
          missing: undefined,
        });
        break;
      case "left-open":
        yield* waitForUser(run, {
          ...item,
          reason: outcome.missing.length ? reasons.open : reasons.complete,
          missing: outcome.missing,
          differing: outcome.differing,
        });
        break;
      case "unconfirmed":
        yield* waitForUser(run, { ...item, reason: reasons.complete });
    }
  }
}

/**
 * 줄이 0개이거나 확장이 만든 줄만 있는 구역에 프로필 항목을 하나씩 등록한다. 저장할 수 있는
 * 항목을 모두 저장한 뒤 막힌 항목을 하나씩 열고, 사용자가 창을 닫으면 다음 항목을 연다.
 */
export async function* fillCareerlinkEntries(
  document: Document,
  profile: Profile,
  signal: AbortSignal,
  onProgress: (done: number, section: string) => void,
): AsyncGenerator<EntryReport, void, void> {
  if (openDialogs(document).length) {
    yield { saved: [], issues: [openDialogIssue] };
    return;
  }
  let done = 0;
  const run: Run = {
    document,
    signal,
    saved: new Map(),
    issues: [],
    deferred: [],
    onSaved: (page) => {
      countSaved(run, page);
      onProgress(++done, page.title);
    },
  };
  for (const page of pageSections(document)) {
    if (signal.aborted) break;
    const state = sectionState(document, page, profile);
    run.issues.push(...state.issues);
    if (!state.memory) continue;
    // 막힌 필수 자격을 추가 자격에 또 넣으면 같은 자격이 두 줄이 된다.
    const entries = state.remaining.filter(
      ({ id }) => !run.deferred.some(({ entry }) => entry.id === id),
    );
    if (!entries.length) continue;
    onProgress(done, page.title);
    yield* fillSection(run, page, entries);
  }
  run.issues.push(...unknownSchools(document, profile));
  yield* openDeferred(run);
  yield reportOf(run);
}
