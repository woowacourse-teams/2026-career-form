import { describe, expect, it } from "vitest";
import { CATALOG_VERSION } from "../../profile/catalog";
import { createEmptyProfile } from "../../profile/model";
import { resolveValueBinding } from "./value-binding";

describe("resolveValueBinding", () => {
  it("preserves the existing behavior of unrelated high-school bindings", () => {
    const profile = createEmptyProfile();
    profile.education.push({
      id: "high-school",
      sectionId: "highSchool",
      values: { qualificationPassDate: "2020-04-01" },
    });
    expect(
      resolveValueBinding(
        profile,
        {
          type: "DIRECT",
          profileFieldKey: "education.highSchool.qualificationPassDate",
        },
        0,
      ),
    ).toMatchObject({ status: "resolved", value: "2020-04-01" });
  });

  it.each([
    ["additionalMajorName", "doubleMajorStatus"],
    ["minorName", "minorStatus"],
  ])(
    "resolves %s for an enabled row or a legacy name without a flag",
    (field, flag) => {
      const profile = createEmptyProfile();
      profile.education.push(
        {
          id: "enabled",
          sectionId: "university",
          values: { [flag]: "있음", [field]: "가상전공" },
        },
        {
          id: "disabled",
          sectionId: "university",
          values: { [flag]: "없음", [field]: "남아있는전공" },
        },
        {
          id: "missing-flag",
          sectionId: "university",
          values: { [field]: "남아있는전공" },
        },
        {
          id: "blank",
          sectionId: "university",
          values: { [flag]: "있음", [field]: "  " },
        },
      );
      const binding = {
        type: "DIRECT" as const,
        profileFieldKey: `education.university.${field}`,
      };
      expect(resolveValueBinding(profile, binding, 0)).toMatchObject({
        status: "resolved",
        value: "가상전공",
        profileEntryId: "enabled",
      });
      expect(resolveValueBinding(profile, binding, 2)).toMatchObject({
        status: "resolved",
        value: "남아있는전공",
        profileEntryId: "missing-flag",
      });
      for (const index of [1, 3]) {
        expect(resolveValueBinding(profile, binding, index)).toMatchObject({
          status: "missing",
        });
      }
      expect(resolveValueBinding(profile, binding)).toMatchObject({
        status: "ambiguous",
      });
    },
  );

  it.each([
    ["highSchool", "region:seoul", "서울"],
    ["university", "서울특별시", "서울"],
    ["university", "광주광역시", "광주"],
  ])(
    "normalizes %s school region %s to %s for autofill",
    (sectionId, storedValue, expectedValue) => {
      const profile = createEmptyProfile();
      profile.education.push({
        id: `education-${sectionId}`,
        sectionId,
        values: { schoolRegion: storedValue },
      });

      expect(
        resolveValueBinding(
          profile,
          {
            type: "DIRECT",
            profileFieldKey: `education.${sectionId}.schoolRegion`,
          },
          0,
        ),
      ).toMatchObject({ status: "resolved", value: expectedValue });
    },
  );

  it("converts a backend-selected boolean profile field to Y", () => {
    const profile = createEmptyProfile();
    profile.disability.disabilityStatus = "대상";

    expect(
      resolveValueBinding(profile, {
        type: "DERIVED",
        recipe: "BOOLEAN_YN",
        profileFieldKey: "disability.disability.disabilityStatus",
      }),
    ).toMatchObject({ status: "resolved", value: "Y" });
  });

  it("formats a date profile field as year-month for a company recipe", () => {
    const profile = createEmptyProfile();
    profile.military.serviceStartDate = "2025-02-17";

    expect(
      resolveValueBinding(profile, {
        type: "DERIVED",
        recipe: "YEAR_MONTH",
        profileFieldKey: "military.military.serviceStartDate",
      }),
    ).toMatchObject({ status: "resolved", value: "2025-02" });
  });

  it("resolves an option from the policy lookup for its university row", () => {
    const profile = createEmptyProfile();
    profile.education.push(
      {
        id: "university-1",
        sectionId: "university",
        values: { degreeLevel: "전문학사" },
      },
      {
        id: "university-2",
        sectionId: "university",
        values: { degreeLevel: "학사" },
      },
    );

    expect(
      resolveValueBinding(
        profile,
        {
          type: "LOOKUP",
          profileFieldKey: "education.university.degreeLevel",
          optionMap: {
            전문학사: "전문대학(전문학사)",
            학사: "대학(학사)",
          },
        },
        1,
      ),
    ).toMatchObject({ status: "resolved", value: "대학(학사)" });
  });

  it.each([
    ["퇴직", { 재직중: "WORK", 퇴사: "LEAVE" }],
    ["퇴사", { 재직중: "WORK", 퇴직: "LEAVE" }],
  ])(
    "finds a site code for the employment status %s under its other name",
    (stored, optionMap) => {
      const profile = createEmptyProfile();
      profile.careers.push({
        id: "career-1",
        sectionId: "career",
        values: { employmentStatus: stored },
      });
      expect(
        resolveValueBinding(
          profile,
          {
            type: "LOOKUP",
            profileFieldKey: "careers.career.employmentStatus",
            optionMap,
          },
          0,
        ),
      ).toMatchObject({ status: "resolved", value: "LEAVE" });
    },
  );

  describe("typed discharge types", () => {
    const discharge = (stored: string, optionMap: Record<string, string>) => {
      const profile = createEmptyProfile();
      profile.military.dischargeType = stored;
      return resolveValueBinding(profile, {
        type: "LOOKUP",
        profileFieldKey: "military.military.dischargeType",
        optionMap,
      });
    };
    const sites = Object.fromEntries(
      ["만기", "의가사", "의병", "상이", "불명예"].map((kind) => [
        `${kind}제대`,
        `${kind}제대`,
      ]),
    );

    it.each(["만기", "의가사", "의병", "상이", "불명예"])(
      "finds the site's %s제대 for a stored 전역 or 제대",
      (kind) => {
        for (const stored of [`${kind}전역`, `${kind}제대`])
          expect(discharge(stored, sites)).toMatchObject({
            status: "resolved",
            value: `${kind}제대`,
          });
      },
    );

    it("does not guess a spelling the site has no option for", () => {
      expect(discharge("조기전역", sites).status).toBe("missing");
      expect(discharge("전역", sites).status).toBe("missing");
    });

    it("keeps to a site map that lists 전역 spellings itself", () => {
      const listed = { ...sites, 만기전역: "만기제대" };
      expect(discharge("만기전역", listed)).toMatchObject({
        value: "만기제대",
      });
      expect(discharge("불명예전역", listed).status).toBe("missing");
    });
  });

  it("resolves latest education saved on a high-school entry", () => {
    const profile = createEmptyProfile();
    profile.education.push({
      id: "high-school-1",
      sectionId: "highSchool",
      values: { latestEducationType: "고등학교" },
    });

    expect(
      resolveValueBinding(profile, {
        type: "DIRECT",
        profileFieldKey: "education.university.latestEducationType",
      }),
    ).toMatchObject({ status: "resolved", value: "고등학교" });
  });
});

describe("HANJA_FULL_NAME", () => {
  it("joins both Hanja components without using Korean or English names", () => {
    const profile = createEmptyProfile();
    profile.personal.hanjaFamilyName = " 金 ";
    profile.personal.hanjaGivenName = " 試驗 ";
    profile.personal.englishFamilyName = "Fixture";
    profile.personal.englishGivenName = "Only";
    expect(
      resolveValueBinding(profile, {
        type: "DERIVED",
        recipe: "HANJA_FULL_NAME",
      }),
    ).toMatchObject({ status: "resolved", value: "金試驗" });
  });
  it.each(["hanjaFamilyName", "hanjaGivenName"] as const)(
    "requires %s",
    (missing) => {
      const profile = createEmptyProfile();
      profile.personal.hanjaFamilyName = "金";
      profile.personal.hanjaGivenName = "試驗";
      profile.personal[missing] = " ";
      profile.personal.englishFamilyName = "Fixture";
      profile.personal.englishGivenName = "Only";
      expect(
        resolveValueBinding(profile, {
          type: "DERIVED",
          recipe: "HANJA_FULL_NAME",
        }),
      ).toMatchObject({ status: "missing" });
    },
  );
});

describe("status-locked fields", () => {
  const direct = (profileFieldKey: string) => ({
    type: "DIRECT" as const,
    profileFieldKey,
  });

  it("treats a leftover disability detail as missing for a non-eligible status", () => {
    const profile = createEmptyProfile();
    profile.disability = {
      disabilityStatus: "disability-status:not-eligible",
      disabilityType: "남아있는 값",
    };

    expect(
      resolveValueBinding(
        profile,
        direct("disability.disability.disabilityType"),
      ),
    ).toMatchObject({ status: "missing" });
    expect(
      resolveValueBinding(
        profile,
        direct("disability.disability.disabilityStatus"),
      ),
    ).toMatchObject({
      status: "resolved",
      standardValueId: "disability-status:not-eligible",
    });
  });

  it("resolves the disability detail for an eligible status", () => {
    const profile = createEmptyProfile();
    profile.disability = {
      disabilityStatus: "disability-status:eligible",
      disabilityType: "가상 유형",
    };

    expect(
      resolveValueBinding(
        profile,
        direct("disability.disability.disabilityType"),
      ),
    ).toMatchObject({ status: "resolved", value: "가상 유형" });
  });

  it("separates the military service fields from the exemption reason", () => {
    const profile = createEmptyProfile();
    profile.military = {
      militaryStatus: "military-status:exempt",
      militaryRank: "military-rank:byeongjang",
      exemptionReason: "가상 사유",
    };

    expect(
      resolveValueBinding(profile, direct("military.military.militaryRank")),
    ).toMatchObject({ status: "missing" });
    expect(
      resolveValueBinding(profile, direct("military.military.exemptionReason")),
    ).toMatchObject({ status: "resolved", value: "가상 사유" });
  });

  it("treats a leftover exemption reason as missing for a served status", () => {
    const profile = createEmptyProfile();
    profile.military = {
      militaryStatus: "military-status:served",
      exemptionReason: "남아있는 사유",
    };

    expect(
      resolveValueBinding(profile, direct("military.military.exemptionReason")),
    ).toMatchObject({ status: "missing" });
  });
});

describe("language test grade", () => {
  const binding = {
    type: "DIRECT" as const,
    profileFieldKey: "languages.languageTest.grade",
  };
  const resolveGrade = (grade: string) => {
    const profile = createEmptyProfile();
    profile.languages.push({
      id: "language-1",
      sectionId: "languageTest",
      values: { testName: "OPIc", grade },
    });
    return resolveValueBinding(profile, binding, 0);
  };

  it("resolves a grade ID to its short code and keeps the ID", () => {
    expect(resolveGrade("opic:ih")).toMatchObject({
      status: "resolved",
      value: "IH",
      standardValueId: "opic:ih",
    });
  });

  it.each(["900", "AL"])("keeps the free text %s as written", (grade) => {
    const resolved = resolveGrade(grade);
    expect(resolved).toMatchObject({ status: "resolved", value: grade });
    expect(resolved).not.toHaveProperty("standardValueId");
  });
});

describe("certificate issuer binding", () => {
  const binding = {
    type: "DIRECT" as const,
    profileFieldKey: "certifications.certificate.issuer",
  };

  it("resolves a selected catalog certificate to the canonical catalog issuer", () => {
    const profile = createEmptyProfile();
    profile.certifications.push({
      id: "certificate-1",
      sectionId: "certificate",
      values: { name: "SQL 개발자", issuer: "사용자 기관" },
      identity: {
        status: "selected",
        catalogId: "certificate:kdata:sqld",
        displayName: "SQL 개발자",
        originalText: "SQLD",
        catalogVersion: CATALOG_VERSION,
      },
    });
    expect(resolveValueBinding(profile, binding, 0)).toMatchObject({
      status: "resolved",
      value: "한국데이터산업진흥원",
    });
    expect(profile.certifications[0]?.values.issuer).toBe("사용자 기관");
  });

  it("resolves a manual certificate to its stored issuer", () => {
    const profile = createEmptyProfile();
    profile.certifications.push({
      id: "certificate-1",
      sectionId: "certificate",
      values: { name: "사내 인증", issuer: "사용자 기관" },
      identity: { status: "manual", originalText: "사내 인증" },
    });
    expect(resolveValueBinding(profile, binding, 0)).toMatchObject({
      status: "resolved",
      value: "사용자 기관",
    });
  });
});
