import { universityAdditionalMajors } from "./university-additional-majors";
import {
  CATALOG_VERSION,
  catalogCertificateIssuer,
  getCatalogEntry,
} from "../../profile/catalog";
import { CERTIFICATE_ISSUER_KEY } from "../../profile/certificate-issuer";
import { PROFILE_CATEGORIES } from "../../profile/field-definitions";
import { EMPLOYMENT_STATUS_SYNONYMS } from "../../profile/standard-values";
import type {
  FieldValues,
  Profile,
  ProfileCategoryId,
  ProfileEntry,
  RepeatedProfileCategoryId,
} from "../../profile/model";
import type { ValueBinding } from "../api/types";
import { normalizeProfileOptionValue } from "./standard-profile-option";
import {
  isStandardValueId,
  standardValueAliases,
  standardValueLabel,
} from "../../profile/standard-values";

export type ValueBindingResolution =
  | {
      status: "resolved";
      value: string;
      sensitive: boolean;
      profileEntryId?: string;
      standardValueId?: string;
    }
  | { status: "missing"; sensitive: boolean }
  | { status: "ambiguous"; sensitive: boolean }
  | { status: "unknown"; sensitive: false };

function partsOf(key: string) {
  const [categoryId, sectionId, fieldId, ...rest] = key.split(".");
  if (rest.length || !categoryId || !sectionId || !fieldId) return undefined;
  const category = PROFILE_CATEGORIES.find(
    (candidate) => candidate.id === categoryId,
  );
  const section = category?.sections.find(
    (candidate) => candidate.id === sectionId,
  );
  const field =
    section?.fields.find((candidate) => candidate.id === fieldId) ??
    category?.topLevelFields?.find((candidate) => candidate.id === fieldId);
  if (!category || !section || !field || field.id === "evidenceDocumentPath")
    return undefined;
  return {
    categoryId: category.id,
    sectionId: section.id,
    fieldId: field.id,
    visibleWhen: field.visibleWhen,
    disabledWhen: field.disabledWhen,
    sensitive: category.sensitive,
    repeatable: category.repeatable,
    topLevel:
      category.topLevelFields?.some(
        (candidate) => candidate.id === field.id,
      ) === true,
  };
}

function directValue(
  profile: Profile,
  key: string,
  itemIndex?: number,
): ValueBindingResolution {
  const parts = partsOf(key);
  if (!parts) return { status: "unknown", sensitive: false };
  if (!parts.repeatable) {
    const values = profile[parts.categoryId] as FieldValues;
    if (parts.disabledWhen?.(values))
      return { status: "missing", sensitive: parts.sensitive };
    const source = values[parts.fieldId]?.trim();
    const value = source ? normalizeProfileOptionValue(key, source) : "";
    return value
      ? {
          status: "resolved",
          value,
          sensitive: parts.sensitive,
          ...(source && isStandardValueId(source)
            ? { standardValueId: source }
            : {}),
        }
      : { status: "missing", sensitive: parts.sensitive };
  }
  const entries = (
    profile[parts.categoryId as RepeatedProfileCategoryId] as ProfileEntry[]
  ).filter((entry) => entry.sectionId === parts.sectionId);
  if (parts.topLevel) {
    const educationEntries = profile.education;
    const entry =
      educationEntries.find(
        (candidate) => candidate.sectionId === "university",
      ) ?? educationEntries[0];
    if (entry && parts.disabledWhen?.(entry.values))
      return { status: "missing", sensitive: parts.sensitive };
    const source = entry?.values[parts.fieldId]?.trim();
    const value = source ? normalizeProfileOptionValue(key, source) : "";
    return value
      ? {
          status: "resolved",
          value,
          sensitive: parts.sensitive,
          profileEntryId: entry.id,
          ...(source && isStandardValueId(source)
            ? { standardValueId: source }
            : {}),
        }
      : { status: "missing", sensitive: parts.sensitive };
  }
  if (!entries.length) return { status: "missing", sensitive: parts.sensitive };
  if (itemIndex === undefined && entries.length > 1) {
    return { status: "ambiguous", sensitive: parts.sensitive };
  }
  const entry = entries[itemIndex ?? 0];
  if (
    entry &&
    parts.categoryId === "education" &&
    parts.sectionId === "university" &&
    parts.visibleWhen &&
    !parts.visibleWhen(entry.values)
  ) {
    return { status: "missing", sensitive: parts.sensitive };
  }
  if (entry && parts.disabledWhen?.(entry.values))
    return { status: "missing", sensitive: parts.sensitive };
  // A catalog-selected certificate has the catalog's issuer; the stored text
  // is never rewritten.
  const source =
    (key === CERTIFICATE_ISSUER_KEY && entry
      ? catalogCertificateIssuer(entry.identity, entry.values.name ?? "")
      : undefined) ?? entry?.values[parts.fieldId]?.trim();
  const value = source ? normalizeProfileOptionValue(key, source) : "";
  return value
    ? {
        status: "resolved",
        value,
        sensitive: parts.sensitive,
        ...(itemIndex !== undefined ? { profileEntryId: entry.id } : {}),
        ...(source && isStandardValueId(source)
          ? { standardValueId: source }
          : {}),
      }
    : { status: "missing", sensitive: parts.sensitive };
}

/**
 * 본교 or 분교 of a university row whose school was picked from the
 * current catalog; undefined for typed names or a detail naming both or none.
 */
function catalogCampusType(entry: ProfileEntry): string | undefined {
  const identity = entry.identity;
  if (
    identity?.status !== "selected" ||
    identity.catalogVersion !== CATALOG_VERSION ||
    identity.displayName !== entry.values.schoolName
  )
    return undefined;
  const school = getCatalogEntry(identity.catalogId);
  if (school?.kind !== "university" || school.name !== identity.displayName)
    return undefined;
  const labels = new Set(
    school.detail
      .split(" · ")
      .flatMap((part) =>
        ["본교", "분교"].filter((label) => part.startsWith(label)),
      ),
  );
  return labels.size === 1 ? [...labels][0] : undefined;
}

function derivedValue(
  profile: Profile,
  binding: Extract<ValueBinding, { type: "DERIVED" }>,
  itemIndex?: number,
): ValueBindingResolution {
  const recipe = binding.recipe;
  if (recipe === "UNIVERSITY_MAIN_MAJOR_CLASSIFICATION") {
    const key = binding.profileFieldKey;
    if (
      !key ||
      !/^education\.(university|graduateSchool)\.majorName$/.test(key)
    )
      return { status: "unknown", sensitive: false };
    const source = directValue(profile, key, itemIndex);
    return source.status === "resolved"
      ? { ...source, value: "주전공" }
      : source;
  }
  if (recipe === "UNIVERSITY_CAMPUS_TYPE") {
    if (binding.profileFieldKey !== "education.university.schoolName")
      return { status: "unknown", sensitive: false };
    const entries = profile.education.filter(
      (entry) => entry.sectionId === "university",
    );
    if (itemIndex === undefined && entries.length > 1)
      return { status: "ambiguous", sensitive: false };
    const entry = entries[itemIndex ?? 0];
    const campus = entry && catalogCampusType(entry);
    return campus
      ? {
          status: "resolved",
          value: campus,
          sensitive: false,
          profileEntryId: entry.id,
        }
      : { status: "missing", sensitive: false };
  }
  const majorRecipe =
    /^UNIVERSITY_ADDITIONAL_MAJOR_([12])_(NAME|CLASSIFICATION|FIELD)$/.exec(
      recipe,
    );
  if (majorRecipe) {
    const section = binding.profileFieldKey?.split(".")[1] ?? "university";
    const entries = profile.education.filter(
      (entry) => entry.sectionId === section,
    );
    if (itemIndex === undefined && entries.length > 1)
      return { status: "ambiguous", sensitive: false };
    const entry = entries[itemIndex ?? 0];
    const major =
      entry &&
      universityAdditionalMajors(entry.values)?.[Number(majorRecipe[1]) - 1];
    const value =
      majorRecipe[2] === "NAME"
        ? major?.name
        : majorRecipe[2] === "FIELD"
          ? major?.field
          : major?.classification;
    return major && value
      ? {
          status: "resolved",
          value,
          sensitive: false,
          profileEntryId: entry.id,
        }
      : { status: "missing", sensitive: false };
  }
  if (recipe === "CURRENT_OCCUPATION_STATUS") {
    const has = (
      entries: readonly ProfileEntry[],
      fieldId: string,
      words: readonly string[] = [],
    ) =>
      entries.some(({ values }) =>
        words.includes((values[fieldId] ?? "").replace(/\s+/g, "")),
      );
    const employed = has(
      profile.careers,
      "employmentStatus",
      EMPLOYMENT_STATUS_SYNONYMS.재직중,
    );
    const student = has(profile.education, "completionStatus", [
      "재학중",
      "재학",
    ]);
    // Both or neither: the profile does not say which one the applicant is.
    const value =
      employed === student
        ? undefined
        : employed
          ? binding.trueLabel
          : binding.falseLabel;
    return value
      ? { status: "resolved", value, sensitive: false }
      : { status: "missing", sensitive: false };
  }
  if (recipe === "BOOLEAN_YN") {
    if (!binding.profileFieldKey)
      return { status: "unknown", sensitive: false };
    const source = directValue(profile, binding.profileFieldKey);
    if (source.status !== "resolved") return source;
    const normalized = source.value.normalize("NFKC").trim().toLowerCase();
    const value = ["예", "대상", "해당", "있음", "y", "yes", "true"].includes(
      normalized,
    )
      ? (binding.trueLabel ?? "Y")
      : ["아니오", "비대상", "비해당", "없음", "n", "no", "false"].includes(
            normalized,
          )
        ? (binding.falseLabel ?? "N")
        : undefined;
    return value
      ? { ...source, value }
      : { status: "missing", sensitive: source.sensitive };
  }
  if (recipe === "YEAR_MONTH") {
    if (!binding.profileFieldKey)
      return { status: "unknown", sensitive: false };
    const source = directValue(profile, binding.profileFieldKey, itemIndex);
    if (source.status !== "resolved") return source;
    const match = source.value.trim().match(/^(\d{4}-\d{2})/);
    return match
      ? { status: "resolved", value: match[1], sensitive: source.sensitive }
      : { status: "missing", sensitive: source.sensitive };
  }
  if (recipe === "HANJA_FULL_NAME") {
    const family = profile.personal.hanjaFamilyName?.trim();
    const given = profile.personal.hanjaGivenName?.trim();
    return family && given
      ? { status: "resolved", value: `${family}${given}`, sensitive: false }
      : { status: "missing", sensitive: false };
  }
  const family = profile.personal.koreanFamilyName?.trim();
  const given = profile.personal.koreanGivenName?.trim();
  const englishFamily = profile.personal.englishFamilyName?.trim();
  const englishGiven = profile.personal.englishGivenName?.trim();
  const value =
    recipe === "KOREAN_FULL_NAME"
      ? family && given
        ? `${family}${given}`
        : undefined
      : recipe === "ENGLISH_FULL_NAME_GIVEN_FIRST"
        ? englishFamily && englishGiven
          ? `${englishGiven} ${englishFamily}`
          : undefined
        : englishFamily && englishGiven
          ? `${englishFamily} ${englishGiven}`
          : undefined;
  return value
    ? { status: "resolved", value, sensitive: false }
    : { status: "missing", sensitive: false };
}

const ALIAS_LOOKUP_FIELDS: ReadonlySet<string> = new Set([
  "veteran.veteran.veteranRelation",
  "disability.disability.disabilityGrade",
]);

/** The fixed choice of this field shown under this label, if any. */
function standardValueIdForLabel(key: string, label: string): string | undefined {
  const [categoryId, sectionId, fieldId] = key.split(".");
  const choice = PROFILE_CATEGORIES.find(({ id }) => id === categoryId)
    ?.sections.find(({ id }) => id === sectionId)
    ?.fields.find(({ id }) => id === fieldId)
    ?.options?.find((option) => typeof option !== "string" && option.label === label);
  return choice && typeof choice !== "string" ? choice.value : undefined;
}

function lookupValue(
  profile: Profile,
  binding: Extract<ValueBinding, { type: "LOOKUP" | "BUTTON_OPTION" }>,
  itemIndex?: number,
): ValueBindingResolution {
  const source = directValue(profile, binding.profileFieldKey, itemIndex);
  if (source.status !== "resolved") return source;
  // Interpret only the explicit gender LOOKUP aliases; leave DIRECT text intact.
  const gender = source.value.trim().toLowerCase();
  const genderAlias =
    binding.profileFieldKey === "personal.personal.gender"
      ? ["남", "남성", "남자", "m", "male"].includes(gender)
        ? "남성"
        : ["여", "여성", "여자", "f", "female"].includes(gender)
          ? "여성"
          : ""
      : "";
  // A choice also reaches a site that names it differently: 아들 → 자녀,
  // 중증 → 심한 장애인. Only these former free-text fields fall back to aliases.
  const choiceId = ALIAS_LOOKUP_FIELDS.has(binding.profileFieldKey)
    ? (source.standardValueId ??
      standardValueIdForLabel(binding.profileFieldKey, source.value))
    : undefined;
  const relationAlias = choiceId
    ? standardValueAliases(choiceId)
        .map((alias) => binding.optionMap[alias])
        .find((option): option is string => Boolean(option))
    : undefined;
  // 퇴직 was saved as 퇴사 before; site maps may name either one.
  const employmentAlias =
    binding.profileFieldKey === "careers.career.employmentStatus"
      ? Object.values(EMPLOYMENT_STATUS_SYNONYMS)
          .find((words) => words.includes(source.value.replace(/\s+/g, "")))
          ?.map((word) => binding.optionMap[word])
          .find((option): option is string => Boolean(option))
      : undefined;
  // A typed 만기전역 means the 만기제대 a site offers. A site map that lists
  // 전역 spellings itself has already decided what each one means.
  const dischargeAlias =
    binding.profileFieldKey === "military.military.dischargeType" &&
    !Object.keys(binding.optionMap).some((label) => label.endsWith("전역"))
      ? binding.optionMap[source.value.trim().replace(/전역$/, "제대")]
      : undefined;
  const value =
    binding.optionMap[source.value] ??
    binding.optionMap[standardValueLabel(source.value) ?? ""] ??
    (genderAlias ? binding.optionMap[genderAlias] : undefined) ??
    relationAlias ??
    employmentAlias ??
    dischargeAlias;
  return value
    ? {
        status: "resolved",
        value,
        sensitive: source.sensitive,
        ...(source.profileEntryId
          ? { profileEntryId: source.profileEntryId }
          : {}),
        ...(source.standardValueId
          ? { standardValueId: source.standardValueId }
          : {}),
      }
    : { status: "missing", sensitive: source.sensitive };
}

export function resolveValueBinding(
  profile: Profile,
  binding: ValueBinding,
  itemIndex?: number,
): ValueBindingResolution {
  if (binding.type === "DIRECT") {
    return directValue(profile, binding.profileFieldKey, itemIndex);
  }
  if (binding.type === "LOOKUP" || binding.type === "BUTTON_OPTION") {
    return lookupValue(profile, binding, itemIndex);
  }
  return derivedValue(profile, binding, itemIndex);
}
