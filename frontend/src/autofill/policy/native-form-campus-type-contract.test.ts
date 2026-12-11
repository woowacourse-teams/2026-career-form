import { expect, it } from "vitest";
import seed from "../../../../backend/src/main/resources/policies/hplace-mrs2-v4.json";
import { validNativeForm } from "./native-form-contract";

function formWithCampusField(binding: Record<string, unknown>) {
  const form = structuredClone(
    seed.executionPolicy.browserPolicy.nativeForm,
  ) as any;
  const college = form.sections.find(
    (s: any) => s.id === "hplace-mrs2-college",
  );
  const degree = college.fields.find((f: any) =>
    f.name.endsWith(".degreeTypeCode"),
  );
  college.fields.push({
    ...structuredClone(degree),
    name: "hplace.mrs2.college.headOrBranch",
    rawName: "college[{index}].headOrBranch",
    label: "본교/분교",
    type: "radio",
    binding,
    options: { 본교: "01", 분교: "02" },
    driver: { stage: 1, timeoutMs: 1500, dependencies: [], settled: [] },
  });
  return form;
}

const campusBinding = (recipe: string, profileFieldKey: string) => ({
  type: "DERIVED",
  recipe,
  profileFieldKey,
});

it("accepts the college campus-type radio derived from the university school name", () => {
  expect(
    validNativeForm(
      formWithCampusField(
        campusBinding(
          "UNIVERSITY_CAMPUS_TYPE",
          "education.university.schoolName",
        ),
      ),
    ),
  ).toBe(true);
});

it("rejects the campus-type recipe bound to any other profile field", () => {
  expect(
    validNativeForm(
      formWithCampusField(
        campusBinding(
          "UNIVERSITY_CAMPUS_TYPE",
          "education.university.majorName",
        ),
      ),
    ),
  ).toBe(false);
});

it("still rejects an unknown derived recipe", () => {
  expect(
    validNativeForm(
      formWithCampusField(
        campusBinding(
          "UNIVERSITY_UNKNOWN_RECIPE",
          "education.university.schoolName",
        ),
      ),
    ),
  ).toBe(false);
});
