import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { CATALOG_VERSION } from "../../../profile/catalog";
import type { ProfileEntry } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  entries,
  lists,
  mountApplication,
  pageShapes,
  profileOf,
  type CareerlinkPage,
  type PageOptions,
  type PageShape,
} from "./application.test-fixtures";
import { addEntry } from "./entry-dialog";
import { careerlinkSection, matchesCertificate } from "./sections";

beforeEach(() => void vi.useFakeTimers());
afterEach(() => {
  vi.useRealTimers();
  resetHplacePage();
});

/** 화면과 확장의 대기를 가짜 시계로 넘기며 결과를 기다린다. */
async function finish<T>(running: Promise<T>): Promise<T> {
  let done = false;
  void running.finally(() => (done = true));
  while (!done) await vi.advanceTimersByTimeAsync(25);
  return running;
}

const add = (
  code: string,
  candidates: ProfileEntry[],
  controller = new AbortController(),
) =>
  finish(
    addEntry(document, careerlinkSection(code)!, candidates, controller.signal),
  );

const only = (code: keyof typeof pageShapes.datesFirst): PageShape => ({
  [code]: pageShapes.datesFirst[code],
});
const mount = (
  code: keyof typeof pageShapes.datesFirst,
  options?: PageOptions,
): CareerlinkPage => mountApplication(only(code), options);

const school = {
  origin: "국내",
  attendance: "주간",
};
const expected: Record<string, [ProfileEntry, Record<string, string>]> = {
  HISC_INFO: [
    entries.highSchool(),
    {
      school: "가상고등학교",
      region: "서울",
      completion: "졸업",
      start: "2012/03/02",
      end: "2015/02/10",
    },
  ],
  COLLEGE_INFO: [
    entries.college(),
    {
      ...school,
      school: "가상전문대학",
      region: "부산",
      major: "기계과",
      line: "공학계열",
      second: "해당없음",
      transfer: "신규입학",
      completion: "졸업",
      scale: "4.3",
      gpa: "3.9",
      start: "2015/03/02",
      end: "2017/02/10",
    },
  ],
  UNIV_INFO: [
    entries.university(),
    {
      ...school,
      school: "합성대학교",
      region: "경기",
      major: "컴퓨터공학과",
      line: "공학계열",
      second: "복수전공",
      secondName: "국어국문학과",
      transfer: "신규입학",
      completion: "졸업예정",
      scale: "4.5",
      gpa: "4.12",
      start: "2017/03/02",
      end: "2021/02/26",
    },
  ],
  GRDSCL_INFO: [
    entries.graduateSchool(),
    {
      origin: "국내",
      attendance: "야간",
      school: "합성대학원",
      region: "서울",
      degree: "석사",
      major: "컴퓨터공학과",
      line: "공학계열",
      completion: "수료",
      scale: "4.5",
      gpa: "4.3",
      start: "2021/03/02",
      end: "2023/02/24",
    },
  ],
  LANG_EXAM_INFO: [
    entries.language(),
    {
      language: "영어",
      exam: "OPIc",
      level: "Intermediate High",
      acquired: "2024/05/01",
      examNo: "FAKE-1",
    },
  ],
  LCNS_INFO: [
    entries.certificate(),
    {
      certificate: "합성기사",
      issuer: "가상공단",
      acquired: "2023/06/01",
      certificateNo: "FAKE-2",
    },
  ],
  CARR_INFO: [
    entries.career(),
    {
      company: "모의회사",
      hire: "계약직",
      status: "퇴사",
      start: "2023/03/02",
      end: "2024/02/28",
      department: "가상부서",
      position: "사원",
      tasks: "합성 업무",
      reason: "계약 종료",
    },
  ],
};
const cases = Object.entries(pageShapes).flatMap(([shape, sections]) =>
  Object.keys(sections)
    .filter((code) => code in expected)
    .map((code) => [shape, code] as const),
);

describe("회사마다 다른 입력 창", () => {
  it.each(cases)("fills the same entry on %s %s", async (shape, code) => {
    const sections: PageShape = pageShapes[shape as keyof typeof pageShapes];
    const page = mountApplication(sections);
    const [entry, values] = expected[code];
    const asksSalary = sections[code].fields.some(([key]) => key === "salary");

    const outcome = await add(code, [entry]);
    if (asksSalary) {
      expect(outcome).toMatchObject({ status: "left-open", missing: ["연봉"] });
      expect(page.counts.save).toBe(0);
      page.userFills("salary", "3000");
      page.userSaves();
    } else expect(outcome).toMatchObject({ status: "saved", unfilled: [] });

    const shown = sections[code].fields.map(([key]) => key);
    expect(page.rows(code)).toHaveLength(1);
    expect(page.rows(code)[0]).toMatchObject(
      Object.fromEntries(
        Object.entries(values).filter(([key]) =>
          shown.some((field) => field === key),
        ),
      ),
    );
    expect(page.forbiddenClicks()).toBe(0);
  });
});

describe("전공계열", () => {
  // 국어국문학과는 화면이 계열을 채우지 않는 전공이다.
  const inField = (majorField: string) =>
    entries.university({ majorName: "국어국문학과", majorField });
  const mountWithField = () =>
    mountApplication({ UNIV_INFO: pageShapes.schoolFirst.UNIV_INFO });

  it("picks the page's 의학계열 for 의약학계열", async () => {
    const page = mountWithField();
    expect(await add("UNIV_INFO", [inField("의약학계열")])).toMatchObject({
      status: "saved",
      unfilled: [],
    });
    expect(page.rows("UNIV_INFO")[0].line).toBe("의학계열");
  });

  it("names the field when the page has no option of the same meaning", async () => {
    const page = mountWithField();
    expect(
      await add("UNIV_INFO", [inField("농수해양/생명자원계열")]),
    ).toMatchObject({ status: "left-open", missing: ["전공계열"] });
    expect(page.counts.save).toBe(0);
  });
});

describe("저장 전 필수 검사", () => {
  it("leaves the dialog open with what it knows and names the empty required fields", async () => {
    const page = mount("CARR_INFO");

    const outcome = await add("CARR_INFO", [
      entries.career({ department: "", position: "" }),
    ]);

    expect(outcome).toMatchObject({
      status: "left-open",
      missing: ["근무부서", "직책(직급)"],
    });
    expect(page.counts).toEqual({ add: 1, save: 0, close: 0 });
    expect(page.dialog()).not.toBeNull();
    page.userFills("department", "직접");
    page.userFills("position", "직접");
    page.userSaves();
    expect(page.rows("CARR_INFO")[0].company).toBe("모의회사");
  });

  it("names an unpressed required toggle by its buttons", async () => {
    mount("COLLEGE_INFO");
    expect(
      await add("COLLEGE_INFO", [entries.college({ transferStatus: "" })]),
    ).toMatchObject({ status: "left-open", missing: ["신규입학/편입"] });
  });

  it("saves without an optional field it could not fill and reports it", async () => {
    const page = mountApplication(
      { COLLEGE_INFO: pageShapes.statusFirst.COLLEGE_INFO },
      { directEntry: false },
    );

    expect(
      await add("COLLEGE_INFO", [entries.college({ schoolName: "없는학교" })]),
    ).toMatchObject({ status: "saved", unfilled: ["학교명"] });
    expect(page.rows("COLLEGE_INFO")).toHaveLength(1);
  });

  it("keeps a current job open because the page asks for an end date", async () => {
    mount("CARR_INFO");
    expect(
      await add("CARR_INFO", [
        entries.career({ employmentStatus: "재직중", endDate: "" }),
      ]),
    ).toMatchObject({ status: "left-open", missing: ["근무기간(종료일)"] });
  });

  it("leaves a score exam open when the profile holds only its level", async () => {
    mount("LANG_EXAM_INFO");
    expect(
      await add("LANG_EXAM_INFO", [
        entries.language({ testName: "TOEIC Speaking" }),
      ]),
    ).toMatchObject({ status: "left-open", missing: ["점수"] });
  });
});

describe("저장 확인", () => {
  it("presses 저장하기 once when the page refuses the entry", async () => {
    const page = mount("LCNS_INFO", { failSave: "LCNS_INFO" });

    expect(await add("LCNS_INFO", [entries.certificate()])).toMatchObject({
      status: "unconfirmed",
    });
    expect(page.counts.save).toBe(1);
    expect(page.rows("LCNS_INFO")).toHaveLength(0);
    expect(page.dialog()).not.toBeNull();
  });

  it("counts a second row in a section that wraps its rows", async () => {
    const page = mount("LCNS_INFO");
    await add("LCNS_INFO", [entries.certificate()]);

    expect(
      await add("LCNS_INFO", [entries.certificate({ name: "모의기사" })]),
    ).toMatchObject({ status: "saved" });
    expect(page.rows("LCNS_INFO")).toHaveLength(2);
  });

  it("does not open a dialog over one that is already open", async () => {
    const page = mount("LCNS_INFO", { failSave: "LCNS_INFO" });
    await add("LCNS_INFO", [entries.certificate()]);

    expect(await add("LCNS_INFO", [entries.certificate()])).toMatchObject({
      status: "not-opened",
    });
    expect(page.counts.add).toBe(1);
  });

  it("stops at an unexpected notice without pressing anything in it", async () => {
    const page = mount("LANG_EXAM_INFO", { noticeExam: "TOEIC" });
    const pressed = vi.fn();
    document.addEventListener("click", (event) => {
      if ((event.target as Element).closest(".notice")) pressed();
    });

    expect(
      await add("LANG_EXAM_INFO", [
        entries.language({ testName: "토익", grade: "900" }),
      ]),
    ).toMatchObject({ status: "interrupted" });
    expect(pressed).not.toHaveBeenCalled();
    expect(page.counts.save).toBe(0);
    expect(page.dialog()).not.toBeNull();
  });

  it("stops filling when the run is aborted", async () => {
    const page = mount("CARR_INFO");
    const controller = new AbortController();
    const running = add("CARR_INFO", [entries.career()], controller);
    controller.abort();

    expect(await running).toMatchObject({ status: "stopped" });
    expect(page.counts.save).toBe(0);
  });
});

describe("검색 목록", () => {
  it("does not take typed text that chose nothing for a filled field", async () => {
    const page = mount("HISC_INFO", { directEntry: false });

    expect(
      await add("HISC_INFO", [entries.highSchool({ schoolName: "없는학교" })]),
    ).toMatchObject({ status: "left-open", missing: ["학교명"] });
    expect(
      page.dialog()!.querySelector<HTMLInputElement>('[role="combobox"]')!
        .value,
    ).toBe("");
  });

  it("uses direct entry only when no listed name is the same", async () => {
    const page = mount("HISC_INFO");
    await add("HISC_INFO", [entries.highSchool({ schoolName: "없는학교" })]);

    expect(page.rows("HISC_INFO")[0].school).toBe("없는학교");
  });

  it("chooses the listed school over a direct entry that shows the same name", async () => {
    const page = mount("UNIV_INFO");
    await add("UNIV_INFO", [
      entries.university({ schoolRegion: "region:seoul" }),
    ]);

    // 소재지는 목록의 학교를 고를 때만 화면이 채운다.
    expect(page.rows("UNIV_INFO")[0]).toMatchObject({
      school: "합성대학교",
      region: "경기",
    });
  });

  it("uses the unmarked direct entry for a school the list does not have", async () => {
    const page = mount("UNIV_INFO");
    await add("UNIV_INFO", [entries.university({ schoolName: "없는대학교" })]);

    expect(page.rows("UNIV_INFO")[0].school).toBe("없는대학교");
  });

  it("leaves the field empty when several schools remain", async () => {
    mount("HISC_INFO");
    expect(
      await add("HISC_INFO", [entries.highSchool({ schoolRegion: "" })]),
    ).toMatchObject({
      status: "left-open",
      missing: ["학교명", "학교소재지"],
    });
  });

  it("does not guess between issuers", async () => {
    mount("LCNS_INFO");
    expect(
      await add("LCNS_INFO", [entries.certificate({ issuer: "" })]),
    ).toMatchObject({ status: "left-open", missing: ["자격증명", "발행처"] });
  });

  it("finds a certificate the page spells without the space and with a bracket", async () => {
    const page = mount("LCNS_INFO");
    await add("LCNS_INFO", [entries.certificate({ name: "가상 개발자" })]);

    expect(page.rows("LCNS_INFO")[0]).toMatchObject({
      certificate: "가상개발자",
      issuer: "가상공단",
    });
  });

  it.each(["다른협회", ""])(
    "does not take the bracketed name for the issuer '%s'",
    async (issuer) => {
      mount("LCNS_INFO");
      expect(
        await add("LCNS_INFO", [
          entries.certificate({ name: "가상 개발자", issuer }),
        ]),
      ).toMatchObject({ status: "left-open", missing: ["자격증명", "발행처"] });
    },
  );

  it("keeps what the page filled after the school was chosen", async () => {
    const page = mount("UNIV_INFO");
    await add("UNIV_INFO", [
      entries.university({ schoolRegion: "region:seoul" }),
    ]);

    expect(lists.university.at(-3)!.fills!.region).toBe("경기");
    expect(page.rows("UNIV_INFO")[0].region).toBe("경기");
  });
});

describe("화면 기본값과 다른 학력", () => {
  it("switches to 국외 and leaves the country to the user", async () => {
    const page = mount("GRDSCL_INFO");

    expect(
      await add("GRDSCL_INFO", [
        entries.graduateSchool({ schoolRegion: "region:overseas" }),
      ]),
    ).toMatchObject({ status: "left-open", missing: ["국가"] });
    expect(
      page.dialog()!.querySelector('[aria-pressed="true"]')!.textContent,
    ).toBe("국외");
  });

  it("chooses the country of an overseas graduate school", async () => {
    const page = mount("GRDSCL_INFO");

    expect(
      await add("GRDSCL_INFO", [
        entries.graduateSchool({
          schoolRegion: "region:overseas",
          country: "미국",
        }),
      ]),
    ).toMatchObject({ status: "saved" });
    expect(page.rows("GRDSCL_INFO")[0].country).toBe("미국");
  });

  it.each([
    [{}, "국어국문학과"],
    [
      { doubleMajorStatus: "없음", minorStatus: "있음", minorName: "기계과" },
      "기계과",
    ],
    [{ doubleMajorStatus: "없음" }, undefined],
  ])(
    "types the second major where the page has a text field",
    async (values, name) => {
      const { UNIV_INFO } = pageShapes.statusFirst;
      const page = mountApplication({
        UNIV_INFO: {
          ...UNIV_INFO,
          fields: [...UNIV_INFO.fields, ["secondNameText", "복수/부전공"]],
        },
      });
      await add("UNIV_INFO", [entries.university(values)]);

      expect(page.rows("UNIV_INFO")[0].secondNameText).toBe(name);
    },
  );

  it("checks 검정고시 for a qualification exam", async () => {
    const page = mount("HISC_INFO");
    await add("HISC_INFO", [
      entries.highSchool({ academicProcess: "대입 검정고시" }),
    ]);

    expect(page.rows("HISC_INFO")[0].ged).toBe("예");
  });
});

describe("필수 자격", () => {
  it("adds only the certificate the page offers", async () => {
    const page = mount("LIMIT_LCNS_1_INFO");
    const offered = entries.certificate({ name: "합성안전기사" });

    expect(
      await add("LIMIT_LCNS_1_INFO", [entries.certificate(), offered]),
    ).toMatchObject({ status: "saved", entry: { id: offered.id } });
    expect(page.rows("LIMIT_LCNS_1_INFO")[0].requiredCertificate).toBe(
      "합성안전기사",
    );
  });

  it("closes the dialog without saving when no certificate is offered", async () => {
    const page = mount("LIMIT_LCNS_1_INFO");

    expect(
      await add("LIMIT_LCNS_1_INFO", [entries.certificate()]),
    ).toMatchObject({ status: "no-choice" });
    expect(page.counts).toEqual({ add: 1, save: 0, close: 1 });
    expect(page.dialog()).toBeNull();
  });

  it("reports the maximum instead of opening one more", async () => {
    const page = mount("LIMIT_LCNS_1_INFO");
    const offered = entries.certificate({ name: "합성안전기사" });
    await add("LIMIT_LCNS_1_INFO", [offered]);

    expect(await add("LIMIT_LCNS_1_INFO", [offered])).toMatchObject({
      status: "not-opened",
    });
    expect(page.counts.save).toBe(1);
  });
});

describe("자격 이름의 괄호", () => {
  const issuer = "한국데이터산업진흥원";
  const listed = `SQL개발자(SQLD자격) | ${issuer}`;
  const matches = (name: string, option = listed, by = issuer) =>
    matchesCertificate(entries.certificate({ name, issuer: by }), option);

  it.each(["SQLD(SQL개발자)", "SQL개발자(SQLD)", "SQL 개발자"])(
    "takes %s for the listed name of the same issuer",
    (name) => {
      expect(matches(name)).toBe(true);
      expect(matches(name, listed, "")).toBe(false);
      expect(matches(name, listed, "다른협회")).toBe(false);
    },
  );

  it("takes SQLD chosen from the catalog, which stores the catalog's name", () => {
    const name = "SQL 개발자";
    const chosen: ProfileEntry = {
      ...entries.certificate({ name, issuer }),
      identity: {
        status: "selected",
        catalogId: "certificate:kdata:sqld",
        displayName: name,
        originalText: "SQLD",
        catalogVersion: CATALOG_VERSION,
      },
    };
    expect(matchesCertificate(chosen, listed)).toBe(true);
  });

  it.each([
    ["SQLP(SQL전문가)", listed],
    ["합성능력(1급)", `합성능력(2급) | ${issuer}`],
    ["합성면허(보통)", `합성면허(대형) | ${issuer}`],
    ["정보처리(기사)", `정보처리(산업기사) | ${issuer}`],
    ["정보처리(산업기사)", `정보처리(기사) | ${issuer}`],
    ["전산세무", `전산세무(1급) | ${issuer}`],
    ["합성면허", `합성면허(대형) | ${issuer}`],
  ])("does not take %s for %s", (name, option) => {
    expect(matches(name, option)).toBe(false);
  });

  it("takes a listed grade only when the profile states that grade", () => {
    const graded = entries.certificate({
      name: "전산세무",
      grade: "1급",
      issuer,
    });

    expect(matchesCertificate(graded, `전산세무(1급) | ${issuer}`)).toBe(true);
    expect(matchesCertificate(graded, `전산세무(2급) | ${issuer}`)).toBe(false);
  });

  it("searches and saves the swapped spelling", async () => {
    const page = mount("LCNS_INFO");
    await add("LCNS_INFO", [
      entries.certificate({ name: "가상자격(가상개발자)" }),
    ]);

    expect(page.rows("LCNS_INFO")[0].certificate).toBe("가상개발자");
  });
});

describe("학력 구분", () => {
  it("gives each education section its own entries", () => {
    const profile = profileOf({
      education: [
        entries.university(),
        entries.college(),
        entries.highSchool(),
        entries.university({ schoolType: "", degreeLevel: "" }),
      ],
    });
    const names = (code: string) =>
      careerlinkSection(code)!
        .entries(profile)
        .map(({ values }) => values.schoolName);

    expect(names("UNIV_INFO")).toEqual(["합성대학교"]);
    expect(names("COLLEGE_INFO")).toEqual(["가상전문대학"]);
    expect(names("HISC_INFO")).toEqual(["가상고등학교"]);
  });
});
