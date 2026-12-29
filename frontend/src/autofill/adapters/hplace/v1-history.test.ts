import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { setAutofillDebugEnabled } from "../../debug/autofill-debug";
import type { PreparationPlan } from "../../api/types";
import {
  collectFieldsSnapshot,
  collectPreparationSnapshot,
} from "../../dom/collect";
import type { FieldCandidateHandle } from "../../dom/types";
import {
  executeApprovedPreparationPlans,
  type PreparationSnapshot,
} from "../../preparation/executor";
import { buildReviewPlan, type ReviewPlanItem } from "../../review/review-plan";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { CATALOG, CATALOG_VERSION } from "../../../profile/catalog";
import { approveCatalogMatch } from "../../profile/catalog-identity";
import { buildResultModel } from "../../workflow/result-model";
import { matchesResultValue } from "../../workflow/result-value-match";
import { isUnsupportedHplace } from "../company";
import { getWorkflowAdapter } from "../workflow";
import { mountV1Step1 } from "./v1-basic.test-fixtures";
import {
  isV1HistoryPage,
  v1HistoryControls,
  v1HistoryLevels,
} from "./v1-history-controls";
import {
  V1_HISTORY_MAJOR_REASON,
  isRegisterRow,
  isRegisterShape,
  v1HistoryGpaBlocked,
  writeV1History,
} from "./v1-history-write";
import { hplaceUnverifiedRows } from "./unverified-structure";
import { executeApprovedWritesAfterPageSettles } from "../../write/executor";
import {
  v1HistoryAddActions,
  v1HistoryChip,
  v1HistoryMalformed,
  v1HistoryUnknownRows,
} from "./v1-history-controls";
import { v1HistoryProfileCount } from "./v1-history-collection";
import { findAttachmentFields } from "../../attachments/file-fields";
import { addAttachmentEntries } from "./v1-history.test-fixtures";
import { createProgressTracker } from "../../workflow/progress-model";
import { written } from "../../write/write-result";
import {
  addControl,
  levelContainer,
  appendCard,
  appendMajor,
  chipText,
  pickChip,
  searchInput,
  v1HistoryProfile,
  card,
  cardDropdown,
  cardInput,
  cardNamed,
  cardRow,
  cardSelected,
  cardToggle,
  cards,
  mountV1Step2,
  nextYear,
  v1HistoryAnalysis,
  v1HistoryPreparation,
} from "./v1-history.test-fixtures";

afterEach(resetHplacePage);

const names = () =>
  collectFieldsSnapshot(document).request.sections.flatMap((s) =>
    s.fields.map((f) => f.domName),
  );

describe("v1 step 2 page gate", () => {
  it("supports step 2 with zero cards and keeps steps 1 and 3 unchanged", () => {
    mountV1Step2();
    expect(isV1HistoryPage(document)).toBe(true);
    expect(isUnsupportedHplace(document)).toBe(false);
    expect(v1HistoryControls(document)).toEqual([]);
    // No fields: the fields pass sends nothing.
    expect(collectFieldsSnapshot(document).request.sections).toEqual([]);

    mountV1Step2("3");
    expect(isV1HistoryPage(document)).toBe(false);
    expect(isUnsupportedHplace(document)).toBe(true);

    mountV1Step1();
    expect(isV1HistoryPage(document)).toBe(false);
    expect(isUnsupportedHplace(document)).toBe(false);
  });

  it("needs one 학력사항 or 경력사항 header and never a repeated one (tenant sections vary)", () => {
    const header = (t: string) =>
      Array.from(document.querySelectorAll("h5")).find(
        (h) => h.textContent === t,
      )!;
    mountV1Step2();
    header("경력사항").remove();
    expect(isV1HistoryPage(document)).toBe(true);
    expect(isUnsupportedHplace(document)).toBe(false);
    header("학력사항").remove();
    expect(isV1HistoryPage(document)).toBe(false);
    expect(isUnsupportedHplace(document)).toBe(true);
    mountV1Step2();
    header("학력사항").insertAdjacentHTML("afterend", "<h5>학력사항</h5>");
    expect(isV1HistoryPage(document)).toBe(false);
  });
});

describe("v1 step 2 preparation", () => {
  it("offers the exact add actions (cards, 경력기술서, 포트폴리오) with their counts", () => {
    mountV1Step2();
    const snapshot = collectPreparationSnapshot(document);
    expect(snapshot.request.sections).toHaveLength(1);
    const [section] = snapshot.request.sections;
    expect(section.sectionId).toBe("hplace-v1-history");
    expect(
      section.actionCandidates.map((a) => [
        a.domId,
        a.domName,
        a.element,
        a.control,
        a.displayName,
      ]),
    ).toEqual(
      (
        [
          ["highschool", "고등학교"],
          ["college", "대학교"],
          ["graduateSchool", "대학원"],
          ["career", "직장경력"],
        ] as const
      )
        .map(([group, label]) => [
          `hplace.v1.${group}.add`,
          `hplace.v1.${group}.add`,
          "button",
          "button",
          label,
        ])
        .concat([
          [
            "hplace.v1.careerDescription.add",
            "hplace.v1.careerDescription.add",
            "button",
            "button",
            "경력기술서",
          ],
          [
            "hplace.v1.portfolio.add",
            "hplace.v1.portfolio.add",
            "button",
            "button",
            "포트폴리오",
          ],
        ]),
    );
    const ids = section.actionCandidates.map((a) => a.candidateId);
    expect(ids.map((id) => snapshot.countRepeatableGroups(id))).toEqual([
      0, 0, 0, 0, 0, 0,
    ]);
    expect(ids.map((id) => snapshot.repeatableGroupLimit(id))).toEqual([
      1,
      undefined,
      undefined,
      undefined,
      1,
      1,
    ]);
  });

  it("presses a row's 추가하기 once for the needed entry, never twice", async () => {
    const page = mountV1Step2();
    expect(
      (await prepare({ "hplace.v1.careerDescription.add": 1 })).status,
    ).toBe("completed");
    // With its entry in place the row's add is no longer offered at all.
    expect(
      collectPreparationSnapshot(
        document,
      ).request.sections[0].actionCandidates.map((a) => a.domName),
    ).not.toContain("hplace.v1.careerDescription.add");
    expect(page.attachmentAdds()).toEqual(["경력기술서"]);
    expect(
      document.querySelectorAll('.x-attachrow input[type="file"]'),
    ).toHaveLength(1);
    expect(page.forbiddenClicks()).toEqual([]);
  });

  it("finds the add control in both shapes", () => {
    mountV1Step2();
    appendCard("대학교");
    expect(addControl("대학교").matches('div[tabindex="0"]')).toBe(true);
    const snapshot = collectPreparationSnapshot(document);
    const college = snapshot.request.sections[0].actionCandidates.find(
      (a) => a.domName === "hplace.v1.college.add",
    )!;
    const lookup = snapshot.registry.lookupAction(college.candidateId);
    expect(lookup.status).toBe("ready");
    expect("handle" in lookup && lookup.handle.element).toBe(
      addControl("대학교"),
    );
    expect(snapshot.countRepeatableGroups(college.candidateId)).toBe(1);
  });

  const snapshotOf = (
    s: ReturnType<typeof collectPreparationSnapshot>,
  ): PreparationSnapshot => ({
    registry: s.registry,
    isTargetSectionVisible: (id) => s.isSectionVisible(id),
    countRepeatableGroups: (plan) =>
      s.countRepeatableGroups(plan.actionCandidateId),
    repeatableGroupState: (plan) =>
      s.repeatableGroupState(plan.actionCandidateId),
  });
  const prepare = (counts: Record<string, number>) => {
    const snapshot = collectPreparationSnapshot(document);
    const plans = v1HistoryPreparation(snapshot.request).preparationPlans;
    const domName = (plan: PreparationPlan) =>
      snapshot.request.sections[0].actionCandidates.find(
        (a) => a.candidateId === plan.actionCandidateId,
      )!.domName!;
    return executeApprovedPreparationPlans({
      document,
      approvedPlans: plans
        .filter((plan) => domName(plan) in counts)
        .map((plan) => ({
          plan,
          approved: true,
          localItemCount: counts[domName(plan)],
        })),
      initialSnapshot: snapshotOf(snapshot),
      refreshSnapshot: async () => {
        await new Promise((resolve) => setTimeout(resolve, 0));
        return snapshotOf(collectPreparationSnapshot(document));
      },
      countRepeatableGroups: (s, plan) => s.countRepeatableGroups?.(plan) ?? -1,
    });
  };

  it("adds profile entries minus existing cards, one verified card per click", async () => {
    const page = mountV1Step2();
    const existing = appendCard("대학교");
    cardNamed(existing, "collegeGrade.score").value = "3.1";
    const result = await prepare({
      "hplace.v1.college.add": 2,
      "hplace.v1.career.add": 1,
    });
    expect(result.status).toBe("completed");
    expect(page.addClicks()).toEqual(["대학교", "직장경력"]);
    expect(cards("대학교")).toHaveLength(2);
    expect(cards("직장경력")).toHaveLength(1);
    expect(card("대학교", 0)).toBe(existing);
    expect(cardNamed(existing, "collegeGrade.score").value).toBe("3.1");
    expect(cardNamed(card("대학교", 1), "collegeGrade.score").name).toBe(
      "collegeGroupAnswers.1.collegeGrade.score",
    );
    expect(page.forbiddenClicks()).toEqual([]);
  });

  it("fails closed when a click adds no card", async () => {
    const page = mountV1Step2();
    page.stall("직장경력");
    const result = await prepare({ "hplace.v1.career.add": 2 });
    expect(result).toMatchObject({
      status: "failed",
      reason: "group-count-not-incremented",
    });
    expect(page.addClicks()).toEqual(["직장경력"]);
  });

  it("adds cards as direct children of each level container (fresh, first, second)", async () => {
    const page = mountV1Step2();
    const result = await prepare({
      "hplace.v1.highschool.add": 1,
      "hplace.v1.college.add": 2,
      "hplace.v1.graduateSchool.add": 2,
      "hplace.v1.career.add": 2,
    });
    expect(result.status).toBe("completed");
    expect(page.addClicks()).toEqual([
      "고등학교",
      "대학교",
      "대학교",
      "대학원",
      "대학원",
      "직장경력",
      "직장경력",
    ]);
    for (const [level, count] of [
      ["고등학교", 1],
      ["대학교", 2],
      ["대학원", 2],
      ["직장경력", 2],
    ] as const) {
      const box = levelContainer(level);
      expect(cards(level)).toHaveLength(count);
      for (const c of cards(level)) expect(c.parentElement).toBe(box);
      // The add control is a direct child and has become the div shape.
      expect(addControl(level).parentElement).toBe(box);
      expect(addControl(level).matches('div[tabindex="0"]')).toBe(true);
    }
    expect(cardNamed(card("직장경력", 1), "position").name).toBe(
      "careerGroupAnswers.1.position",
    );
    const levels = v1HistoryLevels(document);
    expect(levels.map((l) => [l.group, l.status, l.cards.length])).toEqual([
      ["highschool", "ok", 1],
      ["college", "ok", 2],
      ["graduateSchool", "ok", 2],
      ["career", "ok", 2],
    ]);
    expect(page.forbiddenClicks()).toEqual([]);
  });

  it("adds one major line only to the card it is asked for", async () => {
    const page = mountV1Step2();
    const u0 = appendCard("대학교");
    const u1 = appendCard("대학교");
    appendMajor(u0);
    const snapshot = collectPreparationSnapshot(document);
    const sent = snapshot.request.sections[0].actionCandidates;
    expect(sent.map((a) => a.domName)).toEqual([
      "hplace.v1.highschool.add",
      "hplace.v1.college.add",
      "hplace.v1.graduateSchool.add",
      "hplace.v1.career.add",
      "hplace.v1.careerDescription.add",
      "hplace.v1.portfolio.add",
      "hplace.v1.college.0.major.add",
      "hplace.v1.college.1.major.add",
    ]);
    const major = sent.at(-1)!;
    expect(major).toMatchObject({
      domId: "hplace.v1.college.1.major.add",
      element: "button",
      control: "button",
    });
    expect(snapshot.countRepeatableGroups(major.candidateId)).toBe(0);
    expect(snapshot.repeatableGroupLimit(major.candidateId)).toBe(3);
    const before = u0.innerHTML;
    const result = await prepare({ "hplace.v1.college.1.major.add": 1 });
    expect(result.status).toBe("completed");
    expect(page.majorAdds()).toEqual(["대학교 1"]);
    expect(cardRow(u1, "전공").querySelectorAll(".x-major")).toHaveLength(1);
    expect(cardNamed(u1, "majorGrade.score").name).toBe(
      "collegeGroupAnswers.1.collegeMajorList.0.majorGrade.score",
    );
    expect(u0.innerHTML).toBe(before);
    expect(page.forbiddenClicks()).toEqual([]);
  });
});

describe("v1 step 2 card levels", () => {
  it("never takes a card that holds another level's row", () => {
    mountV1Step2();
    appendCard("대학교");
    appendCard("직장경력");
    // A 직장경력 row in a 대학교 card: the level is not entered at all.
    cardRow(card("대학교", 0), "이수학점").insertAdjacentHTML(
      "afterend",
      '<div class="x-row"><span aria-hidden="true">고용형태</span><div></div><div></div></div>',
    );
    const levels = v1HistoryLevels(document);
    expect(levels.find((l) => l.group === "college")?.status).toBe("malformed");
    expect(levels.find((l) => l.group === "career")?.status).toBe("ok");
    expect(names().some((n) => n?.startsWith("hplace.v1.college."))).toBe(
      false,
    );
    expect(names()).toContain("hplace.v1.career.0.department");
    expect(
      collectPreparationSnapshot(
        document,
      ).request.sections[0].actionCandidates.map((a) => a.domName),
    ).not.toContain("hplace.v1.college.add");
  });

  it("rejects a page index that disagrees with the card order", () => {
    mountV1Step2();
    appendCard("직장경력");
    appendCard("직장경력");
    cardNamed(card("직장경력", 1), "position").name =
      "careerGroupAnswers.0.position";
    expect(
      v1HistoryLevels(document).find((l) => l.group === "career")?.status,
    ).toBe("malformed");
    expect(names()).toEqual([]);
  });

  it("ignores the attachment containers", () => {
    mountV1Step2();
    expect(v1HistoryLevels(document).map((l) => [l.group, l.status])).toEqual([
      ["highschool", "ok"],
      ["college", "ok"],
      ["graduateSchool", "ok"],
      ["career", "ok"],
    ]);
  });
});

describe("v1 step 2 collection", () => {
  it("sends indexed exact names per card and the item count per level", () => {
    mountV1Step2();
    appendCard("고등학교");
    appendCard("대학교");
    appendCard("대학원");
    appendCard("직장경력");
    appendCard("직장경력");
    const snapshot = collectFieldsSnapshot(document);
    const [section] = snapshot.request.sections;
    expect(section.sectionId).toBe("hplace-v1-history");
    expect(section.items).toBeUndefined();
    const sent = section.fields.map((f) => f.domName);
    // Career first: its drivers run before the school searches.
    expect(sent).toEqual([
      ...[0, 1].flatMap((i) =>
        [
          "employmentType",
          "workingStatus",
          "entranceDate",
          "company",
          "department",
          "position",
          "assignedTask",
        ].map((f) => `hplace.v1.career.${i}.${f}`),
      ),
      ...[
        "academyName",
        "graduationTypeCode",
        "locationCode",
        "dayOrNight",
        "entranceDate",
        "graduationDate",
      ].map((f) => `hplace.v1.highschool.0.${f}`),
      ...[
        "academyName",
        "campusType",
        "degreeTypeCode",
        "entranceDate",
        "graduationTypeCode",
        "graduationDate",
        "entranceTypeCode",
        "score",
        "perfectScore",
      ].map((f) => `hplace.v1.college.0.${f}`),
      ...[
        "academyName",
        "campusType",
        "degreeTypeCode",
        "entranceDate",
        "graduationTypeCode",
        "graduationDate",
        "entranceTypeCode",
        "score",
        "perfectScore",
      ].map((f) => `hplace.v1.graduateSchool.0.${f}`),
    ]);
    for (const f of section.fields) expect(f.domId).toBe(f.domName);
    const byName = (n: string) => section.fields.find((f) => f.domName === n)!;
    expect(byName("hplace.v1.college.0.degreeTypeCode")).toMatchObject({
      element: "input",
      control: "radio",
      options: [
        { optionId: "학사", displayName: "학사" },
        { optionId: "전문학사", displayName: "전문학사" },
      ],
    });
    expect(byName("hplace.v1.career.0.employmentType")).toMatchObject({
      element: "select",
      control: "select",
    });
    expect(byName("hplace.v1.career.1.company")).toMatchObject({
      element: "input",
      control: "text",
    });
    const handle = (n: string) => {
      const lookup = snapshot.registry.lookupField(byName(n).candidateId);
      return "handle" in lookup ? lookup.handle : undefined;
    };
    expect(handle("hplace.v1.career.1.position")).toMatchObject({
      sectionId: "hplace-v1-history",
      itemGroupId: "career",
      itemIndex: 1,
    });
    expect(
      snapshot.registry.fieldItemCount(
        byName("hplace.v1.career.1.position").candidateId,
      ),
    ).toBe(2);
    expect(
      snapshot.registry.fieldItemCount(
        byName("hplace.v1.college.0.score").candidateId,
      ),
    ).toBe(1);
    // Out of scope or not yet supported: never sent.
    expect(sent.some((n) => /majorName|leavingDate/.test(n!))).toBe(false);
  });

  it("collects 퇴사일 once 퇴사 unlocks it", async () => {
    // Fake timers: the page's unlock runs before the check, never by a margin.
    vi.useFakeTimers();
    try {
      mountV1Step2();
      const c = appendCard("직장경력");
      cardToggle(c, "근무기간", "퇴사").click();
      await vi.runAllTimersAsync();
      expect(cardInput(c, "퇴사일").disabled).toBe(false);
      expect(names()).toContain("hplace.v1.career.0.leavingDate");
    } finally {
      vi.useRealTimers();
    }
  });
});

function itemFor(
  name: string,
  profileValue: string,
): { handle: FieldCandidateHandle; item: ReviewPlanItem } {
  const snapshot = collectFieldsSnapshot(document);
  const field = snapshot.request.sections
    .flatMap((s) => s.fields)
    .find((f) => f.domName === name);
  if (!field) throw new Error(`not collected: ${name}`);
  const analysis = v1HistoryAnalysis({
    ...snapshot.request,
    sections: [{ sectionId: "hplace-v1-history", fields: [field] }],
  }).fields[0];
  const lookup = snapshot.registry.lookupField(field.candidateId);
  if (!("handle" in lookup)) throw new Error("no handle");
  return {
    handle: lookup.handle,
    item: {
      candidateId: field.candidateId,
      fieldLabel: field.displayName ?? name,
      profileValue,
      currentValue: "",
      previewValue: profileValue,
      // As review and the automatic run shape it: CONDITIONAL needs review
      // and the automatic run selects it.
      status:
        "autofillPolicy" in analysis &&
        analysis.autofillPolicy === "CONDITIONAL"
          ? "needs-review"
          : "available",
      selected: true,
      disabled: false,
      revealed: false,
      analysis,
    } as unknown as ReviewPlanItem,
  };
}
const write = (name: string, value: string) => {
  const { handle, item } = itemFor(name, value);
  return writeV1History(handle, item, () => true);
};

describe("v1 step 2 writes", () => {
  it("selects exact toggle and dropdown labels", async () => {
    mountV1Step2();
    const hs = appendCard("고등학교");
    const univ = appendCard("대학교");
    expect(await write("hplace.v1.college.0.degreeTypeCode", "학사")).toBe(
      "written",
    );
    expect(cardSelected(univ, "학위구분")).toEqual(["학사"]);
    expect(
      await write("hplace.v1.highschool.0.graduationTypeCode", "수료"),
    ).toBe("option-unmatched");
    expect(cardSelected(hs, "졸업구분")).toEqual(["졸업"]);
    expect(await write("hplace.v1.college.0.perfectScore", "4.5")).toBe(
      "written",
    );
    expect(cardDropdown(univ, "scale").textContent).toBe("4.5");
    expect(await write("hplace.v1.highschool.0.locationCode", "서울")).toBe(
      "written",
    );
    expect(cardDropdown(hs, "region").textContent).toBe("서울");
    expect(document.querySelector("#dropdown-body")).toBeNull();
  });

  it("writes only full past days, and a future 졸업일 for any card status", async () => {
    mountV1Step2();
    const univ = appendCard("대학교");
    const career = appendCard("직장경력");
    expect(await write("hplace.v1.college.0.entranceDate", "2009-03")).toBe(
      "failed",
    );
    expect(cardInput(univ, "입학일").value).toBe("");
    expect(await write("hplace.v1.college.0.entranceDate", "2009-03-02")).toBe(
      "written",
    );
    expect(cardInput(univ, "입학일").value).toBe("2009.03.02");
    expect(
      await write("hplace.v1.career.0.entranceDate", `${nextYear()}-01-02`),
    ).toBe("failed");
    expect(cardInput(career, "입사일").value).toBe("");
    // The card says 졸업 (the page default), not 졸업예정.
    expect(cardSelected(univ, "졸업구분")).toEqual(["졸업"]);
    expect(
      await write("hplace.v1.college.0.graduationDate", `${nextYear()}-02-20`),
    ).toBe("written");
    expect(cardInput(univ, "졸업일").value).toBe(`${nextYear()}.02.20`);
  });

  it("refuses a 졸업일 beyond six years and a future 입학일", async () => {
    mountV1Step2();
    const univ = appendCard("대학교");
    const year = new Date().getFullYear();
    expect(
      await write("hplace.v1.college.0.graduationDate", `${year + 7}-02-20`),
    ).toBe("failed");
    expect(cardInput(univ, "졸업일").value).toBe("");
    expect(
      await write("hplace.v1.college.0.entranceDate", `${nextYear()}-03-02`),
    ).toBe("failed");
    expect(cardInput(univ, "입학일").value).toBe("");
  });

  describe("본교/분교", () => {
    type CampusKind = "university" | "graduateSchool";
    const campusLabels = (kind: CampusKind) => {
      const byName = new Map<string, Set<string>>();
      for (const entry of CATALOG) {
        if (entry.kind !== kind) continue;
        const labels = byName.get(entry.name) ?? new Set<string>();
        for (const segment of entry.detail.split(" · "))
          for (const label of ["본교", "분교"])
            if (segment.startsWith(label)) labels.add(label);
        byName.set(entry.name, labels);
      }
      return byName;
    };
    const school = (kind: CampusKind, only: "본교" | "분교" | "mixed") =>
      [...campusLabels(kind)].find(([, labels]) =>
        only === "mixed"
          ? labels.size === 2
          : labels.size === 1 && labels.has(only),
      )![0];
    const clicks = (c: Element) => {
      const seen: (string | null)[] = [];
      for (const label of ["본교", "분교"])
        cardToggle(c, "학교정보", label).addEventListener("click", () =>
          seen.push(label),
        );
      return seen;
    };

    it.each([
      ["college", "대학교", "university"],
      ["graduateSchool", "대학원", "graduateSchool"],
    ] as const)("clicks 분교 for a 분교 %s", async (group, level, kind) => {
      mountV1Step2();
      const c = appendCard(level);
      const seen = clicks(c);
      expect(
        await write(`hplace.v1.${group}.0.campusType`, school(kind, "분교")),
      ).toBe("written");
      expect(cardSelected(c, "학교정보")).toEqual(["분교"]);
      expect(seen).toEqual(["분교"]);
    });

    it("keeps 본교 for a 본교 school", async () => {
      mountV1Step2();
      const c = appendCard("대학교");
      expect(
        await write(
          "hplace.v1.college.0.campusType",
          school("university", "본교"),
        ),
      ).toBe("written");
      expect(cardSelected(c, "학교정보")).toEqual(["본교"]);
    });

    it("compares the toggle label, not the school name, for a catalog-selected school", () => {
      mountV1Step2();
      const c = appendCard("대학교");
      const name = school("university", "분교");
      const key = "education.university.schoolName";
      const { handle, item } = itemFor("hplace.v1.college.0.campusType", name);
      const entry = CATALOG.find(
        (e) => e.kind === "university" && e.name === name,
      )!;
      item.profileFieldKey = key;
      item.searchIdentity = {
        status: "selected",
        catalogId: entry.id,
        catalogVersion: CATALOG_VERSION,
        displayName: name,
        originalText: name,
      };
      const approval = approveCatalogMatch(item.searchIdentity, key, name);
      if (approval.status !== "selected") throw new Error("no approval");
      item.catalogMatch = approval.match;
      cardToggle(c, "학교정보", "분교").click();
      expect(cardSelected(c, "학교정보")).toEqual(["분교"]);
      expect(matchesResultValue(item, "분교", name, handle)).toBe(true);
      expect(matchesResultValue(item, "본교", name, handle)).toBe(false);
    });

    it("sets 본교 back from 분교 only over the page default", async () => {
      mountV1Step2();
      const c = appendCard("대학교");
      cardToggle(c, "학교정보", "분교").click();
      // The applicant's own 분교 is an existing value, never replaced.
      expect(
        await write(
          "hplace.v1.college.0.campusType",
          school("university", "본교"),
        ),
      ).toBe("failed");
      expect(cardSelected(c, "학교정보")).toEqual(["분교"]);
    });

    it.each([
      ["a name with both campuses", () => school("university", "mixed")],
      ["a name without a catalog match", () => "합성대학교"],
    ])("writes nothing for %s", async (_label, name) => {
      mountV1Step2();
      const c = appendCard("대학교");
      const seen = clicks(c);
      expect(await write("hplace.v1.college.0.campusType", name())).toBe(
        "failed",
      );
      expect(seen).toEqual([]);
      expect(cardSelected(c, "학교정보")).toEqual(["본교"]);
    });
  });

  it("keeps a typed 회사명 and closes its suggestions without picking", async () => {
    // Fake timers: the late list (1 s after typing) and the writer's quiet
    // wait (1.5 s) run in their exact order, never by wall-clock margins.
    vi.useFakeTimers();
    try {
      const page = mountV1Step2();
      const c = appendCard("직장경력");
      const first = write("hplace.v1.career.0.company", "합성회사");
      await vi.runAllTimersAsync();
      expect(await first).toBe("written");
      expect(cardInput(c, "회사명을 입력해주세요.").value).toBe("합성회사");
      expect(c.querySelector("#dropdown-body")).toBeNull();
      page.lateSuggestions();
      const next = appendCard("직장경력");
      const second = write("hplace.v1.career.1.company", "두번째회사");
      await vi.runAllTimersAsync();
      expect(await second).toBe("written");
      // The late list was waited for and closed without a pick.
      expect(page.suggestionLists()).toBe(2);
      expect(next.querySelector("#dropdown-body")).toBeNull();
      expect(cardInput(next, "회사명을 입력해주세요.").value).toBe(
        "두번째회사",
      );
      expect(page.forbiddenClicks()).toEqual([]);
    } finally {
      vi.useRealTimers();
    }
  });

  it("never overwrites a value and checks the page maxLength", async () => {
    mountV1Step2();
    const c = appendCard("직장경력");
    cardNamed(c, "department").value = "기존부서";
    expect(await write("hplace.v1.career.0.department", "합성부서")).toBe(
      "failed",
    );
    expect(cardNamed(c, "department").value).toBe("기존부서");
    expect(
      await write("hplace.v1.career.0.assignedTask", "가".repeat(101)),
    ).toBe("failed");
    expect(cardNamed(c, "assignedTask").value).toBe("");
    // The applicant's own non-default choice is an existing value.
    cardToggle(c, "근무기간", "퇴사").click();
    expect(await write("hplace.v1.career.0.workingStatus", "재직중")).toBe(
      "failed",
    );
    expect(cardSelected(c, "근무기간")).toEqual(["퇴사"]);
  });

  it("runs 재직중/퇴사 as a stage-1 driver that unlocks 퇴사일", async () => {
    mountV1Step2();
    const c = appendCard("직장경력");
    const { handle, item } = itemFor(
      "hplace.v1.career.0.workingStatus",
      "퇴사",
    );
    const adapter = getWorkflowAdapter(document);
    expect(adapter.isStateDriver(item, handle.candidate.domName)).toBe(true);
    expect(adapter.stateDriverStage?.(item, handle)).toBe(1);
    const signal = new AbortController().signal;
    expect(
      await adapter.executeStateDriver!(document, handle, item, signal),
    ).toBe(true);
    expect(
      await adapter.settleStateDriver!(document, handle, undefined, {
        item,
        signal,
      }),
    ).toBe(true);
    expect(cardInput(c, "퇴사일").disabled).toBe(false);
    expect(await write("hplace.v1.career.0.leavingDate", "2020-12-31")).toBe(
      "written",
    );
  });

  it("writes a GPA only as a score and scale pair", () => {
    mountV1Step2();
    appendCard("대학교");
    const score = itemFor("hplace.v1.college.0.score", "3.8");
    const scale = itemFor("hplace.v1.college.0.perfectScore", "4.5");
    const registry = collectFieldsSnapshot(document).registry;
    // Same collection order: the candidate IDs are stable across snapshots.
    const ids = (items: ReviewPlanItem[]) =>
      new Set(items.map((i) => i.candidateId));
    expect(
      v1HistoryGpaBlocked([score.item], registry, ids([score.item])),
    ).toEqual(new Set([score.item.candidateId]));
    expect(
      v1HistoryGpaBlocked(
        [scale.item, score.item],
        registry,
        ids([scale.item, score.item]),
      ),
    ).toEqual(new Set());
    const high = { ...score.item, profileValue: "4.8" };
    expect(
      v1HistoryGpaBlocked(
        [scale.item, high],
        registry,
        ids([scale.item, high]),
      ),
    ).toEqual(new Set([scale.item.candidateId, high.candidateId]));
  });
});

function itemsFor(entries: [string, string][]) {
  const snapshot = collectFieldsSnapshot(document);
  const fields = snapshot.request.sections.flatMap((s) => s.fields);
  const items = entries.map(([name, value]) => {
    const field = fields.find((f) => f.domName === name);
    if (!field) throw new Error(`not collected: ${name}`);
    const analysis = v1HistoryAnalysis({
      ...snapshot.request,
      sections: [{ sectionId: "hplace-v1-history", fields: [field] }],
    }).fields[0];
    return {
      candidateId: field.candidateId,
      fieldLabel: field.displayName ?? name,
      profileValue: value,
      currentValue: "",
      previewValue: value,
      status:
        "autofillPolicy" in analysis &&
        analysis.autofillPolicy === "CONDITIONAL"
          ? "needs-review"
          : "available",
      selected: true,
      disabled: false,
      revealed: false,
      analysis,
    } as unknown as ReviewPlanItem;
  });
  return { registry: snapshot.registry, items };
}

/** Runs a search field as the workflow does: stage-1 driver, then its settle. */
async function drive(name: string, value: string) {
  const { handle, item } = itemFor(name, value);
  const adapter = getWorkflowAdapter(document);
  const signal = new AbortController().signal;
  const codes: string[] = [];
  expect(adapter.isStateDriver(item, name)).toBe(true);
  expect(adapter.stateDriverStage?.(item, handle)).toBe(1);
  const ok = await adapter.executeStateDriver!(
    document,
    handle,
    item,
    signal,
    (code) => codes.push(code),
  );
  const settled =
    ok &&
    (await adapter.settleStateDriver!(document, handle, undefined, {
      item,
      signal,
    }));
  return { ok, settled, codes };
}

describe("v1 step 2 school and major search", () => {
  it("sends open search inputs and keeps the rest of a row after a pick", () => {
    mountV1Step2();
    const hs = appendCard("고등학교");
    const u0 = appendCard("대학교");
    expect(names()).toEqual(
      expect.arrayContaining([
        "hplace.v1.highschool.0.academyName",
        "hplace.v1.college.0.academyName",
      ]),
    );
    expect(names()).not.toContain("hplace.v1.college.0.major0.majorName");
    appendMajor(u0);
    expect(names()).toContain("hplace.v1.college.0.major0.majorName");
    pickChip(hs, "학교정보", "합성고등학교");
    pickChip(u0, "전공", "합성공학");
    const after = names();
    expect(after).not.toContain("hplace.v1.highschool.0.academyName");
    expect(after).not.toContain("hplace.v1.college.0.major0.majorName");
    expect(after).toEqual(
      expect.arrayContaining([
        "hplace.v1.highschool.0.locationCode",
        "hplace.v1.highschool.0.dayOrNight",
        "hplace.v1.college.0.academyName",
      ]),
    );
  });

  it("picks the single exact row and verifies the chip", async () => {
    const page = mountV1Step2();
    const u0 = appendCard("대학교");
    const r = await driveOnFakeTimers(
      "hplace.v1.college.0.academyName",
      "합성대학교",
    );
    expect(r).toEqual({ ok: true, settled: true, codes: [] });
    expect(chipText(u0, "학교정보")).toEqual(["합성대학교"]);
    expect(searchInput(u0, "학교정보")).toBeNull();
    expect(page.searchQueries()).toEqual(["합성대학교"]);
    expect(document.querySelector("#dropdown-body")).toBeNull();
    expect(page.forbiddenClicks()).toEqual([]);
  });

  it.each([
    ["없는학교", "SEARCH_NO_EXACT_MATCH"],
    ["동명학교", "SEARCH_AMBIGUOUS"],
    ["목록없음", "SEARCH_TIMEOUT"],
  ])(
    "leaves %s unpicked, cleared and closed (%s)",
    async (query, code) => {
      const page = mountV1Step2();
      const hs = appendCard("고등학교");
      const r = await driveOnFakeTimers(
        "hplace.v1.highschool.0.academyName",
        query,
      );
      expect(r).toEqual({ ok: false, settled: false, codes: [code] });
      expect(searchInput(hs, "학교정보")!.value).toBe("");
      expect(chipText(hs, "학교정보")).toEqual([]);
      expect(document.querySelector("#dropdown-body")).toBeNull();
      // One search, then the clear: never a second query.
      expect(page.searchQueries()).toEqual([query, ""]);
      expect(page.forbiddenClicks()).toEqual([]);
    },
    15_000,
  );

  it("searches a major in its own card while another card's list is open", async () => {
    // Fake timers: the other card's list is shown on the page's own timeline.
    vi.useFakeTimers();
    try {
      const page = mountV1Step2();
      const u0 = appendCard("대학교");
      const u1 = appendCard("대학교");
      appendMajor(u0);
      appendMajor(u1);
      const other = searchInput(u0, "전공")!;
      other.value = "합성공학";
      other.dispatchEvent(new Event("input", { bubbles: true }));
      await vi.advanceTimersByTimeAsync(500);
      expect(
        cardRow(u0, "전공").querySelector("#dropdown-body li"),
      ).not.toBeNull();
      const r = await driveOnFakeTimers(
        "hplace.v1.college.1.major0.majorName",
        "합성경영",
      );
      expect(r).toEqual({ ok: true, settled: true, codes: [] });
      expect(chipText(u1, "전공")).toEqual(["합성경영"]);
      expect(searchInput(u1, "전공")).toBeNull();
      expect(other.value).toBe("합성공학");
      expect(page.searchQueries()).toEqual(["합성공학", "합성경영"]);
      expect(page.forbiddenClicks()).toEqual([]);
    } finally {
      vi.useRealTimers();
    }
  });

  it("reports an existing chip: same name kept, a different one as a conflict", () => {
    const page = mountV1Step2();
    const u0 = appendCard("대학교");
    const u1 = appendCard("대학교");
    pickChip(u0, "학교정보", "합성대학교");
    pickChip(u1, "학교정보", "다른대학교");
    const snapshot = collectFieldsSnapshot(document);
    const sent = snapshot.request.sections.flatMap((s) =>
      s.fields.map((f) => f.domName),
    );
    expect(sent.some((n) => n?.endsWith("academyName"))).toBe(false);
    const rows = hplaceUnverifiedRows(
      document,
      snapshot.request,
      v1HistoryProfile(),
    ).filter((row) => row.fieldLabel === "학교명");
    expect(rows).toHaveLength(1);
    expect(rows[0]).toMatchObject({
      status: "conflict",
      currentValue: "다른대학교",
      profileValue: "합성전문대학",
      selected: false,
    });
    expect(page.searchQueries()).toEqual([]);
  });
});

/** One entry per level: a card is matched to an entry only when they pair up. */
function oneEntryEach() {
  const profile = v1HistoryProfile();
  profile.education = profile.education.filter(({ id }) => id !== "univ-2");
  profile.careers = profile.careers.slice(0, 1);
  return profile;
}

/** The page reviewed and reported by the real review and result functions. */
function review(profile = oneEntryEach()) {
  const { request, registry } = collectFieldsSnapshot(document);
  const plan = buildReviewPlan({
    analysis: v1HistoryAnalysis(request),
    profile,
    registry,
  });
  const items = [
    ...plan.items,
    ...hplaceUnverifiedRows(document, request, profile),
  ];
  const fields = request.sections.flatMap((s) => s.fields);
  return {
    itemOf: (name: string) => {
      const id = fields.find((f) => f.domName === name)?.candidateId;
      return items.find((item) => item.candidateId === id);
    },
    pending: buildResultModel({
      reviewItems: items,
      results: [],
      profile,
    }).pending.map(({ item, reason }) => [item?.fieldLabel, reason]),
  };
}

describe("v1 step 2 대학교 소재지 (CF-602)", () => {
  const name = "hplace.v1.college.0.locationCode";
  const openCard = (shown?: string) => {
    mountV1Step2();
    const region = cardDropdown(appendCard("대학교"), "region");
    region.disabled = false;
    if (shown) region.textContent = shown;
    return region;
  };

  it("keeps a 소재지 already chosen and reports the difference", async () => {
    const region = openCard("부산");
    const { itemOf, pending } = review();
    expect(itemOf(name)).toMatchObject({
      status: "conflict",
      currentValue: "부산",
      profileValue: "서울",
    });
    expect(pending).toContainEqual(["학교 소재지", "기존 값과 다름"]);
    expect(await write(name, "서울")).toBe("failed");
    expect(region.textContent).toBe("부산");
  });

  it("reports a region the page does not list", () => {
    openCard();
    const profile = oneEntryEach();
    profile.education[1].values.schoolRegion = "region:overseas";
    const { itemOf, pending } = review(profile);
    expect(itemOf(name)?.status).toBe("unavailable");
    expect(pending.map(([label]) => label)).toContain("학교 소재지");
  });
});

describe("v1 step 2 pair and status rules", () => {
  it("clears a typed score when its scale cannot be chosen", async () => {
    const page = mountV1Step2();
    const u0 = appendCard("대학교");
    page.dropOption("scale", "4.5");
    const { registry, items } = itemsFor([
      ["hplace.v1.college.0.score", "3.8"],
      ["hplace.v1.college.0.perfectScore", "4.5"],
    ]);
    const results = await executeApprovedWritesAfterPageSettles({
      items,
      approvedCandidateIds: new Set(items.map((i) => i.candidateId)),
      registry,
      document,
    });
    expect(results.map((r) => r.status)).toEqual(["skipped", "skipped"]);
    expect(cardNamed(u0, "collegeGrade.score").value).toBe("");
    expect(cardDropdown(u0, "scale").textContent).toBe("만점기준");
    expect(document.querySelector("#dropdown-body")).toBeNull();
  });

  it.each([
    ["3.7", "available", "written"],
    ["3.8", "conflict", "failed"],
  ])(
    "reads a 평점 %s on the page against the profile's 3.70 as %s",
    async (shown, status, result) => {
      mountV1Step2();
      const score = cardNamed(appendCard("대학교"), "collegeGrade.score");
      score.value = shown;
      const profile = oneEntryEach();
      profile.education[1].values.gpaScore = "3.70";
      const name = "hplace.v1.college.0.score";
      expect(review(profile).itemOf(name)?.status).toBe(status);
      expect(await write(name, "3.70")).toBe(result);
      expect(score.value).toBe(shown);
    },
  );

  it("writes the score and the scale together", async () => {
    mountV1Step2();
    const u0 = appendCard("대학교");
    const { registry, items } = itemsFor([
      ["hplace.v1.college.0.score", "3.8"],
      ["hplace.v1.college.0.perfectScore", "4.5"],
    ]);
    const results = await executeApprovedWritesAfterPageSettles({
      items,
      approvedCandidateIds: new Set(items.map((i) => i.candidateId)),
      registry,
      document,
    });
    expect(results.map((r) => r.status)).toEqual(["written", "written"]);
    expect(cardNamed(u0, "collegeGrade.score").value).toBe("3.8");
    expect(cardDropdown(u0, "scale").textContent).toBe("4.5");
  });

  it("does not write 퇴사일 unless the profile status is 퇴사", async () => {
    vi.useFakeTimers();
    try {
      mountV1Step2();
      const c = appendCard("직장경력");
      // The applicant chose 퇴사; no profile status was applied this run.
      cardToggle(c, "근무기간", "퇴사").click();
      await vi.runAllTimersAsync();
      expect(cardInput(c, "퇴사일").disabled).toBe(false);
      const result = write("hplace.v1.career.0.leavingDate", "2020-12-31");
      await vi.runAllTimersAsync();
      expect(await result).toBe("failed");
      expect(cardInput(c, "퇴사일").value).toBe("");
    } finally {
      vi.useRealTimers();
    }
  });
});

describe("v1 step 2 page defaults and diagnostics", () => {
  it("replaces only the measured fresh-card defaults", async () => {
    mountV1Step2();
    const u0 = appendCard("대학교");
    const c = appendCard("직장경력");
    expect(cardSelected(u0, "학위구분")).toEqual(["학사"]);
    expect(cardSelected(u0, "졸업구분")).toEqual(["졸업"]);
    expect(cardSelected(u0, "입학구분")).toEqual(["입학"]);
    expect(cardSelected(c, "근무기간")).toEqual(["재직중"]);
    const adapter = getWorkflowAdapter(document);
    const degree = itemFor("hplace.v1.college.0.degreeTypeCode", "전문학사");
    expect(
      adapter.prefersProfileValue?.(degree.handle, degree.item.analysis!),
    ).toBe(true);
    expect(await writeV1History(degree.handle, degree.item, () => true)).toBe(
      "written",
    );
    expect(cardSelected(u0, "학위구분")).toEqual(["전문학사"]);
    // 전문학사 is not the page default: now it is an existing value.
    const back = itemFor("hplace.v1.college.0.degreeTypeCode", "학사");
    expect(
      adapter.prefersProfileValue?.(back.handle, back.item.analysis!),
    ).toBe(false);
    expect(await writeV1History(back.handle, back.item, () => true)).toBe(
      "failed",
    );
    expect(cardSelected(u0, "학위구분")).toEqual(["전문학사"]);
    // The same value as the default is kept, not a conflict.
    expect(await write("hplace.v1.college.0.entranceTypeCode", "입학")).toBe(
      "written",
    );
  });

  it("logs every step-2 write that is not written, value-free", async () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      mountV1Step2();
      appendCard("고등학교");
      appendCard("대학교");
      await write("hplace.v1.college.0.entranceDate", "2009-03");
      await write("hplace.v1.highschool.0.graduationTypeCode", "수료");
      await driveOnFakeTimers("hplace.v1.highschool.0.academyName", "없는학교");
      const lines = log.mock.calls.map(([line]) => String(line));
      expect(lines).toEqual(
        expect.arrayContaining([
          // A month-only date is typed as YYYY.MM; this full-day page drops it.
          "[CareerForm] skip stage=write key=hplace.v1.college.0.entranceDate reason=control-shape detail=v1-history-value-not-kept",
          "[CareerForm] skip stage=write key=hplace.v1.highschool.0.graduationTypeCode reason=option-mismatch detail=v1-history-option-unmatched",
          expect.stringMatching(
            /^\[CareerForm\] skip stage=write key=hplace\.v1\.highschool\.0\.academyName reason=result-not-unique detail=v1-history-search-ms\d+-li\d+-regno-textno-branch-no-exact-match failureCode=SEARCH_NO_EXACT_MATCH$/,
          ),
        ]),
      );
      for (const line of lines) expect(line).not.toMatch(/없는학교|2009|수료/);
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });
});

describe("v1 step 2 with the real backend analyses", () => {
  it.each([
    ["hplace.v1.career.0.company", "합성회사"],
    ["hplace.v1.highschool.0.locationCode", "서울"],
    ["hplace.v1.highschool.0.dayOrNight", "야간"],
    ["hplace.v1.highschool.0.graduationTypeCode", "졸업예정"],
    ["hplace.v1.college.0.degreeTypeCode", "전문학사"],
    ["hplace.v1.college.0.graduationTypeCode", "졸업예정"],
    ["hplace.v1.college.0.entranceTypeCode", "편입"],
  ])("writes the CONDITIONAL field %s", async (name, value) => {
    mountV1Step2();
    appendCard("고등학교");
    appendCard("대학교");
    appendCard("직장경력");
    const { item } = itemFor(name, value);
    expect(item.analysis?.autofillPolicy).toBe("CONDITIONAL");
    expect(item.status).toBe("needs-review");
    expect(await write(name, value)).toBe("written");
  });

  it("keeps a CONDITIONAL default that equals the profile as written", async () => {
    mountV1Step2();
    const hs = appendCard("고등학교");
    expect(
      await write("hplace.v1.highschool.0.graduationTypeCode", "졸업"),
    ).toBe("written");
    expect(await write("hplace.v1.highschool.0.dayOrNight", "주간")).toBe(
      "written",
    );
    expect(cardSelected(hs, "졸업구분")).toEqual(["졸업"]);
  });

  it("names the failing approval condition in the diagnostic, value-free", async () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      mountV1Step2();
      appendCard("대학교");
      const { handle, item } = itemFor(
        "hplace.v1.college.0.degreeTypeCode",
        "전문학사",
      );
      const blocked = {
        ...item,
        analysis: { ...item.analysis!, interactionStatus: "BLOCKED" },
      } as ReviewPlanItem;
      expect(await writeV1History(handle, blocked, () => true)).toBe("failed");
      expect(log.mock.calls.map(([l]) => String(l))).toContain(
        "[CareerForm] skip stage=write key=hplace.v1.college.0.degreeTypeCode reason=blocked detail=v1-history-not-approved-interaction-BLOCKED-policy-CONDITIONAL-binding-LOOKUP-status-needs-review-value-yes",
      );
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });
});

describe("v1 step 2 회사명 row (CF-594)", () => {
  const companyInput = (c: Element) =>
    cardRow(c, "회사명").querySelector<HTMLInputElement>("input")!;

  const companyReport = () =>
    hplaceUnverifiedRows(
      document,
      collectFieldsSnapshot(document).request,
      v1HistoryProfile(),
    )
      .filter((r) => r.fieldLabel === "회사명")
      .map((r) => [r.status, r.failureCode]);

  it.each(["회사명을 검색해주세요.", "회사명을 입력해주세요."])(
    "writes 회사명 whatever placeholder the tenant shows (%s)",
    async (placeholder) => {
      // Fake timers: the writer's quiet wait for suggestions (1.5 s) runs in
      // order, never by a wall-clock margin.
      vi.useFakeTimers();
      try {
        const page = mountV1Step2();
        const c = appendCard("직장경력");
        companyInput(c).placeholder = placeholder;
        expect(names()).toContain("hplace.v1.career.0.company");
        const written = write("hplace.v1.career.0.company", "합성회사");
        await vi.runAllTimersAsync();
        expect(await written).toBe("written");
        expect(companyInput(c).value).toBe("합성회사");
        expect(c.querySelector("#dropdown-body")).toBeNull();
        expect(page.forbiddenClicks()).toEqual([]);
        expect(v1HistoryMalformed(document)).toEqual([]);
        expect(companyReport()).toEqual([]);
      } finally {
        vi.useRealTimers();
      }
    },
  );

  it.each([
    ["no input", (row: Element) => row.querySelector("input")!.remove()],
    [
      "two inputs",
      (row: Element) =>
        row
          .querySelector("input")!
          .insertAdjacentHTML("afterend", '<input type="text">'),
    ],
  ])(
    "writes nothing and reports 회사명 as 입력 불가 when its row holds %s",
    (_shape, reshape) => {
      mountV1Step2();
      const c = appendCard("직장경력");
      reshape(cardRow(c, "회사명"));
      expect(names()).not.toContain("hplace.v1.career.0.company");
      // The other fields of the card are still collected.
      expect(names()).toContain("hplace.v1.career.0.department");
      expect(v1HistoryMalformed(document)).toEqual([
        { group: "career", index: 0, field: "company" },
      ]);
      expect(companyReport()).toEqual([
        ["unavailable", "STRUCTURE_UNVERIFIED"],
      ]);
      for (const input of cardRow(c, "회사명").querySelectorAll("input"))
        expect(input.value).toBe("");
    },
  );

  it("keeps a 회사명 already on the page whatever its placeholder", async () => {
    mountV1Step2();
    const c = appendCard("직장경력");
    companyInput(c).placeholder = "회사명을 검색해주세요.";
    companyInput(c).value = "기존회사";
    expect(await write("hplace.v1.career.0.company", "합성회사")).toBe(
      "failed",
    );
    expect(companyInput(c).value).toBe("기존회사");
  });
});

describe("v1 step 2 university and major search widgets", () => {
  it("waits past a transient register row (held 600 ms) for the long, scroll-wrapped results", async () => {
    const page = mountV1Step2();
    page.slowCatalog();
    // The transient register row (held 600 ms) is never pressed.
    const u0 = appendCard("대학교");
    const r = await driveOnFakeTimers(
      "hplace.v1.college.0.academyName",
      "합성대학교",
    );
    expect(r).toEqual({ ok: true, settled: true, codes: [] });
    expect(chipText(u0, "학교정보")).toEqual(["합성대학교"]);
    expect(page.searchQueries()).toEqual(["합성대학교"]);
    expect(page.registerClicks()).toBe(0);
    expect(document.querySelector("#dropdown-body")).toBeNull();
  });

  it("does the same for the major sub-row next to its disabled inputs", async () => {
    mountV1Step2();
    const u0 = appendCard("대학교");
    appendMajor(u0);
    const r = await driveOnFakeTimers(
      "hplace.v1.college.0.major0.majorName",
      "합성공학",
    );
    expect(r).toEqual({ ok: true, settled: true, codes: [] });
    expect(chipText(u0, "전공")).toEqual(["합성공학"]);
  });

  it("names the row shape it could not verify, value-free", async () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      const page = mountV1Step2();
      const u0 = appendCard("대학교");
      const r = await driveOnFakeTimers(
        "hplace.v1.college.0.academyName",
        "구조다름",
      );
      expect(r).toEqual({
        ok: false,
        settled: false,
        codes: ["SEARCH_FORM_UNVERIFIED"],
      });
      expect(log.mock.calls.map(([l]) => String(l))).toEqual(
        expect.arrayContaining([
          expect.stringMatching(
            /^\[CareerForm\] skip stage=write key=hplace\.v1\.college\.0\.academyName reason=control-shape detail=v1-history-search-rows-li1-button2-span0-span0-answered-yes-ms\d+-li1-regno-textno-branch-rows failureCode=SEARCH_FORM_UNVERIFIED$/,
          ),
        ]),
      );
      expect(searchInput(u0, "학교정보")!.value).toBe("");
      expect(document.querySelector("#dropdown-body")).toBeNull();
      expect(page.forbiddenClicks()).toEqual([]);
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });

  it("confirms a written search field by the chip that replaced its input", async () => {
    mountV1Step2();
    appendCard("대학교");
    const { registry, items } = itemsFor([
      ["hplace.v1.college.0.academyName", "합성대학교"],
    ]);
    const [item] = items;
    const lookup = registry.lookupField(item.candidateId);
    if (!("handle" in lookup)) throw new Error("no handle");
    const signal = new AbortController().signal;
    expect(
      await getWorkflowAdapter(document).executeStateDriver!(
        document,
        lookup.handle,
        item,
        signal,
      ),
    ).toBe(true);
    const tracker = createProgressTracker();
    const [entry] = tracker.record(item, written(item.candidateId), registry);
    expect(tracker.progressStateFor(entry.id)).toBe(true);
  });
});

describe("v1 step 2 register row (no catalog match: pressed by decision)", () => {
  // Its elapsed-time assertions read the same fake clock as the writer.
  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });
  it.each([
    ["hplace.v1.college.0.academyName", "학교정보"],
    ["hplace.v1.college.0.major0.majorName", "전공"],
  ])(
    "presses 등록하기 once for %s and verifies the chip",
    async (name, title) => {
      setAutofillDebugEnabled(true);
      const log = vi.spyOn(console, "info").mockImplementation(() => {});
      try {
        const page = mountV1Step2();
        const u0 = appendCard("대학교");
        appendMajor(u0);
        const started = Date.now();
        const r = await driveOnFakeTimers(name, "목록에없는이름");
        expect(r).toEqual({ ok: true, settled: true, codes: [] });
        expect(Date.now() - started).toBeGreaterThanOrEqual(1000);
        expect(page.registerClicks()).toBe(1);
        expect(chipText(u0, title)).toEqual(["목록에없는이름"]);
        expect(searchInput(u0, title)).toBeNull();
        expect(page.searchQueries()).toEqual(["목록에없는이름"]);
        expect(page.forbiddenClicks()).toEqual([]);
        const lines = log.mock.calls.map(([l]) => String(l));
        expect(lines).toContain(
          `[CareerForm] skip stage=write key=${name} reason=unselected detail=v1-history-search-registered`,
        );
        for (const line of lines) expect(line).not.toMatch(/목록에없는이름/);
      } finally {
        setAutofillDebugEnabled(false);
        log.mockRestore();
      }
    },
  );

  it.each([
    ["다른등록", "search-register-other-name"],
    ["섞인목록", "search-register-mixed"],
  ])("never presses a register row for %s", async (query, detail) => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      const page = mountV1Step2();
      const u0 = appendCard("대학교");
      const r = await driveOnFakeTimers(
        "hplace.v1.college.0.academyName",
        query,
      );
      expect(r).toEqual({
        ok: false,
        settled: false,
        codes: ["SEARCH_FORM_UNVERIFIED"],
      });
      expect(page.registerClicks()).toBe(0);
      expect(searchInput(u0, "학교정보")!.value).toBe("");
      expect(document.querySelector("#dropdown-body")).toBeNull();
      expect(log.mock.calls.map(([l]) => String(l))).toEqual(
        expect.arrayContaining([
          expect.stringMatching(
            new RegExp(
              `^\\[CareerForm\\] skip stage=write key=hplace\\.v1\\.college\\.0\\.academyName reason=control-shape detail=v1-history-${detail}-ms\\d+-li\\d+-reg(yes|no)-text(yes|no)-branch-[a-z-]+ failureCode=SEARCH_FORM_UNVERIFIED$`,
            ),
          ),
        ]),
      );
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });

  it("reports a register press whose chip shows another name as unverified", async () => {
    const page = mountV1Step2();
    appendCard("대학교");
    page.registerChip("엉뚱한이름");
    const r = await driveOnFakeTimers(
      "hplace.v1.college.0.academyName",
      "목록에없는이름",
    );
    expect(r).toEqual({
      ok: false,
      settled: false,
      codes: ["SEARCH_SELECTION_UNVERIFIED"],
    });
    expect(page.registerClicks()).toBe(1);
  });
});

const searchLevels = [
  [
    "고등학교",
    "hplace.v1.highschool.0.academyName",
    "학교정보",
    "합성고등학교",
  ],
  ["대학교", "hplace.v1.college.0.academyName", "학교정보", "합성대학교"],
  [
    "대학원",
    "hplace.v1.graduateSchool.0.academyName",
    "학교정보",
    "합성대학원",
  ],
  ["대학교", "hplace.v1.college.0.major0.majorName", "전공", "합성공학"],
] as const;

/**
 * drive() on fake timers: the page's search timeline and the writer's polls
 * run in exact order, never by load margins (uses the caller's fake timers
 * when they are already on).
 */
async function driveOnFakeTimers(name: string, value: string) {
  const own = !vi.isFakeTimers();
  if (own) vi.useFakeTimers();
  try {
    const run = drive(name, value);
    await vi.runAllTimersAsync();
    return await run;
  } finally {
    if (own) vi.useRealTimers();
  }
}

describe("v1 step 2 search with a slow catalog", () => {
  // Fake timers: the page's timeline (transient row, empty list, final
  // list) and the writer's polls run in exact order, never by load margins.
  beforeEach(() => {
    vi.useFakeTimers();
  });
  afterEach(() => {
    vi.useRealTimers();
  });
  it.each(
    searchLevels.flatMap((l) => [600, 900].map((ms) => [...l, ms] as const)),
  )(
    "%s %s: picks the real row after a transient register row held %s/%s ms (%i)",
    async (level, name, title, value, ms) => {
      const page = mountV1Step2();
      page.slowCatalog(ms);
      const c = appendCard(level);
      if (title === "전공") appendMajor(c);
      const r = await driveOnFakeTimers(name, value);
      expect(r).toEqual({ ok: true, settled: true, codes: [] });
      expect(chipText(c, title)).toEqual([value]);
      expect(page.registerClicks()).toBe(0);
    },
    15_000,
  );

  it("never presses the transient register row across a main-thread pause", async () => {
    const page = mountV1Step2();
    // A 1.5 s pause while the transient row shows: no page update runs
    // during it, the clock jumps past both time thresholds.
    page.afterTransientRegister(() => {
      // After the writer has seen the row once: the next reading is the
      // first after the pause.
      setTimeout(() => vi.setSystemTime(Date.now() + 1500), 30);
    });
    const hs = appendCard("고등학교");
    expect(
      await driveOnFakeTimers(
        "hplace.v1.highschool.0.academyName",
        "합성고등학교",
      ),
    ).toEqual({ ok: true, settled: true, codes: [] });
    expect(page.registerClicks()).toBe(0);
    expect(chipText(hs, "학교정보")).toEqual(["합성고등학교"]);
  });

  it.each(searchLevels)(
    "%s %s: presses the final register row only after 1000 ms",
    async (level, name, title) => {
      const page = mountV1Step2();
      page.slowCatalog(900);
      const c = appendCard(level);
      if (title === "전공") appendMajor(c);
      const started = Date.now();
      const r = await driveOnFakeTimers(name, "목록에없는이름");
      expect(r).toEqual({ ok: true, settled: true, codes: [] });
      expect(Date.now() - started).toBeGreaterThanOrEqual(1000);
      expect(page.registerClicks()).toBe(1);
      expect(chipText(c, title)).toEqual(["목록에없는이름"]);
    },
    15_000,
  );

  it("never presses a register-like row quoted with other characters (fails closed)", async () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      const page = mountV1Step2();
      page.curlyRegisterQuotes();
      const hs = appendCard("고등학교");
      // The catalog answers after the transient row: the real row is picked.
      expect(
        await driveOnFakeTimers(
          "hplace.v1.highschool.0.academyName",
          "합성고등학교",
        ),
      ).toEqual({ ok: true, settled: true, codes: [] });
      expect(chipText(hs, "학교정보")).toEqual(["합성고등학교"]);
      // No catalog match: a register row whose text differs is not pressed.
      const u0 = appendCard("대학교");
      expect(
        await driveOnFakeTimers(
          "hplace.v1.college.0.academyName",
          "목록에없는이름",
        ),
      ).toEqual({
        ok: false,
        settled: false,
        codes: ["SEARCH_FORM_UNVERIFIED"],
      });
      expect(page.registerClicks()).toBe(0);
      expect(searchInput(u0, "학교정보")!.value).toBe("");
      const lines = log.mock.calls.map(([l]) => String(l));
      expect(lines).toEqual(
        expect.arrayContaining([
          expect.stringMatching(
            /^\[CareerForm\] skip stage=write key=hplace\.v1\.college\.0\.academyName reason=control-shape detail=v1-history-search-rows-\S+-ms\d+-li1-regno-textno-branch-rows failureCode=SEARCH_FORM_UNVERIFIED$/,
          ),
        ]),
      );
      for (const line of lines) expect(line).not.toMatch(/목록에없는이름|합성/);
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });
});

describe("v1 step 2 register row, live DOM", () => {
  it("recognises 등록하기 outside the quoted-name span (three text nodes)", () => {
    mountV1Step2();
    const li = document.createElement("li");
    li.innerHTML =
      '<button type="button"><span><div><svg><path></path><path></path></svg><span></span></div></span></button>';
    const label = li.querySelector("div > span")!;
    for (const part of ["'", "합성이름", "'"])
      label.append(document.createTextNode(part));
    label.after(document.createTextNode("등록하기"));
    expect(label.childNodes).toHaveLength(3);
    expect(label.textContent).not.toContain("등록하기");
    expect(isRegisterShape(li)).toBeTruthy();
    expect(isRegisterRow(li, "합성이름")).toBe(true);
    expect(isRegisterRow(li, "다른이름")).toBe(false);
    // 등록하기 anywhere else (here: a second button text) is not the register row.
    li.querySelector("button")!.append(document.createTextNode("x"));
    expect(isRegisterShape(li)).toBeFalsy();
  });
});

it("reports the locked controls of a line whose major was not picked", async () => {
  mountV1Step2();
  const u0 = appendCard("대학교");
  appendMajor(u0);
  const profile = v1HistoryProfile();
  const entry = profile.education.find((e) => e.sectionId === "university")!;
  Object.assign(entry.values, {
    majorName: "없는학교",
    majorField: "공학계열",
    attendanceType: "attendance:night",
  });
  const reported = () =>
    hplaceUnverifiedRows(
      document,
      collectFieldsSnapshot(document).request,
      profile,
    )
      .filter((r) => r.reason === V1_HISTORY_MAJOR_REASON)
      .map((r) => r.fieldLabel);
  expect(reported()).toEqual([]);
  const r = await driveOnFakeTimers(
    "hplace.v1.college.0.major0.majorName",
    "없는학교",
  );
  expect(r.codes).toEqual(["SEARCH_NO_EXACT_MATCH"]);
  expect(chipText(u0, "전공")).toEqual([]);
  expect(reported()).toEqual(["전공계열", "주간/야간"]);
});

describe("v1 step 2 major register press re-renders its sub-row", () => {
  it("verifies the chip in the 전공 row located again and counts the item written", async () => {
    const page = mountV1Step2();
    const u0 = appendCard("대학교");
    appendMajor(u0);
    const old = u0.querySelector(".x-major")!;
    const { registry, items } = itemsFor([
      ["hplace.v1.college.0.major0.majorName", "목록에없는이름"],
    ]);
    const [item] = items;
    const lookup = registry.lookupField(item.candidateId);
    if (!("handle" in lookup)) throw new Error("no handle");
    expect(
      await getWorkflowAdapter(document).executeStateDriver!(
        document,
        lookup.handle,
        item,
        new AbortController().signal,
      ),
    ).toBe(true);
    expect(old.isConnected).toBe(false);
    expect(page.registerClicks()).toBe(1);
    expect(chipText(u0, "전공")).toEqual(["목록에없는이름"]);
    // The next pass reads the same chip (kept, not "화면 구조 확인 불가").
    expect(v1HistoryChip(document, "college", 0, "major0.majorName")).toBe(
      "목록에없는이름",
    );
    expect(page.forbiddenClicks()).toEqual([]);
    const tracker = createProgressTracker();
    const [entry] = tracker.record(item, written(item.candidateId), registry);
    expect(tracker.progressStateFor(entry.id)).toBe(true);
  });
});

it("reads a major chip only as one chip widget in the 전공 row", async () => {
  mountV1Step2();
  const u0 = appendCard("대학교");
  appendMajor(u0);
  expect(
    await driveOnFakeTimers(
      "hplace.v1.college.0.major0.majorName",
      "목록에없는이름",
    ),
  ).toEqual({ ok: true, settled: true, codes: [] });
  const sub = u0.querySelector(".x-major")!;
  // Toggle labels and score/rank `p`s are not chips.
  expect(v1HistoryChip(document, "college", 0, "major0.majorName")).toBe(
    "목록에없는이름",
  );
  // A second chip widget (a second sub-row) rules the reading out.
  sub.insertAdjacentHTML(
    "beforeend",
    '<span data-review-key="second"><div><div><p>또하나</p><svg></svg></div></div></span>',
  );
  expect(v1HistoryChip(document, "college", 0, "major0.majorName")).toBe(
    undefined,
  );
});

describe("v1 step 2 경력기술서 / 포트폴리오 rows", () => {
  it("offers each row's 추가하기 with its entry count", () => {
    mountV1Step2();
    addAttachmentEntries({ 포트폴리오: true });
    const adds = v1HistoryAddActions(document).filter((a) =>
      /careerDescription|portfolio/.test(a.name),
    );
    expect(adds.map((a) => [a.name, a.count, a.element.textContent])).toEqual([
      ["hplace.v1.careerDescription.add", 0, "추가하기"],
      ["hplace.v1.portfolio.add", 1, "추가하기"],
    ]);
  });

  it("needs one entry exactly when a matching file or link is stored", () => {
    const profile = v1HistoryProfile();
    const career = "hplace.v1.careerDescription.add";
    const portfolio = "hplace.v1.portfolio.add";
    expect(v1HistoryProfileCount(career, profile, new Set(["resume"]))).toBe(1);
    expect(v1HistoryProfileCount(career, profile, new Set(["portfolio"]))).toBe(
      0,
    );
    expect(
      v1HistoryProfileCount(portfolio, profile, new Set(["portfolio"])),
    ).toBe(1);
    expect(v1HistoryProfileCount(portfolio, profile, new Set())).toBe(0);
    expect(v1HistoryProfileCount(portfolio, profile)).toBe(0);
  });

  it("leaves an added entry to the attachment feature: kind and URL box", () => {
    mountV1Step2();
    addAttachmentEntries({ 경력기술서: true, 포트폴리오: true });
    const fields = findAttachmentFields(
      document,
      getWorkflowAdapter(document).attachmentFieldHint,
    ).filter((f) => f.element.closest(".x-attachrow"));
    expect(
      fields.map((f) => [f.kind, f.label, f.urlInput?.name, f.blockedReason]),
    ).toEqual([
      [
        "resume",
        "경력기술서",
        "portfolioGroupAnswer.careerFile.0.url",
        undefined,
      ],
      [
        "portfolio",
        "포트폴리오",
        "portfolioGroupAnswer.portfolio.0.url",
        undefined,
      ],
    ]);
    // Without the adapter hint the generic walk cannot place them (the row
    // title is 9 levels above the file input, live and here).
    expect(
      findAttachmentFields(document)
        .filter((f) => f.element.closest(".x-attachrow"))
        .map((f) => f.kind),
    ).toEqual([undefined, undefined]);
  });
});

describe("v1 step 2 on a second tenant (k-step2-skeleton.json)", () => {
  it("recognises the page whatever the step nav labels read", () => {
    mountV1Step2("2", "k");
    expect(isV1HistoryPage(document)).toBe(true);
    expect(isUnsupportedHplace(document)).toBe(false);
  });

  it("accepts an add label with a required marker, in any child position", () => {
    mountV1Step2("2", "k");
    const [section] = collectPreparationSnapshot(document).request.sections;
    expect(section.actionCandidates.map((a) => a.domName)).toEqual([
      "hplace.v1.highschool.add",
      "hplace.v1.college.add",
      "hplace.v1.graduateSchool.add",
      "hplace.v1.career.add",
      "hplace.v1.careerDescription.add",
      "hplace.v1.portfolio.add",
    ]);
    appendCard("고등학교");
    expect(addControl("고등학교").matches('div[tabindex="0"]')).toBe(true);
    const hs = v1HistoryLevels(document).find((l) => l.group === "highschool");
    expect(hs?.status).toBe("ok");
    expect(hs?.cards).toHaveLength(1);
  });

  it("claims no level for a label with anything else after the name", () => {
    mountV1Step2();
    levelContainer("고등학교").querySelector(".x-addbtn p")!.textContent =
      "고등학교 (선택)";
    levelContainer("대학교").querySelector(".x-addbtn p")!.textContent =
      "대학교 **";
    const groups = v1HistoryLevels(document).map((l) => l.group);
    expect(groups).not.toContain("highschool");
    expect(groups).not.toContain("college");
    expect(groups).toContain("career");
  });

  it("recognises a 대학교 card that shows only some of the measured rows", () => {
    mountV1Step2("2", "k");
    appendCard("대학교");
    expect(
      v1HistoryLevels(document).find((l) => l.group === "college")?.status,
    ).toBe("ok");
    expect(names()).toEqual(
      expect.arrayContaining([
        "hplace.v1.college.0.academyName",
        "hplace.v1.college.0.degreeTypeCode",
        "hplace.v1.college.0.entranceDate",
        "hplace.v1.college.0.graduationTypeCode",
      ]),
    );
    expect(names()).not.toContain("hplace.v1.college.0.score");
  });

  it("skips a row no level measures and reports it as 입력 불가", () => {
    mountV1Step2();
    const u0 = appendCard("대학교");
    u0.querySelector(".x-body")!.insertAdjacentHTML(
      "afterbegin",
      '<div class="x-row"><span aria-hidden="true">합성항목</span><div><p>합성항목</p></div><div><input type="text" name="collegeGroupAnswers.0.synth"></div></div>',
    );
    expect(
      v1HistoryLevels(document).find((l) => l.group === "college")?.status,
    ).toBe("ok");
    expect(names()).toContain("hplace.v1.college.0.academyName");
    expect(names().some((n) => n?.includes("synth"))).toBe(false);
    expect(v1HistoryUnknownRows(document)).toEqual([
      { group: "college", index: 0, title: "합성항목" },
    ]);
    // Shown in the result although no profile field answers the row.
    const profile = v1HistoryProfile();
    const { pending } = buildResultModel({
      reviewItems: hplaceUnverifiedRows(
        document,
        collectFieldsSnapshot(document).request,
        profile,
      ),
      results: [],
      profile,
    });
    expect(
      pending.filter(({ item }) => item?.fieldLabel === "합성항목"),
    ).toMatchObject([
      {
        reason: "입력 못함",
        failureCode: "STRUCTURE_UNVERIFIED",
      },
    ]);
  });

  it("takes a card's level from its container, whatever the 학위구분 labels read", () => {
    mountV1Step2("2", "k", { collegeDegreeLabels: ["4년제", "2·3년제"] });
    appendCard("대학교");
    expect(
      v1HistoryLevels(document).find((l) => l.group === "college")?.status,
    ).toBe("ok");
    expect(names()).toContain("hplace.v1.college.0.academyName");
    // The unmatched toggle labels exclude that field only.
    expect(names()).not.toContain("hplace.v1.college.0.degreeTypeCode");
    expect(v1HistoryMalformed(document)).toContainEqual({
      group: "college",
      index: 0,
      field: "degreeTypeCode",
    });
  });

  it("takes a 대학원 card showing the 대학교 rows as 대학원 from its container", () => {
    mountV1Step2("2", "k");
    appendCard("대학원");
    expect(
      v1HistoryLevels(document).find((l) => l.group === "graduateSchool")
        ?.status,
    ).toBe("ok");
    expect(names()).toContain("hplace.v1.graduateSchool.0.degreeTypeCode");
    expect(
      v1HistoryLevels(document).find((l) => l.group === "college")?.cards,
    ).toHaveLength(0);
  });

  it("re-identifies the add after the first card: last, div[tabindex], no marker", () => {
    mountV1Step2("2", "k");
    appendCard("고등학교");
    const box = levelContainer("고등학교");
    expect(box.lastElementChild!.matches('div[tabindex="0"]')).toBe(true);
    expect(box.lastElementChild!.textContent).toBe("고등학교");
    const snapshot = collectPreparationSnapshot(document);
    const hs = snapshot.request.sections[0].actionCandidates.find(
      (a) => a.domName === "hplace.v1.highschool.add",
    )!;
    expect(snapshot.countRepeatableGroups(hs.candidateId)).toBe(1);
  });

  describe("퇴직사유 (CF-602)", () => {
    const name = "hplace.v1.career.0.retirementReason";
    const retiredCard = async () => {
      mountV1Step2("2", "k");
      const c = appendCard("직장경력");
      await drive("hplace.v1.career.0.workingStatus", "퇴사");
      return cardNamed(c, "retirementReason");
    };

    it("is read only while the card shows 퇴사", async () => {
      mountV1Step2("2", "k");
      appendCard("직장경력");
      expect(names()).toContain("hplace.v1.career.0.assignedTask");
      expect(names()).not.toContain(name);
      await retiredCard();
      expect(names()).toContain(name);
      expect(v1HistoryUnknownRows(document)).toEqual([]);
    });

    it("is not written under an applicant's own 퇴사", async () => {
      mountV1Step2("2", "k");
      const c = appendCard("직장경력");
      cardToggle(c, "근무기간", "퇴사").click();
      expect(await write(name, "합성 사유")).toBe("failed");
      expect(cardNamed(c, "retirementReason").value).toBe("");
    });

    it("keeps a reason already on the page", async () => {
      const input = await retiredCard();
      input.value = "기존 사유";
      expect(review().pending).toContainEqual(["퇴직사유", "기존 값과 다름"]);
      expect(await write(name, "합성 사유")).toBe("failed");
      expect(input.value).toBe("기존 사유");
    });

    it("reports a reason longer than the page accepts and writes nothing", async () => {
      const input = await retiredCard();
      const profile = oneEntryEach();
      profile.careers[0].values.terminationReason = "가".repeat(101);
      const { registry } = collectFieldsSnapshot(document);
      const item = { ...review(profile).itemOf(name)!, selected: true };
      expect(item.status).toBe("available");
      const results = await executeApprovedWritesAfterPageSettles({
        items: [item],
        approvedCandidateIds: new Set([item.candidateId]),
        registry,
        document,
      });
      expect(input.value).toBe("");
      expect(
        buildResultModel({ reviewItems: [item], results, profile }).pending,
      ).toMatchObject([{ id: item.candidateId, reason: "입력 못함" }]);
    });

    it("reports the row when its input is not found", async () => {
      const input = await retiredCard();
      input.remove();
      expect(names()).not.toContain(name);
      expect(review().pending).toContainEqual(["퇴직사유", "입력 못함"]);
    });
  });
});

describe("v1 step 2 second tenant, run 3 (live-step2-k-run3.out)", () => {
  it("counts a 포트폴리오 entry that has no URL input", () => {
    mountV1Step2("2", "k");
    addAttachmentEntries({ 포트폴리오: true });
    const portfolio = v1HistoryAddActions(document).find(
      (a) => a.name === "hplace.v1.portfolio.add",
    );
    expect(portfolio?.count).toBe(1);
  });

  it("never counts an entry whose text input carries another name", () => {
    mountV1Step2("2", "k");
    addAttachmentEntries({ 포트폴리오: true });
    document
      .querySelectorAll(".x-attachrow")[1]
      .querySelector(".x-entries")!
      .insertAdjacentHTML("beforeend", '<input type="text" name="other.url">');
    expect(
      v1HistoryAddActions(document).find(
        (a) => a.name === "hplace.v1.portfolio.add",
      )?.count,
    ).toBeUndefined();
  });

  it("takes a card whose rows sit in a wrapper, next to a button outside the rows", () => {
    // Assumed card internals (not measured): the live 대학교 card fails the
    // [head, body of rows] reading while its container is otherwise measured.
    mountV1Step2();
    const u0 = appendCard("대학교");
    const body = u0.querySelector(".x-body")!;
    const wrapper = document.createElement("div");
    for (const r of Array.from(body.children).filter((c) =>
      c.matches(".x-row"),
    ))
      wrapper.append(r);
    body.prepend(wrapper);
    body.insertAdjacentHTML(
      "beforeend",
      '<div class="x-help"><button type="button">합성도움말</button></div>',
    );
    expect(
      v1HistoryLevels(document).find((l) => l.group === "college")?.status,
    ).toBe("ok");
    expect(names()).toContain("hplace.v1.college.0.academyName");
  });

  it("still rejects a card with a data control outside its rows", () => {
    mountV1Step2();
    const u0 = appendCard("대학교");
    u0.querySelector(".x-body")!.insertAdjacentHTML(
      "beforeend",
      '<div><input type="text" name="collegeGroupAnswers.0.extra"></div>',
    );
    expect(
      v1HistoryLevels(document).find((l) => l.group === "college")?.status,
    ).toBe("malformed");
  });

  it("names the container child that fails, value-free", () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      mountV1Step2();
      appendCard("대학교");
      levelContainer("대학교").insertAdjacentHTML(
        "afterbegin",
        '<div class="x-odd"><input type="text" value="합성값"></div>',
      );
      // Diagnostics print inside a collection, as the live run does.
      collectPreparationSnapshot(document);
      const lines = log.mock.calls.map(([l]) => String(l));
      expect(lines).toEqual(
        expect.arrayContaining([
          expect.stringMatching(
            /^\[CareerForm\] skip stage=\w+ key=hplace\.v1\.college reason=control-shape detail=v1-history-level-container-child0-div1-in1-bt0-row0$/,
          ),
        ]),
      );
      for (const line of lines) expect(line).not.toMatch(/합성값/);
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });
});

describe("v1 step 2 second tenant, run 4 (live-step2-k-run4.out)", () => {
  it("counts a 전공 sub-row that carries no page-indexed name", () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    const major = () =>
      v1HistoryAddActions(document).find(
        (a) => a.name === "hplace.v1.college.0.major.add",
      );
    expect(major()?.count).toBe(0);
    appendMajor(u0);
    expect(major()?.count).toBe(1);
    expect(names()).toContain("hplace.v1.college.0.major0.majorName");
  });

  it("counts an unnamed 전공 line whose major is already picked", () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    appendMajor(u0);
    pickChip(u0, "전공", "합성공학");
    expect(
      v1HistoryAddActions(document).find(
        (a) => a.name === "hplace.v1.college.0.major.add",
      )?.count,
    ).toBe(1);
  });

  it("counts the measured 경력기술서 and 포트폴리오 entries", () => {
    mountV1Step2("2", "k");
    addAttachmentEntries({ 경력기술서: true, 포트폴리오: true });
    const counts = v1HistoryAddActions(document)
      .filter((a) => a.label)
      .map((a) => [a.name, a.count]);
    expect(counts).toEqual([
      ["hplace.v1.careerDescription.add", 1],
      ["hplace.v1.portfolio.add", 1],
    ]);
  });

  it("names every preparation stop in one value-free line", async () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      const page = mountV1Step2();
      page.stall("직장경력");
      const snapshot = collectPreparationSnapshot(document);
      const plans = v1HistoryPreparation(snapshot.request).preparationPlans;
      const career = snapshot.request.sections[0].actionCandidates.find(
        (a) => a.domName === "hplace.v1.career.add",
      )!;
      const view = (s: ReturnType<typeof collectPreparationSnapshot>) => ({
        registry: s.registry,
        isTargetSectionVisible: (id: string) => s.isSectionVisible(id),
        countRepeatableGroups: (plan: { actionCandidateId: string }) =>
          s.countRepeatableGroups(plan.actionCandidateId),
        repeatableGroupState: (plan: { actionCandidateId: string }) =>
          s.repeatableGroupState(plan.actionCandidateId),
      });
      const result = await executeApprovedPreparationPlans({
        document,
        approvedPlans: plans
          .filter((p) => p.actionCandidateId === career.candidateId)
          .map((plan) => ({ plan, approved: true, localItemCount: 1 })),
        initialSnapshot: view(snapshot),
        refreshSnapshot: async () => {
          await new Promise((resolve) => setTimeout(resolve, 0));
          return view(collectPreparationSnapshot(document));
        },
        countRepeatableGroups: (s, plan) =>
          s.countRepeatableGroups?.(plan) ?? -1,
      });
      expect(result).toMatchObject({
        status: "failed",
        reason: "group-count-not-incremented",
      });
      expect(log.mock.calls.map(([l]) => String(l))).toContain(
        "[CareerForm] stop stage=preparation key=hplace.v1.career.add reason=group-count-not-incremented detail=before0-after0",
      );
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });

  it("says why an add's count cannot be read, value-free", () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      mountV1Step2("2", "k");
      const u0 = appendCard("대학교");
      appendMajor(u0);
      cardRow(u0, "전공").insertAdjacentHTML(
        "beforeend",
        '<input type="text" name="collegeGroupAnswers.0.otherMajor.0.name" value="합성값">',
      );
      const snapshot = collectPreparationSnapshot(document);
      // Registered in add order: 4 card adds, 2 attachment rows, then majors.
      expect(snapshot.countRepeatableGroups("action-7")).toBeUndefined();
      const lines = log.mock.calls.map(([l]) => String(l));
      expect(lines).toContain(
        "[CareerForm] skip stage=prepare key=hplace.v1.college.0.major.add reason=control-shape detail=v1-history-count-undefined-major",
      );
      expect(lines.join("\n")).not.toMatch(/합성값/);
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });
});

describe("v1 step 2 second tenant, run 6 (k2-rows.txt)", () => {
  it("reads a picked school without review-key spans and reports no structure row", () => {
    mountV1Step2("2", "k");
    const hs = appendCard("고등학교");
    const u0 = appendCard("대학교");
    pickChip(hs, "학교정보", "합성고등학교");
    pickChip(u0, "학교정보", "합성대학교");
    expect(
      cardRow(u0, "학교정보").querySelector("span[data-review-key]"),
    ).toBeNull();
    expect(v1HistoryChip(document, "highschool", 0, "academyName")).toBe(
      "합성고등학교",
    );
    expect(v1HistoryChip(document, "college", 0, "academyName")).toBe(
      "합성대학교",
    );
    const rows = hplaceUnverifiedRows(
      document,
      collectFieldsSnapshot(document).request,
      v1HistoryProfile(),
    );
    expect(rows.filter((r) => r.fieldLabel === "학교명")).toEqual([]);
  });

  it("reads a picked major the same way", () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    appendMajor(u0);
    pickChip(u0, "전공", "합성공학");
    expect(v1HistoryChip(document, "college", 0, "major0.majorName")).toBe(
      "합성공학",
    );
  });

  it("reads no chip while two texts remain in the row", () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    pickChip(u0, "학교정보", "합성대학교");
    cardRow(u0, "학교정보").children[2].insertAdjacentHTML(
      "beforeend",
      "<p>합성다른값</p>",
    );
    expect(
      v1HistoryChip(document, "college", 0, "academyName"),
    ).toBeUndefined();
  });

  const writeBatch = (entries: [string, string][]) => {
    const { registry, items } = itemsFor(entries);
    return executeApprovedWritesAfterPageSettles({
      items,
      approvedCandidateIds: new Set(items.map((i) => i.candidateId)),
      registry,
      document,
    });
  };

  it("keeps an 입학일 the page cuts to its year and month as one written outcome", async () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    const results = await writeBatch([
      ["hplace.v1.college.0.entranceDate", "2009-03-02"],
      ["hplace.v1.college.0.graduationDate", "2013-02-20"],
    ]);
    expect(results.map((r) => r.status)).toEqual(["written", "written"]);
    expect(cardInput(u0, "입학일").value).toBe("2009.03");
    expect(cardInput(u0, "졸업일").value).toBe("2013.02");
  });

  it("writes a month-only profile date as YYYY.MM where the page keeps months", async () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    const results = await writeBatch([
      ["hplace.v1.college.0.entranceDate", "2009-03"],
    ]);
    expect(results.map((r) => r.status)).toEqual(["written"]);
    expect(cardInput(u0, "입학일").value).toBe("2009.03");
  });

  it("never accepts a different year or month", async () => {
    mountV1Step2("2", "k");
    const u0 = appendCard("대학교");
    const date = cardInput(u0, "입학일");
    date.addEventListener("blur", () =>
      queueMicrotask(() =>
        queueMicrotask(() => {
          date.value = "2009.04";
        }),
      ),
    );
    const results = await writeBatch([
      ["hplace.v1.college.0.entranceDate", "2009-03-02"],
    ]);
    expect(results.map((r) => r.status)).toEqual(["skipped"]);
  });

  it("reports a month-only date a full-day page drops", async () => {
    mountV1Step2();
    const u0 = appendCard("대학교");
    const results = await writeBatch([
      ["hplace.v1.college.0.entranceDate", "2009-03"],
    ]);
    expect(results.map((r) => r.status)).toEqual(["skipped"]);
    expect(cardInput(u0, "입학일").value).toBe("");
  });
});

describe("v1 step 2 picked-unread diagnostic (phase 8)", () => {
  it("names the shape when a picked 학교명 cannot be read, value-free", async () => {
    setAutofillDebugEnabled(true);
    const log = vi.spyOn(console, "info").mockImplementation(() => {});
    try {
      mountV1Step2("2", "k");
      const u0 = appendCard("대학교");
      const { registry, items } = itemsFor([
        ["hplace.v1.college.0.academyName", "합성대학교"],
      ]);
      const [item] = items;
      pickChip(u0, "학교정보", "합성대학교");
      cardRow(u0, "학교정보").children[2].insertAdjacentHTML(
        "beforeend",
        "<p>합성다른값</p>",
      );
      const { resultFieldState } =
        await import("../../workflow/result-field-state");
      expect(
        resultFieldState(registry, document, item.candidateId),
      ).toBeUndefined();
      const lines = log.mock.calls.map(([l]) => String(l));
      expect(lines).toEqual(
        expect.arrayContaining([
          expect.stringMatching(
            /^\[CareerForm\] skip stage=result key=hplace\.v1\.college\.0\.academyName reason=picked-unread detail=status-[a-z-]+-leaves\d+-nameblock(?:\d+|x)-parentInputs\d+-parentButtons\d+-svg\d+-blocks(?:\d+|x)-depth\d+-search\d+-rk\d+$/,
          ),
        ]),
      );
      for (const line of lines)
        expect(line).not.toMatch(/합성대학교|합성다른값/);
    } finally {
      setAutofillDebugEnabled(false);
      log.mockRestore();
    }
  });
});
