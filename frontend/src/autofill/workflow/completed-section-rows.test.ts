import { expect, it } from "vitest";
import type { ReviewPlanItem } from "../review/review-plan";
import { createEmptyProfile } from "../../profile/model";
import { sectionRow } from "./completed-section-rows";

const item = (patch: Partial<ReviewPlanItem> = {}): ReviewPlanItem => ({
  candidateId: "field",
  fieldLabel: "field",
  currentValue: "",
  profileValue: "합성값",
  previewValue: "합성값",
  status: "available",
  selected: true,
  disabled: false,
  revealed: true,
  reason: "",
  ...patch,
});
const entry = { id: "entry", label: "항목 이름" };

it("pairs the entry's name with the saved value and its field", () => {
  expect(sectionRow(entry, item(), undefined)).toEqual({
    id: "entry",
    label: "항목 이름",
    values: ["합성값"],
    candidateId: "field",
  });
});

it("keeps the name alone when no saved value can be resolved", () => {
  expect(
    sectionRow(entry, item({ profileValue: undefined }), undefined).values,
  ).toEqual([]);
});

it("has no field to move to when the entry maps to no item", () => {
  const row = sectionRow(entry, undefined, undefined);
  expect(row.values).toEqual([]);
  expect(row).not.toHaveProperty("candidateId");
});

it("lists every saved value when an item stands for several profile entries", () => {
  const profile = createEmptyProfile();
  profile.education = ["합성대학교", "두번째대학교"].map(
    (schoolName, index) => ({
      id: `entry-${index}`,
      sectionId: "university",
      values: { schoolName },
    }),
  );
  const row = sectionRow(
    entry,
    item({
      profileValue: undefined,
      profileFieldKey: "education.university.schoolName",
    }),
    profile,
  );
  expect(row.values).toEqual(["합성대학교", "두번째대학교"]);
});
