import { afterEach, describe, expect, it, vi } from "vitest";
import { createEmptyProfile, type Profile } from "../../profile/model";
import type { FieldsAnalyzeResponse } from "../api/types";
import { localWorkflowLog } from "../debug/local-workflow";
import {
  CandidateRegistry,
  createStructuralSignature,
} from "../dom/candidate-registry";
import { collectFieldsSnapshot } from "../dom/collect";
import {
  applyGenericGrade,
  type GenericFieldGrade,
} from "../generic/generic-analysis";
import { buildReviewPlan } from "./review-plan";
import {
  buildResultModel,
  unfilledCandidateIds,
} from "../workflow/result-model";

vi.mock("../debug/local-workflow", () => ({ localWorkflowLog: vi.fn() }));

function plan(
  entryCount: number,
  rowCount: number,
  indexed = true,
  grade: GenericFieldGrade = { grade: "AUTO" },
  grouped = true,
  singleRowEntryOffsets?: ReadonlyMap<string, number>,
) {
  const profile = createEmptyProfile();
  profile.certifications = Array.from({ length: entryCount }, (_, index) => ({
    id: `certificate-${index}`,
    sectionId: "certificate",
    values: {
      name: `Certificate ${index}`,
      issuer: `Issuer ${index}`,
      acquisitionDate: `202${index}-01-02`,
    },
  }));
  const registry = new CandidateRegistry();
  const fields: FieldsAnalyzeResponse["fields"] = [];
  for (let rowIndex = 0; rowIndex < rowCount; rowIndex += 1) {
    const row = document.createElement("div");
    row.dataset.repeatableGroup = "";
    document.body.append(row);
    for (const key of ["name", "issuer", "acquisitionDate"]) {
      const input = document.createElement("input");
      input.type = key === "acquisitionDate" ? "date" : "text";
      row.append(input);
      const candidateId = `${rowIndex}-${key}`;
      registry.registerField({
        kind: "field",
        candidateId,
        candidate: {
          candidateId,
          element: "input",
          control: "text",
          visibility: "visible",
          displayName: key,
        },
        elements: [input],
        optionElements: new Map(),
        sectionId: "certificates",
        ...(grouped ? { itemId: `row-${rowIndex}` } : {}),
        ...(grouped && indexed ? { itemIndex: rowIndex } : {}),
        signature: createStructuralSignature([input]),
      });
      fields.push({
        candidateId,
        matchType: "MATCH",
        valueBinding: {
          type: "DIRECT",
          profileFieldKey: `certifications.certificate.${key}`,
        },
        mappingStatus: "LLM_SUGGESTED",
        interactionStatus: "READY",
        autofillPolicy: "ALLOWED",
        writePlan: { command: "SET_TEXT" },
      });
    }
  }
  registry.setFieldItemCount("certificates", grouped ? rowCount : 0);
  return buildReviewPlan({
    profile,
    registry,
    ...(singleRowEntryOffsets ? { singleRowEntryOffsets } : {}),
    analysis: {
      snapshotId: "single-row",
      mode: "GENERIC",
      analysisStatus: "COMPLETE",
      fields,
    },
  }).items.map((item) => applyGenericGrade(item, grade));
}

describe("single remaining generic repeat row", () => {
  afterEach(() => {
    document.body.innerHTML = "";
  });

  it.each([true, false])(
    "binds every field to entry zero and includes it (indexed: %s)",
    (indexed) => {
      const items = plan(3, 1, indexed);
      expect(items).toHaveLength(3);
      for (const item of items) {
        expect(item).toMatchObject({
          itemIndex: 0,
          profileEntryId: "certificate-0",
          genericGrade: "REVIEW",
          genericReasonCode: "FIRST_ENTRY_SINGLE_ROW",
          status: "available",
          disabled: false,
          selected: true,
        });
      }
      expect(items.map((item) => item.profileValue)).toEqual([
        "Certificate 0",
        "Issuer 0",
        "2020-01-02",
      ]);
    },
  );

  it("binds section direct fields without repeat rows to entry zero and includes them", () => {
    const items = plan(3, 1, true, { grade: "AUTO" }, false);
    expect(items).toHaveLength(3);
    for (const item of items) {
      expect(item).toMatchObject({
        itemIndex: 0,
        profileEntryId: "certificate-0",
        genericGrade: "REVIEW",
        genericReasonCode: "FIRST_ENTRY_SINGLE_ROW",
        status: "available",
        disabled: false,
        selected: true,
      });
    }
  });

  it.each([true, false])(
    "binds the single box to the entry at its offset (indexed: %s)",
    (indexed) => {
      const items = plan(
        3,
        1,
        indexed,
        { grade: "AUTO" },
        true,
        new Map([["certifications.certificate", 1]]),
      );
      for (const item of items) {
        expect(item).toMatchObject({
          itemIndex: 1,
          profileEntryId: "certificate-1",
          status: "available",
          selected: true,
        });
      }
      expect(items.map((item) => item.profileValue)).toEqual([
        "Certificate 1",
        "Issuer 1",
        "2021-01-02",
      ]);
    },
  );

  it("leaves the single box without a value when the offset passes the entries", () => {
    for (const item of plan(
      3,
      1,
      true,
      { grade: "AUTO" },
      true,
      new Map([["certifications.certificate", 3]]),
    )) {
      expect(item).toMatchObject({ status: "unavailable", disabled: true });
      expect(item.profileEntryId).toBeUndefined();
    }
  });

  it("binds a sole stored entry to the box only at offset zero", () => {
    const offsets = new Map([["certifications.certificate", 1]]);
    for (const item of plan(1, 1, true, { grade: "AUTO" }, true, offsets)) {
      expect(item).toMatchObject({ status: "unavailable", disabled: true });
    }
  });

  it("ignores offsets of other sections", () => {
    for (const item of plan(
      3,
      1,
      true,
      { grade: "AUTO" },
      true,
      new Map([["careers.career", 2]]),
    )) {
      expect(item).toMatchObject({
        itemIndex: 0,
        genericReasonCode: "FIRST_ENTRY_SINGLE_ROW",
      });
    }
  });

  it("keeps indexed binding when all three rows are available", () => {
    const items = plan(3, 3);
    for (const [index, item] of items.entries()) {
      expect(item).toMatchObject({
        itemIndex: Math.floor(index / 3),
        profileEntryId: `certificate-${Math.floor(index / 3)}`,
        genericGrade: "AUTO",
        selected: true,
        disabled: false,
      });
      expect(item.genericReasonCode).toBeUndefined();
    }
  });

  it("keeps a single profile entry automatic", () => {
    for (const item of plan(1, 1)) {
      expect(item).toMatchObject({
        itemIndex: 0,
        profileEntryId: "certificate-0",
        genericGrade: "AUTO",
        selected: true,
        disabled: false,
      });
      expect(item.genericReasonCode).toBeUndefined();
    }
  });

  it("keeps mismatched multiple rows unavailable", () => {
    for (const item of plan(3, 2)) {
      expect(item).toMatchObject({
        status: "unavailable",
        disabled: true,
        selected: false,
      });
      expect(item.profileEntryId).toBeUndefined();
    }
  });

  it("retains the single-row reason over a general review grade", () => {
    for (const item of plan(3, 1, true, {
      grade: "REVIEW",
      reason: "MODERATE_CONFIDENCE",
    })) {
      expect(item).toMatchObject({
        genericGrade: "REVIEW",
        genericReasonCode: "FIRST_ENTRY_SINGLE_ROW",
        status: "needs-review",
        selected: false,
      });
    }
  });

  it("does not relax a blocked generic grade", () => {
    for (const item of plan(3, 1, true, {
      grade: "BLOCKED",
      reason: "LOW_CONFIDENCE",
    })) {
      expect(item).toMatchObject({
        genericGrade: "BLOCKED",
        genericReasonCode: "LOW_CONFIDENCE",
        disabled: true,
        selected: false,
      });
    }
  });
});

const DUPLICATE_REASON =
  "같은 반복 프로필 항목이 여러 지원서 행에 연결되어 자동 입력하지 않았습니다.";

/** Fixed table rows without an add action, collected from the page. */
function fixedRowsPlan(
  rowCount: number,
  profile: Profile,
  keys: { name: string; date: string },
) {
  const row = (n: number) =>
    `<tr><td><select name="kind${n}"><option value="">구분</option></select></td><td><input name="name${n}"></td><td><input type="date" name="date${n}"></td></tr>`;
  document.body.innerHTML = `<section><h3>목록</h3><table><tbody>${Array.from(
    { length: rowCount },
    (_, index) => row(index + 1),
  ).join("")}</tbody></table></section>`;
  const collected = collectFieldsSnapshot(document);
  const rowOf = new Map<string, number>();
  const fields: FieldsAnalyzeResponse["fields"] = collected.request.sections
    .flatMap((section) => [
      ...section.fields,
      ...(section.items ?? []).flatMap((item) => item.fields),
    ])
    .flatMap(({ candidateId, domName }) => {
      const match = /^(name|date)(\d+)$/.exec(domName ?? "");
      if (!match) return [];
      rowOf.set(candidateId, Number(match[2]) - 1);
      return [
        {
          candidateId,
          matchType: "MATCH" as const,
          valueBinding: {
            type: "DIRECT" as const,
            profileFieldKey: match[1] === "name" ? keys.name : keys.date,
          },
          mappingStatus: "LLM_SUGGESTED" as const,
          interactionStatus: "READY" as const,
          autofillPolicy: "ALLOWED" as const,
          writePlan: { command: "SET_TEXT" as const },
        },
      ];
    });
  expect(fields).toHaveLength(rowCount * 2);
  return buildReviewPlan({
    profile,
    registry: collected.registry,
    analysis: {
      snapshotId: "fixed-rows",
      mode: "GENERIC",
      analysisStatus: "COMPLETE",
      fields,
    },
  }).items.map((item) => ({ row: rowOf.get(item.candidateId)!, item }));
}

describe("fixed repeat rows without an add action", () => {
  afterEach(() => {
    document.body.innerHTML = "";
  });

  it("binds the first row to a sole entry and leaves the other rows empty", () => {
    const profile = createEmptyProfile();
    profile.languages = [
      {
        id: "language-0",
        sectionId: "languageTest",
        values: { testName: "Test 0", acquisitionDate: "2020-01-02" },
      },
    ];
    const rows = fixedRowsPlan(4, profile, {
      name: "languages.languageTest.testName",
      date: "languages.languageTest.acquisitionDate",
    });
    for (const { row, item } of rows) {
      expect(item.reason).not.toBe(DUPLICATE_REASON);
      if (row === 0)
        expect(item).toMatchObject({
          status: "available",
          itemIndex: 0,
          profileEntryId: "language-0",
        });
      else {
        expect(item.status).toBe("unavailable");
        expect(item.profileEntryId).toBeUndefined();
      }
    }
    expect(
      rows.filter(({ row }) => row === 0).map(({ item }) => item.profileValue),
    ).toEqual(["Test 0", "2020-01-02"]);
  });

  it("binds each row to the entry at its position and leaves spare rows empty", () => {
    const profile = createEmptyProfile();
    profile.certifications = [0, 1].map((index) => ({
      id: `certificate-${index}`,
      sectionId: "certificate",
      values: {
        name: `Certificate ${index}`,
        acquisitionDate: `202${index}-01-02`,
      },
    }));
    for (const { row, item } of fixedRowsPlan(5, profile, {
      name: "certifications.certificate.name",
      date: "certifications.certificate.acquisitionDate",
    })) {
      expect(item.reason).not.toBe(DUPLICATE_REASON);
      if (row < 2)
        expect(item).toMatchObject({
          status: "available",
          itemIndex: row,
          profileEntryId: `certificate-${row}`,
        });
      else {
        expect(item.status).toBe("unavailable");
        expect(item.profileEntryId).toBeUndefined();
      }
    }
  });
});

describe("spare rows of a fixed repeat table", () => {
  afterEach(() => {
    document.body.innerHTML = "";
  });

  it("keep their row index and stay out of the fields that need a check", () => {
    const profile = createEmptyProfile();
    profile.certifications = [0, 1].map((index) => ({
      id: `certificate-${index}`,
      sectionId: "certificate",
      values: {
        name: `Certificate ${index}`,
        acquisitionDate: `202${index}-01-02`,
      },
    }));
    const rows = fixedRowsPlan(5, profile, {
      name: "certifications.certificate.name",
      date: "certifications.certificate.acquisitionDate",
    });
    const spare = rows.filter(({ row }) => row >= 2);
    for (const { row, item } of spare)
      expect(item).toMatchObject({
        status: "unavailable",
        itemIndex: row,
        reason: "입력할 프로필 값이 없습니다.",
      });

    const model = buildResultModel({
      reviewItems: rows.map(({ item }) => item),
      results: [],
      profile,
    });
    const spareIds = spare.map(({ item }) => item.candidateId);
    expect(
      model.skipped
        .filter(({ id }) => spareIds.includes(id))
        .map(({ reason }) => reason),
    ).toEqual(spareIds.map(() => "등록된 정보 없음"));
    const pending = unfilledCandidateIds(model, undefined, {
      pendingOnly: true,
    });
    expect(pending.filter((id) => spareIds.includes(id))).toEqual([]);
    expect(pending).toEqual(
      expect.arrayContaining(
        rows.filter(({ row }) => row < 2).map(({ item }) => item.candidateId),
      ),
    );
  });
});

describe("duplicate repeated bindings", () => {
  afterEach(() => {
    document.body.innerHTML = "";
    vi.mocked(localWorkflowLog).mockClear();
  });

  it("logs the category and count of rows it rejects", () => {
    const items = plan(1, 2, true, { grade: "AUTO" }, false);
    for (const item of items)
      expect(item).toMatchObject({
        status: "unavailable",
        reason: DUPLICATE_REASON,
      });
    expect(vi.mocked(localWorkflowLog)).toHaveBeenCalledWith(
      "repeat-duplicate-binding",
      { category: "certifications", count: 6 },
    );
  });
});

const OTHER_TABLE_REASON =
  "같은 프로필 항목이 다른 입력 표에 연결되어 이 표에는 자동 입력하지 않았습니다.";

/** Two fixed tables in one section, both mapped to the same language keys. */
function twoTablePlan(selectInA: boolean, selectInB: boolean) {
  const exam = (table: string, n: number, select: boolean) =>
    select
      ? `<select name="exam${table}${n}"><option value="">선택</option><option>Test 0</option><option>Test 1</option></select>`
      : `<input name="exam${table}${n}">`;
  const table = (name: string, select: boolean) =>
    `<table><tbody>${[1, 2, 3]
      .map(
        (n) =>
          `<tr><td>${exam(name, n, select)}</td><td><input name="number${name}${n}"></td><td><input type="date" name="date${name}${n}"></td></tr>`,
      )
      .join("")}</tbody></table>`;
  document.body.innerHTML = `<section><h3>어학</h3>${table("A", selectInA)}${table("B", selectInB)}</section>`;
  const profile = createEmptyProfile();
  profile.languages = [
    {
      id: "language-0",
      sectionId: "languageTest",
      values: {
        testName: "Test 0",
        registrationNo: "R-0",
        acquisitionDate: "2020-01-02",
      },
    },
  ];
  const keys: Record<string, string> = {
    exam: "languages.languageTest.testName",
    number: "languages.languageTest.registrationNo",
    date: "languages.languageTest.acquisitionDate",
  };
  const collected = collectFieldsSnapshot(document);
  const placeOf = new Map<string, { table: string; row: number }>();
  const fields: FieldsAnalyzeResponse["fields"] = collected.request.sections
    .flatMap((section) => [
      ...section.fields,
      ...(section.items ?? []).flatMap((item) => item.fields),
    ])
    .flatMap(({ candidateId, domName, control }) => {
      const match = /^(exam|number|date)([AB])(\d)$/.exec(domName ?? "");
      if (!match) return [];
      placeOf.set(candidateId, { table: match[2]!, row: Number(match[3]) - 1 });
      return [
        {
          candidateId,
          matchType: "MATCH" as const,
          valueBinding: {
            type: "DIRECT" as const,
            profileFieldKey: keys[match[1]!]!,
          },
          mappingStatus: "LLM_SUGGESTED" as const,
          interactionStatus: "READY" as const,
          autofillPolicy: "ALLOWED" as const,
          writePlan: {
            command:
              control === "select"
                ? ("SELECT_OPTION" as const)
                : ("SET_TEXT" as const),
          },
        },
      ];
    });
  expect(fields).toHaveLength(18);
  return buildReviewPlan({
    profile,
    registry: collected.registry,
    analysis: {
      snapshotId: "two-tables",
      mode: "GENERIC",
      analysisStatus: "COMPLETE",
      fields,
    },
  }).items.map((item) => ({
    ...placeOf.get(item.candidateId)!,
    item: applyGenericGrade(item, { grade: "AUTO" }),
  }));
}

describe("one entry bound from rows of two repeat groups", () => {
  afterEach(() => {
    document.body.innerHTML = "";
    vi.mocked(localWorkflowLog).mockClear();
  });

  it("keeps the table whose choice matches the entry and drops the other", () => {
    for (const { table, row, item } of twoTablePlan(true, false)) {
      if (table === "A" && row === 0)
        expect(item).toMatchObject({
          status: "available",
          profileEntryId: "language-0",
        });
      else if (table === "A") {
        expect(item.status).toBe("unavailable");
        expect(item.profileEntryId).toBeUndefined();
      } else {
        expect(item).toMatchObject({
          status: "unavailable",
          selected: false,
          disabled: true,
        });
        if (row === 0) expect(item.reason).toBe(OTHER_TABLE_REASON);
      }
    }
    expect(vi.mocked(localWorkflowLog)).toHaveBeenCalledWith(
      "repeat-duplicate-binding",
      { category: "languages", count: 3, resolvedBy: "option-match" },
    );
  });

  it.each([
    ["both tables match the entry", true, true],
    ["neither table has a choice", false, false],
  ])("rejects both first rows when %s", (_, selectInA, selectInB) => {
    for (const { row, item } of twoTablePlan(selectInA, selectInB)) {
      expect(item.status).toBe("unavailable");
      if (row === 0) expect(item.reason).toBe(DUPLICATE_REASON);
    }
  });
});

/**
 * Two stage blocks, each a table under its own heading, both mapped to the one
 * stored university entry. `identityIn` names the blocks whose school name
 * field the analysis bound.
 */
function twoBlockPlan(identityIn: ReadonlyArray<"college" | "university">) {
  const block = (title: string, prefix: string) =>
    `<div><h4>${title}</h4><table><tbody>
      <tr><th><label for="${prefix}School">학교명</label></th><td><input id="${prefix}School" name="${prefix}School" /></td></tr>
      <tr><th><label for="${prefix}Status">졸업구분</label></th><td><select id="${prefix}Status" name="${prefix}Status"><option value="">선택</option><option>졸업</option><option>졸업예정</option></select></td>
        <th><label for="${prefix}Credits">취득학점</label></th><td><input id="${prefix}Credits" name="${prefix}Credits" /></td></tr>
    </tbody></table></div>`;
  document.body.innerHTML = `<form>${block("전문대학", "college")}${block("대학교", "university")}</form>`;
  const profile = createEmptyProfile();
  profile.education = [
    {
      id: "university-0",
      sectionId: "university",
      values: {
        schoolName: "합성대학교",
        completionStatus: "졸업",
        totalCredits: "130",
      },
    },
  ];
  const keys: Record<string, string> = {
    School: "education.university.schoolName",
    Status: "education.university.completionStatus",
    Credits: "education.university.totalCredits",
  };
  const collected = collectFieldsSnapshot(document);
  const placeOf = new Map<string, { block: string; field: string }>();
  const fields: FieldsAnalyzeResponse["fields"] = collected.request.sections
    .flatMap((section) => [
      ...section.fields,
      ...(section.items ?? []).flatMap((item) => item.fields),
    ])
    .flatMap(({ candidateId, domName, control }) => {
      const match = /^(college|university)(School|Status|Credits)$/.exec(
        domName ?? "",
      );
      if (!match) return [];
      const block = match[1] as "college" | "university";
      const field = match[2]!;
      placeOf.set(candidateId, { block, field });
      if (field === "School" && !identityIn.includes(block)) return [];
      return [
        {
          candidateId,
          matchType: "MATCH" as const,
          valueBinding: {
            type: "DIRECT" as const,
            profileFieldKey: keys[field]!,
          },
          mappingStatus: "LLM_SUGGESTED" as const,
          interactionStatus: "READY" as const,
          autofillPolicy: "ALLOWED" as const,
          writePlan: {
            command:
              control === "select"
                ? ("SELECT_OPTION" as const)
                : ("SET_TEXT" as const),
          },
        },
      ];
    });
  const items = buildReviewPlan({
    profile,
    registry: collected.registry,
    analysis: {
      snapshotId: "two-blocks",
      mode: "GENERIC",
      analysisStatus: "COMPLETE",
      fields,
    },
  }).items.map((item) => ({
    ...placeOf.get(item.candidateId)!,
    item: applyGenericGrade(item, { grade: "AUTO" }),
  }));
  return { items, profile };
}

describe("one entry bound from two stage blocks", () => {
  afterEach(() => {
    document.body.innerHTML = "";
  });

  it("keeps the block whose school name is bound to the entry and drops the other", () => {
    const { items } = twoBlockPlan(["university"]);
    expect(items).toHaveLength(5);
    for (const { block, item } of items) {
      if (block === "university")
        expect(item).toMatchObject({
          status: "available",
          selected: true,
          profileEntryId: "university-0",
        });
      else
        expect(item).toMatchObject({
          status: "unavailable",
          selected: false,
          disabled: true,
          reason: OTHER_TABLE_REASON,
        });
    }
  });

  it("leaves the other block's fields out of the fields that need a check", () => {
    const { items, profile } = twoBlockPlan(["university"]);
    const model = buildResultModel({
      reviewItems: items.map(({ item }) => item),
      results: [],
      profile,
    });
    const idsOf = (block: string) =>
      items
        .filter((entry) => entry.block === block)
        .map(({ item }) => item.candidateId);

    expect(
      model.skipped
        .filter(({ id }) => idsOf("college").includes(id))
        .map(({ reason }) => reason),
    ).toEqual(idsOf("college").map(() => "등록된 정보 없음"));
    const pending = unfilledCandidateIds(model, undefined, {
      pendingOnly: true,
    });
    expect(pending.filter((id) => idsOf("college").includes(id))).toEqual([]);
    expect(pending).toEqual(expect.arrayContaining(idsOf("university")));
  });

  it.each([
    ["both blocks bind the school name", ["college", "university"] as const],
    ["neither block binds the school name", [] as const],
  ])("rejects the shared fields of both blocks when %s", (_, identityIn) => {
    const { items } = twoBlockPlan(identityIn);
    for (const { item } of items)
      expect(item).toMatchObject({
        status: "unavailable",
        reason: DUPLICATE_REASON,
      });
  });
});
