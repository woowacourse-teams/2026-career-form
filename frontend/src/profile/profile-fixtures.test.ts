import { expect, it } from "vitest";
import { PROFILE_CATEGORIES } from "./field-definitions";
import type { Profile, ProfileEnvelope } from "./model";
import { parseProfileImport, serializeProfileExport } from "./profile-transfer";

const fixtures = import.meta.glob<ProfileEnvelope>(
  "../../fixtures/**/profile-export.*.json",
  {
    eager: true,
    import: "default",
  },
);
const cases = Object.entries(fixtures).map(([file, envelope]) => ({
  file,
  envelope,
}));

it.each(cases)(
  "imports and roundtrips disability test values from $file",
  ({ envelope }) => {
    const profile = parseProfileImport(JSON.stringify(envelope));
    expect(profile.disability).toEqual({
      disabilityStatus: "대상",
      disabilityType: "지체장애",
      disabilityGrade: "중증",
      disabilityRegistrationNumber: "DIS-DEMO-001",
      disabilityRegistrationDate: "2020-01-01",
    });
    expect(parseProfileImport(serializeProfileExport(profile))).toEqual(
      profile,
    );
  },
);

it.each(cases)(
  "keeps applicable veteran values in $file",
  ({ file, envelope }) => {
    const { veteran } = parseProfileImport(JSON.stringify(envelope));
    if (file.includes("veteran-not-eligible")) {
      expect(veteran).toEqual({ veteranStatus: "비대상" });
    } else {
      expect(veteran).toMatchObject({
        veteranStatus: "대상",
        veteranRelation: "본인",
        veteranNumber: file.includes("greeting") ? "12-345678" : "1234567890",
      });
      expect(veteran.veteranNumber).toMatch(
        file.includes("greeting") ? /^\d{2}-\d{6}$/ : /^\d{10}$/,
      );
    }
  },
);

const base =
  fixtures["../../fixtures/profile-export.hyundai.example.json"].profile;
const withoutScenarios = (profile: Profile) =>
  Object.fromEntries(
    Object.entries(profile).filter(
      ([key]) => key !== "military" && key !== "veteran",
    ),
  );
it.each(
  cases.filter(({ file }) => file.includes("/hyundai-military-veteran/")),
)(
  "preserves the shared base outside military/veteran in $file",
  ({ envelope }) => {
    expect(withoutScenarios(envelope.profile)).toEqual(withoutScenarios(base));
  },
);

it("preserves the military-completed alias fixture as a single-value variant", () => {
  const alias =
    fixtures[
      "../../fixtures/profile-export.hyundai.military-completed.example.json"
    ].profile;
  expect(alias).toEqual({
    ...base,
    military: { ...base.military, militaryStatus: "만기전역" },
  });
});

it("provides a full synthetic Greeting profile with repeated universities and graduate school", () => {
  const fixture =
    fixtures["../../fixtures/profile-export.greeting.example.json"];
  const profile = parseProfileImport(JSON.stringify(fixture));
  expect(profile.personal.birthDate).toBe("2000-01-01");
  expect(profile.contact.email).toBe("example@example.test");
  expect(
    profile.education?.filter((item) => item.sectionId === "university"),
  ).toHaveLength(2);
  expect(
    profile.education
      ?.filter((item) => item.sectionId === "university")
      .map((item) => item.values.transferStatus),
  ).toEqual(["비해당", "비해당"]);
  expect(
    profile.education?.filter((item) => item.sectionId === "graduateSchool"),
  ).toHaveLength(1);
  expect(parseProfileImport(serializeProfileExport(profile))).toEqual(profile);
});

it("provides Greeting browser coverage for gender and both numeric and graded language tests", () => {
  const profile = parseProfileImport(
    JSON.stringify(
      fixtures["../../fixtures/profile-export.greeting.example.json"],
    ),
  );
  expect(["남성", "여성"]).toContain(profile.personal.gender);
  const tests = profile.languages.filter(
    (entry) => entry.sectionId === "languageTest",
  );
  expect(
    tests.some(
      (entry) =>
        entry.values.testName === "TOEIC" &&
        /^\d+$/.test(entry.values.grade ?? ""),
    ),
  ).toBe(true);
  expect(
    tests.some(
      (entry) =>
        entry.values.testName === "OPIc(영어)" &&
        entry.values.grade === "Advanced Low",
    ),
  ).toBe(true);
  expect(new Set(profile.languages.map((entry) => entry.id)).size).toBe(
    profile.languages.length,
  );
});

const full = import.meta.glob<ProfileEnvelope>(
  "../../fixtures/profile-full.*.json",
  { eager: true, import: "default" },
);

it("fills every profile field in at least one full fixture", () => {
  const profiles = Object.values(full).map((envelope) =>
    parseProfileImport(JSON.stringify(envelope)),
  );
  const missing = PROFILE_CATEGORIES.flatMap(
    ({ id, sections, topLevelFields = [] }) =>
      sections.flatMap((section) => {
        const saved = profiles.flatMap((profile) => {
          const category = profile[id];
          return Array.isArray(category)
            ? category
                .filter(({ sectionId }) => sectionId === section.id)
                .map(({ values }) => values)
            : [category];
        });
        // Top level fields are stored in the university entries.
        const fields =
          section.id === "university"
            ? [...section.fields, ...topLevelFields]
            : section.fields;
        return fields
          .filter((field) => !saved.some((values) => values[field.id]))
          .map((field) => `${id}.${section.id}.${field.id}`);
      }),
  );
  expect(missing).toEqual([]);
});
