import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import type { EntryReport } from "../workflow";
import {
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

async function run(
  profile: Profile,
  onProgress: (done: number, section: string) => void = () => undefined,
  controller = new AbortController(),
): Promise<EntryReport> {
  let done = false;
  const running = fillCareerlinkEntries(
    document,
    profile,
    controller.signal,
    onProgress,
  );
  void running.finally(() => (done = true));
  while (!done) await vi.advanceTimersByTimeAsync(25);
  return running;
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

  it("stops only the section whose save was not confirmed", async () => {
    const page = mountApplication(
      { LCNS_INFO, HISC_INFO },
      { failSave: "LCNS_INFO" },
    );
    const report = await run(certificates("합성기사", "모의기사"));

    expect(page.counts.save).toBe(1);
    expect(report.issues).toEqual([
      {
        section: "추가 자격사항",
        entry: "합성기사",
        reason: "저장을 확인하지 못했어요. 입력 창을 확인해 주세요.",
      },
      {
        section: "추가 자격사항",
        entry: "모의기사",
        reason: "앞 항목에서 멈춰 넣지 않았어요.",
      },
    ]);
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

  it("does not add a certificate again that the required section spells differently", async () => {
    const page = mountApplication(
      { LIMIT_LCNS_1_INFO, LCNS_INFO },
      { requiredCertificate: `${bracketed} | 가상공단` },
    );
    await run(certificates("가상 개발자"));

    expect(page.rows("LIMIT_LCNS_1_INFO")).toHaveLength(1);
    expect(page.rows("LCNS_INFO")).toHaveLength(0);
    expect(page.counts.add).toBe(1);
  });

  it("recognizes that certificate on a page opened again", async () => {
    const page = mountApplication({ LIMIT_LCNS_1_INFO, LCNS_INFO });
    page.userAddsRow("LIMIT_LCNS_1_INFO", { requiredCertificate: bracketed });
    await run(certificates("가상 개발자"));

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

describe("이어서 채우기", () => {
  const profile = () => profileOf({ careers: [incomplete(), nextCareer()] });

  it("leaves the dialog open, names the empty required field and what is left", async () => {
    const page = mountApplication({ CARR_INFO, LCNS_INFO });
    const report = await run({
      ...profile(),
      certifications: [entries.certificate()],
    });

    expect(page.counts).toEqual({ add: 1, save: 0, close: 0 });
    expect(report.issues).toEqual([
      {
        section: "경력사항",
        entry: "모의회사",
        reason: "빈 필수 칸을 채워 저장한 뒤 다시 자동 기입을 눌러 주세요.",
        missing: ["근무부서"],
      },
      {
        section: "경력사항",
        entry: "다음회사",
        reason: "앞 항목에서 멈춰 넣지 않았어요.",
      },
      {
        section: "추가 자격사항",
        entry: "합성기사",
        reason: "앞 항목에서 멈춰 넣지 않았어요.",
      },
    ]);
  });

  it("continues with the next entry after the user saved the open dialog", async () => {
    const page = mountApplication({ CARR_INFO });
    const careers = profile();
    await run(careers);
    page.userFills("department", "직접");
    page.userSaves();

    const report = await run(careers);

    expect(names(page.rows("CARR_INFO"), "company")).toEqual([
      "모의회사",
      "다음회사",
    ]);
    expect(page.counts.add).toBe(2);
    expect(report.issues).toEqual([]);
    await run(careers);
    expect(page.counts.add).toBe(2);
  });

  it("skips only the entry whose dialog the user closed without saving", async () => {
    const page = mountApplication({ CARR_INFO });
    const careers = profile();
    await run(careers);
    page.userCloses();

    const report = await run(careers);

    expect(names(page.rows("CARR_INFO"), "company")).toEqual(["다음회사"]);
    expect(report.issues).toEqual([
      {
        section: "경력사항",
        entry: "모의회사",
        reason: "저장하지 않고 닫아 건너뛰었어요.",
      },
    ]);
  });

  it("presses nothing while the dialog it left is still open", async () => {
    const page = mountApplication({ CARR_INFO });
    const careers = profile();
    await run(careers);

    const report = await run(careers);

    expect(page.counts).toEqual({ add: 1, save: 0, close: 0 });
    expect(report.issues).toEqual([
      {
        section: "입력 창",
        reason: "열려 있는 창을 저장하거나 닫은 뒤 다시 눌러 주세요.",
      },
    ]);
  });

  it("stops a section whose rows changed in another way", async () => {
    const page = mountApplication({ CARR_INFO });
    const careers = profile();
    await run(careers);
    page.userFills("department", "직접");
    page.userSaves();
    page.userAddsRow("CARR_INFO", { company: "직접 넣은 회사" });

    await run(careers);

    expect(page.counts.add).toBe(1);
  });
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
