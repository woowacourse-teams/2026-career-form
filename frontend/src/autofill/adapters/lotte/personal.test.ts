import { afterEach, describe, expect, it } from "vitest";
import { resolveDocumentCompany } from "../company";
import {
  collectFieldsSnapshot,
  collectPreparationSnapshot,
} from "../../dom/collect";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  mountLotteBeforeEntry,
  mountLottePersonal,
  removeLotteOptionalControls,
  showLotteHistoryStep,
} from "./lotte.test-fixtures";

afterEach(resetHplacePage);

const personalNames = [
  "englishName",
  "nationality",
  "address",
  "addressDetail",
  "veteranRate",
  "disability",
  "militaryType",
  "militaryBranch",
  "militarySpecialty",
  "militaryRank",
  "serviceStartDate",
  "serviceEndDate",
].map((key) => `lotte.personal.${key}`);

describe("롯데 지원서 판별", () => {
  it("recognizes the application form by host and path", () => {
    mountLottePersonal();
    expect(resolveDocumentCompany(document)).toBe("lotte");
  });

  it.each([
    "https://recruit.lotte.co.kr/apply/list",
    "https://www.lotte.co.kr/apply/write/22000001",
    "https://recruit.lotte.co.kr.example.com/apply/write/22000001",
  ])("leaves %s to the other routes", (url) => {
    mountLottePersonal(url);
    expect(resolveDocumentCompany(document)).not.toBe("lotte");
  });

  it("recognizes a posting without the English-name input", () => {
    mountLottePersonal();
    removeLotteOptionalControls();
    expect(resolveDocumentCompany(document)).toBe("lotte");
  });
});

describe("롯데 개인정보 수집", () => {
  it("collects exactly the personal controls without placeholder options", () => {
    mountLottePersonal();
    const { request } = collectFieldsSnapshot(document);

    expect(request.sections.map((section) => section.sectionId)).toEqual([
      "lotte-personal",
    ]);
    const fields = request.sections[0].fields;
    expect(fields.map((field) => field.domName)).toEqual(personalNames);
    const rank = fields.find(
      (f) => f.domName === "lotte.personal.militaryRank",
    )!;
    expect(rank.options!.map((o) => o.displayName)).toEqual([
      "이병",
      "병장",
      "하사",
    ]);
  });

  it("collects the remaining controls of a posting without the English-name input", () => {
    mountLottePersonal();
    removeLotteOptionalControls();

    const { sections } = collectFieldsSnapshot(document).request;
    expect(sections.map((section) => section.sectionId)).toEqual([
      "lotte-personal",
    ]);
    expect(sections[0].fields.map((field) => field.domName)).toEqual(
      personalNames.slice(2),
    );
  });

  it("collects nothing before the form is opened", () => {
    mountLotteBeforeEntry();

    expect(collectFieldsSnapshot(document).request.sections).toEqual([]);
    expect(collectPreparationSnapshot(document).request.sections).toEqual([]);
  });

  it("prepares the personal step with no action", () => {
    mountLottePersonal();
    expect(collectPreparationSnapshot(document).request.sections).toEqual([
      { sectionId: "lotte-personal", actionCandidates: [] },
    ]);
  });

  it("collects no personal control while the history step is shown", () => {
    mountLottePersonal();
    showLotteHistoryStep();

    expect(collectFieldsSnapshot(document).request.sections).toEqual([]);
    expect(collectPreparationSnapshot(document).request.sections).toEqual([
      { sectionId: "lotte-history", actionCandidates: [] },
    ]);
  });

  it("drops a select whose combobox is missing", () => {
    mountLottePersonal();
    document
      .getElementById("armyrankcd")!
      .parentElement!.querySelector('[role="combobox"]')!
      .remove();

    const names = collectFieldsSnapshot(
      document,
    ).request.sections[0].fields.map((field) => field.domName);
    expect(names).not.toContain("lotte.personal.militaryRank");
    expect(names).toContain("lotte.personal.militaryBranch");
  });
});
