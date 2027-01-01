import { expect, it } from "vitest";
import allFieldsExample from "../../fixtures/profile-all-fields.example.json";
import { PROFILE_CATEGORIES } from "./field-definitions";
import type { FieldValues, ProfileEntry } from "./model";
import { parseProfileImport } from "./profile-transfer";

const fixture = () => JSON.stringify(allFieldsExample);

// 한 사람이 함께 가질 수 없는 항목이다. 고등학교를 졸업한 사람에게 검정고시 합격일이 없고,
// 군 복무를 마친 사람에게 면제 사유가 없다.
const exclusive = [
  "education.highSchool.qualificationPassDate",
  "military.military.exemptionReason",
];

function emptyFields(json: string) {
  const profile = parseProfileImport(json);
  const empty: string[] = [];
  let total = 0;
  for (const category of PROFILE_CATEGORIES) {
    const stored: FieldValues | ProfileEntry[] = profile[category.id];
    const filled = (sectionId: string | null, fieldId: string) =>
      Array.isArray(stored)
        ? stored.some(
            (entry) =>
              (sectionId === null || entry.sectionId === sectionId) &&
              Boolean(entry.values[fieldId]),
          )
        : Boolean(stored[fieldId]);
    for (const section of category.sections) {
      for (const field of section.fields) {
        total += 1;
        if (!filled(section.id, field.id))
          empty.push(`${category.id}.${section.id}.${field.id}`);
      }
    }
    for (const field of category.topLevelFields ?? []) {
      total += 1;
      if (!filled(null, field.id)) empty.push(`${category.id}.${field.id}`);
    }
  }
  return { total, empty };
}

it("accepts the all-fields example profile through the import check", () => {
  expect(() => parseProfileImport(fixture())).not.toThrow();
});

it("fills every profile field except the two one person cannot hold together", () => {
  const { total, empty } = emptyFields(fixture());
  expect(total).toBe(128);
  expect(empty).toEqual(exclusive);
});
