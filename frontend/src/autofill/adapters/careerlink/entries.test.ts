import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import type { EntryReport } from "../workflow";
import {
  activityShapes,
  entries,
  mountApplication,
  pageShapes,
  profileOf,
  type PageShape,
} from "./application.test-fixtures";
import { fillCareerlinkEntries, planCareerlinkEntries } from "./entries";

beforeEach(() => void vi.useFakeTimers());
afterEach(() => {
  vi.useRealTimers();
  resetHplacePage();
});

let reports: AsyncGenerator<EntryReport, void, void>;

/** 끝나거나 사용자를 기다릴 때까지 넘기고 마지막 결과를 돌려준다. */
async function untilWaiting(): Promise<EntryReport> {
  let last: EntryReport | undefined;
  while (!last?.waiting) {
    let done = false;
    const next = reports.next();
    void next.finally(() => (done = true));
    while (!done) await vi.advanceTimersByTimeAsync(25);
    const { value } = await next;
    if (!value) break;
    last = value;
  }
  return last!;
}

function run(
  profile: Profile,
  onProgress: (done: number, section: string) => void = () => undefined,
  controller = new AbortController(),
): Promise<EntryReport> {
  reports = fillCareerlinkEntries(
    document,
    profile,
    controller.signal,
    onProgress,
  );
  return untilWaiting();
}

const { HISC_INFO, LANG_EXAM_INFO, LIMIT_LCNS_1_INFO, LCNS_INFO, CARR_INFO } =
  pageShapes.datesFirst;
const certificates = (...names: string[]) =>
  profileOf({
    certifications: names.map((name) => entries.certificate({ name })),
  });
const names = (rows: Record<string, string>[], key: string) =>
  rows.map((row) => row[key]);
const incomplete = () => entries.career({ department: "" });
const nextCareer = () => entries.career({ companyName: "다음회사" });

describe("구역별 줄 등록", () => {
  it("adds one row per entry, in order, with one save each", async () => {
    const page = mountApplication({ LCNS_INFO });

    const report = await run(certificates("합성기사", "모의기사"));

    expect(names(page.rows("LCNS_INFO"), "certificate")).toEqual([
      "합성기사",
      "모의기사",
    ]);
    expect(page.counts).toEqual({ add: 2, save: 2, close: 0 });
    expect(report).toEqual({
      saved: [{ section: "추가 자격사항", count: 2 }],
      issues: [],
    });
    expect(page.forbiddenClicks()).toBe(0);
  });

  it("fills the sections the page has and skips the ones it does not", async () => {
    const page = mountApplication({ LCNS_INFO, HISC_INFO });

    const report = await run(
      profileOf({
        education: [entries.highSchool()],
        languages: [entries.language()],
        certifications: [entries.certificate()],
      }),
    );

    expect(page.rows("LCNS_INFO")).toHaveLength(1);
    expect(page.rows("HISC_INFO")).toHaveLength(1);
    expect(report.issues).toEqual([]);
  });

  it("adds nothing to a section that already has rows", async () => {
    const page = mountApplication({ LCNS_INFO });
    page.userAddsRow("LCNS_INFO", { certificate: "직접 넣은 자격" });

    const report = await run(certificates("합성기사"));

    expect(page.counts.add).toBe(0);
    expect(report.issues).toEqual([
      {
        section: "추가 자격사항",
        reason: "이미 줄이 있어 추가하지 않았어요.",
      },
    ]);
  });

  it("defers an entry the page refused and never saves it again", async () => {
    const page = mountApplication(
      { LCNS_INFO, HISC_INFO },
      { failSave: "LCNS_INFO" },
    );
    const report = await run({
      ...certificates("합성기사"),
      education: [entries.highSchool()],
    });

    expect(page.rows("HISC_INFO")).toHaveLength(1);
    expect(page.dialog()).not.toBeNull();
    expect(page.counts).toEqual({ add: 3, save: 2, close: 1 });
    expect(report.waiting).toEqual({ remaining: 1, missing: [] });
  });

  it("reports entries beyond the maximum", async () => {
    const page = mountApplication({ LCNS_INFO: { ...LCNS_INFO, max: 1 } });
    const report = await run(certificates("합성기사", "모의기사"));

    expect(page.rows("LCNS_INFO")).toHaveLength(1);
    expect(report.issues).toEqual([
      {
        section: "추가 자격사항",
        entry: "모의기사",
        reason: "입력 창이 열리지 않았어요. 최대 개수를 확인해 주세요.",
      },
    ]);
  });

  it("does not open the next dialog once the run is stopped", async () => {
    const page = mountApplication({ LCNS_INFO });
    const controller = new AbortController();
    await run(
      certificates("합성기사", "모의기사"),
      (done) => {
        if (done === 1) controller.abort();
      },
      controller,
    );

    expect(page.counts).toEqual({ add: 1, save: 1, close: 0 });
  });

  it("reports a university entry whose kind is unknown", async () => {
    mountApplication({ UNIV_INFO: pageShapes.datesFirst.UNIV_INFO });
    const report = await run(
      profileOf({
        education: [entries.university({ schoolType: "", degreeLevel: "" })],
      }),
    );

    expect(report.issues).toEqual([
      {
        section: "학력",
        entry: "합성대학교",
        reason: "프로필에 학교 유형이 없어 넣지 않았어요.",
      },
    ]);
  });
});

describe("필수 자격과 추가 자격", () => {
  const profile = () => certificates("합성기사", "합성안전기사");

  it.each([
    ["the required section comes first", { LIMIT_LCNS_1_INFO, LCNS_INFO }],
    ["the additional section comes first", { LCNS_INFO, LIMIT_LCNS_1_INFO }],
  ] as [string, PageShape][])(
    "registers each certificate once when %s",
    async (_case, shape) => {
      const page = mountApplication(shape);
      const report = await run(profile());

      expect(
        names(page.rows("LIMIT_LCNS_1_INFO"), "requiredCertificate"),
      ).toEqual(["합성안전기사"]);
      expect(names(page.rows("LCNS_INFO"), "certificate")).toEqual([
        "합성기사",
      ]);
      expect(page.counts).toEqual({ add: 2, save: 2, close: 0 });
      expect(report.issues).toEqual([]);
    },
  );

  const bracketed = "가상개발자(가상자격)";

  const spellings = [
    "가상 개발자",
    "가상자격(가상개발자)",
    "가상개발자(가상자격)",
  ];

  it.each(spellings)(
    "does not add %s again after the required section saved it",
    async (name) => {
      const page = mountApplication(
        { LIMIT_LCNS_1_INFO, LCNS_INFO },
        { requiredCertificate: `${bracketed} | 가상공단` },
      );
      await run(certificates(name));

      expect(page.rows("LIMIT_LCNS_1_INFO")).toHaveLength(1);
      expect(page.rows("LCNS_INFO")).toHaveLength(0);
      expect(page.counts.add).toBe(1);
    },
  );

  it.each(spellings)("recognizes %s on a page opened again", async (name) => {
    const page = mountApplication({ LIMIT_LCNS_1_INFO, LCNS_INFO });
    page.userAddsRow("LIMIT_LCNS_1_INFO", { requiredCertificate: bracketed });
    await run(certificates(name));

    expect(page.rows("LCNS_INFO")).toHaveLength(0);
  });

  it("leaves the required section empty when nothing matches", async () => {
    const page = mountApplication({ LIMIT_LCNS_1_INFO, LCNS_INFO });
    const report = await run(certificates("합성기사"));

    expect(page.rows("LIMIT_LCNS_1_INFO")).toHaveLength(0);
    expect(page.rows("LCNS_INFO")).toHaveLength(1);
    expect(page.counts).toEqual({ add: 2, save: 1, close: 1 });
    expect(report.issues).toEqual([]);
  });
});

describe("막힌 항목", () => {
  const unnamed = () => entries.certificate({ issuer: "" });
  const profile = () => ({
    ...profileOf({ careers: [incomplete(), nextCareer()] }),
    certifications: [unnamed(), entries.certificate({ name: "모의기사" })],
  });
  const start = async () => {
    const page = mountApplication({ LCNS_INFO, CARR_INFO });
    return { page, report: await run(profile()) };
  };
  const skippedReason = "저장하지 않고 닫아 건너뛰었어요.";

  it("saves every other entry before it opens the first blocked one", async () => {
    const { page, report } = await start();

    expect(names(page.rows("LCNS_INFO"), "certificate")).toEqual(["모의기사"]);
    expect(names(page.rows("CARR_INFO"), "company")).toEqual(["다음회사"]);
    expect(page.dialog()).toHaveTextContent("자격증명");
    expect(page.counts).toEqual({ add: 5, save: 2, close: 2 });
    expect(report).toEqual({
      saved: [
        { section: "추가 자격사항", count: 1 },
        { section: "경력사항", count: 1 },
      ],
      issues: [
        {
          section: "추가 자격사항",
          entry: "합성기사",
          reason: "열린 창에서 빈 필수 칸을 채워 저장해 주세요.",
          missing: ["자격증명", "발행처"],
        },
        {
          section: "경력사항",
          entry: "모의회사",
          reason: "빈 필수 칸이 있어 마지막에 열어요.",
          missing: ["근무부서"],
        },
      ],
      waiting: { remaining: 2, missing: ["자격증명", "발행처"] },
    });
    expect(page.forbiddenClicks()).toBe(0);
  });

  it("opens the next blocked entry once the user saved, without another press", async () => {
    const { page } = await start();
    page.userFills("certificate", "합성기사");
    page.userFills("issuer", "가상공단");
    page.userSaves();
    const second = await untilWaiting();

    expect(page.dialog()).toHaveTextContent("근무부서");
    expect(second.waiting).toEqual({ remaining: 1, missing: ["근무부서"] });
    page.userFills("department", "직접");
    page.userSaves();
    const last = await untilWaiting();

    expect(last).toEqual({
      saved: [
        { section: "추가 자격사항", count: 2 },
        { section: "경력사항", count: 2 },
      ],
      issues: [],
    });
    expect(page.rows("LCNS_INFO")).toHaveLength(2);
    expect(page.rows("CARR_INFO")).toHaveLength(2);
    expect(page.counts.add).toBe(6);
  });

  it("skips an entry the user closed and still opens the next one", async () => {
    const { page } = await start();
    page.userCloses();
    const second = await untilWaiting();

    expect(page.dialog()).toHaveTextContent("근무부서");
    expect(second.issues).toContainEqual({
      section: "추가 자격사항",
      entry: "합성기사",
      reason: skippedReason,
      missing: ["자격증명", "발행처"],
    });
    page.userCloses();
    const last = await untilWaiting();

    expect(last.waiting).toBeUndefined();
    expect(last.issues.map(({ reason }) => reason)).toEqual([
      skippedReason,
      skippedReason,
    ]);
  });

  it("adds nothing twice when the user starts again", async () => {
    const page = mountApplication({ CARR_INFO });
    const careers = profileOf({ careers: [incomplete(), nextCareer()] });
    await run(careers);
    page.userFills("department", "직접");
    page.userSaves();
    await untilWaiting();
    const report = await run(careers);

    expect(names(page.rows("CARR_INFO"), "company")).toEqual([
      "다음회사",
      "모의회사",
    ]);
    expect(page.counts.add).toBe(3);
    expect(report.issues).toEqual([]);
  });

  it("opens no dialog after the run was stopped, and a new run knows the saved row", async () => {
    const page = mountApplication({ LCNS_INFO, CARR_INFO });
    const controller = new AbortController();
    const stored = profile();
    await run(stored, undefined, controller);
    controller.abort();
    page.userFills("certificate", "합성기사");
    page.userFills("issuer", "가상공단");
    page.userSaves();
    await untilWaiting();
    expect(page.counts.add).toBe(5);

    await run(stored);
    expect(page.rows("LCNS_INFO")).toHaveLength(2);
    expect(page.dialog()).toHaveTextContent("근무부서");
  });

  it("presses nothing while a dialog is still open", async () => {
    const { page } = await start();
    const before = { ...page.counts };
    const report = await run(profile());

    expect(page.counts).toEqual(before);
    expect(report.issues).toEqual([
      {
        section: "입력 창",
        reason: "열려 있는 창을 저장하거나 닫은 뒤 다시 눌러 주세요.",
      },
    ]);
  });

  it("opens nothing more in a section whose rows changed in another way", async () => {
    const page = mountApplication({ CARR_INFO });
    await run(profileOf({ careers: [incomplete(), incomplete()] }));
    page.userFills("department", "직접");
    page.userSaves();
    page.userAddsRow("CARR_INFO", { company: "직접 넣은 회사" });
    const report = await untilWaiting();

    expect(page.counts.add).toBe(3);
    expect(report.issues.map(({ reason }) => reason)).toEqual([
      "줄 수가 달라져 넣지 않았어요.",
      "줄 수가 달라져 넣지 않았어요.",
    ]);
  });

  it("does not add a blocked required certificate to the additional section", async () => {
    const page = mountApplication({ LIMIT_LCNS_1_INFO, LCNS_INFO });
    const report = await run(
      profileOf({
        certifications: [
          entries.certificate({ name: "합성안전기사", acquisitionDate: "" }),
          entries.certificate(),
        ],
      }),
    );

    expect(names(page.rows("LCNS_INFO"), "certificate")).toEqual(["합성기사"]);
    expect(report.waiting).toEqual({ remaining: 1, missing: ["취득일자"] });
  });
});

describe("경험·활동과 외국어 활용", () => {
  const { EXPC_INFO, LANG_USE_INFO } = activityShapes;

  it("fills each project and leaves the kind of activity to the user", async () => {
    const page = mountApplication({ EXPC_INFO });
    const report = await run(
      profileOf({
        projects: [entries.project(), entries.project({ organization: "" })],
      }),
    );
    expect(report.waiting).toEqual({ remaining: 2, missing: ["활동구분"] });

    page.userFills("activityKind", "기타");
    page.userSaves();
    await untilWaiting();
    page.userFills("activityKind", "기타");
    page.userSaves();
    await untilWaiting();

    const common = {
      activityKind: "기타",
      activityRole: "합성 역할",
      start: "2022/03/02",
      end: "2022/08/31",
    };
    expect(page.rows("EXPC_INFO")).toEqual([
      {
        ...common,
        activityTitle: "합성기관",
        activityDetails: "합성 프로젝트\n합성 활동",
      },
      {
        ...common,
        activityTitle: "합성 프로젝트",
        activityDetails: "합성 활동",
      },
    ]);
  });

  it.each([
    ["4", ["작문수준", "독해수준"]],
    ["상", ["회화수준", "작문수준", "독해수준"]],
    ["6", ["회화수준", "작문수준", "독해수준"]],
  ])(
    "reads the speaking level %s only as one to five stars",
    async (level, missing) => {
      const page = mountApplication({ LANG_USE_INFO });
      const report = await run(
        profileOf({
          languages: [entries.languageSkill({ conversationalLevel: level })],
        }),
      );

      expect(report.waiting).toEqual({ remaining: 1, missing });
      expect(
        page.dialog()!.querySelector<HTMLInputElement>("input:checked")?.value,
      ).toBe(level === "4" ? "4" : undefined);
    },
  );
});

describe("화면이 정한 값", () => {
  const { UNIV_INFO } = pageShapes.datesFirst;
  const university = (values: Record<string, string>) =>
    profileOf({
      education: [entries.university({ schoolName: "잠금대학교", ...values })],
    });
  const differs = (labels: string) => ({
    section: "대학교",
    entry: "잠금대학교",
    reason: `화면이 정한 값이 프로필과 달라요: ${labels}`,
  });

  it("saves the entry and names the values the page chose differently", async () => {
    const page = mountApplication({ UNIV_INFO });
    const report = await run(
      university({ schoolRegion: "region:gyeonggi", gpaScale: "4.50" }),
    );

    expect(page.rows("UNIV_INFO")[0]).toMatchObject({
      region: "서울",
      scale: "4.3",
    });
    expect(report).toEqual({
      saved: [{ section: "대학교", count: 1 }],
      issues: [differs("학교소재지, 기준 학점")],
    });
  });

  it("does not report the same value in another spelling", async () => {
    mountApplication({ UNIV_INFO });
    const report = await run(
      university({ schoolRegion: "서울특별시", gpaScale: "4.30" }),
    );

    expect(report.issues).toEqual([]);
  });

  it("reports them for a blocked entry once the user saved it", async () => {
    const page = mountApplication({ UNIV_INFO });
    await run(
      university({
        schoolRegion: "region:seoul",
        gpaScale: "4.50",
        completionStatus: "",
      }),
    );
    page.userFills("completion", "졸업");
    page.userSaves();

    expect((await untilWaiting()).issues).toEqual([differs("기준 학점")]);
  });
});

describe("시험 안내 창", () => {
  const exams = () =>
    profileOf({
      languages: [
        entries.language({ testName: "토익", grade: "900" }),
        entries.language(),
      ],
    });
  const noticeButton = () => document.querySelector<HTMLElement>(".notice");
  const closeNotice = () =>
    noticeButton()!.closest('[role="dialog"]')!.remove();

  it("opens an exam that asks an agency last and leaves its notice to the user", async () => {
    const page = mountApplication(
      { LANG_EXAM_INFO, HISC_INFO },
      { noticeExam: "TOEIC" },
    );
    let pressed = 0;
    document.addEventListener("click", (event) => {
      if ((event.target as Element).closest(".notice")) pressed++;
    });
    const report = await run({
      ...exams(),
      education: [entries.highSchool()],
    });

    expect(names(page.rows("LANG_EXAM_INFO"), "exam")).toEqual(["OPIc"]);
    expect(page.rows("HISC_INFO")).toHaveLength(1);
    expect(noticeButton()).not.toBeNull();
    expect(pressed).toBe(0);
    expect(report.waiting).toEqual({ remaining: 1 });
    expect(report.issues).toEqual([
      {
        section: "어학능력",
        entry: "토익",
        reason: "안내 창을 확인한 뒤 저장해 주세요.",
      },
    ]);
  });

  it("saves such an exam itself when the page shows no notice", async () => {
    const page = mountApplication({ LANG_EXAM_INFO });
    const report = await run(exams());

    expect(names(page.rows("LANG_EXAM_INFO"), "exam")).toEqual([
      "OPIc",
      "TOEIC",
    ]);
    expect(report.issues).toEqual([]);
  });

  it("goes on with the rest after the user finished an unexpected notice", async () => {
    const page = mountApplication(
      { LANG_EXAM_INFO, HISC_INFO },
      { noticeExam: "OPIc" },
    );
    const report = await run({
      ...profileOf({ languages: [entries.language()] }),
      education: [entries.highSchool()],
    });
    expect(report.waiting).toEqual({ remaining: 1 });
    expect(page.rows("HISC_INFO")).toHaveLength(0);

    closeNotice();
    page.userCloses();
    const last = await untilWaiting();

    expect(page.rows("HISC_INFO")).toHaveLength(1);
    expect(last.issues).toEqual([
      { section: "어학능력", entry: "오픽", reason: skippedReason() },
    ]);
  });
  const skippedReason = () => "저장하지 않고 닫아 건너뛰었어요.";
});

describe("승인할 줄 수", () => {
  it("counts the rows per section in page order", () => {
    const page = mountApplication({
      HISC_INFO,
      LANG_EXAM_INFO,
      LIMIT_LCNS_1_INFO,
      LCNS_INFO,
      CARR_INFO,
    });
    page.userAddsRow("HISC_INFO", { school: "직접 넣은 학교" });

    expect(
      planCareerlinkEntries(
        document,
        profileOf({
          education: [entries.highSchool()],
          certifications: [entries.certificate(), entries.certificate()],
          careers: [entries.career()],
        }),
      ),
    ).toEqual({
      sections: [
        { title: "필수 자격사항" },
        { title: "추가 자격사항", count: 2 },
        { title: "경력사항", count: 1 },
      ],
      total: 3,
      issues: [
        {
          section: "고등학교",
          reason: "이미 줄이 있어 추가하지 않았어요.",
        },
      ],
    });
    expect(page.counts.add).toBe(0);
  });
});
