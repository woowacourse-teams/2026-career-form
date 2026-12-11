import { describe, expect, it } from "vitest";
import { CATALOG_VERSION, getCatalogEntry } from "../../profile/catalog";
import { createEmptyProfile, type ProfileIdentity } from "../../profile/model";
import type { DerivedRecipe } from "../api/types";
import { resolveValueBinding } from "./value-binding";

// Same school name, two catalog rows: 한양대학교 분교(안산) and 본교(성동).
const BRANCH_ID = "university:kess:53123000:40af3d57bb5bb5b0";
const MAIN_ID = "university:kess:53123000:a7149b19bd06a284";

function selected(
  catalogId: string,
  catalogVersion = CATALOG_VERSION,
): ProfileIdentity {
  return {
    status: "selected",
    catalogId,
    displayName: "한양대학교",
    originalText: "한양대학교",
    catalogVersion,
  };
}

function resolveCampus(identity?: ProfileIdentity) {
  const profile = createEmptyProfile();
  profile.education.push({
    id: "school",
    sectionId: "university",
    values: { schoolName: "한양대학교" },
    ...(identity ? { identity } : {}),
  });
  return resolveValueBinding(
    profile,
    {
      type: "DERIVED",
      recipe: "UNIVERSITY_CAMPUS_TYPE" as DerivedRecipe,
      profileFieldKey: "education.university.schoolName",
    },
    0,
  );
}

describe("UNIVERSITY_CAMPUS_TYPE", () => {
  it("uses real catalog rows for the fixtures", () => {
    expect(getCatalogEntry(BRANCH_ID)?.detail).toContain("분교(");
    expect(getCatalogEntry(MAIN_ID)?.detail).toContain("본교(");
  });

  it("resolves 분교 for a selected branch-campus catalog entry", () => {
    expect(resolveCampus(selected(BRANCH_ID))).toMatchObject({
      status: "resolved",
      value: "분교",
      profileEntryId: "school",
    });
  });

  it("resolves 본교 for a selected main-campus catalog entry", () => {
    expect(resolveCampus(selected(MAIN_ID))).toMatchObject({
      status: "resolved",
      value: "본교",
    });
  });

  it.each([
    [
      "manual identity",
      { status: "manual", originalText: "한양대학교" } as const,
    ],
    ["no identity (shared school name)", undefined],
    ["unknown catalog id", selected("university:kess:0:unknown")],
    ["stale catalog version", selected(BRANCH_ID, "2000-01-01")],
  ])("never writes for %s", (_label, identity) => {
    expect(resolveCampus(identity)).toMatchObject({ status: "missing" });
  });
});
