import { describe, expect, it } from "vitest";
import { gradeGenericField, type GradeFieldInput } from "./field-grading";

const NON_DATE = { grade: "BLOCKED", reason: "NON_DATE_FIELD" };

const dateField = (override: Partial<GradeFieldInput>): GradeFieldInput => ({
  profileFieldKey: "education.university.startDate",
  confidence: 0.95,
  categoryConfirmed: true,
  hasProfileValue: true,
  control: "text",
  displayName: "입학년월",
  ...override,
});

describe("gradeGenericField date targets", () => {
  it.each([undefined, "text", "date", "month"] as const)(
    "accepts a %s input for a date key",
    (inputType) => {
      expect(gradeGenericField(dateField({ inputType }))).not.toEqual(NON_DATE);
    },
  );

  it.each(["number", "email", "tel", "url", "search"] as const)(
    "blocks a %s input for a date key",
    (inputType) => {
      expect(gradeGenericField(dateField({ inputType }))).toEqual(NON_DATE);
    },
  );

  it("blocks a select for a date key", () => {
    expect(gradeGenericField(dateField({ control: "select" }))).toEqual(
      NON_DATE,
    );
  });
});
