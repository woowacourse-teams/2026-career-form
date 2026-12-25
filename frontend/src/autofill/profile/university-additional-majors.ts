import type { FieldValues } from "../../profile/model";

/** Compact slots preserve double-major then minor order without placeholder rows. */
export function universityAdditionalMajors(
  values: FieldValues,
): { name: string; field: string; classification: "복수전공" | "부전공" }[] | undefined {
  const majors: { name: string; field: string; classification: "복수전공" | "부전공" }[] = [];
  for (const [flag, field, category, classification] of [
    ["doubleMajorStatus", "additionalMajorName", "additionalMajorField", "복수전공"],
    ["minorStatus", "minorName", "minorField", "부전공"],
  ] as const) {
    const status = values[flag]?.trim() ?? "";
    const name = values[field]?.trim() ?? "";
    if ((status === "있음" || status === "") && name) majors.push({ name, field: values[category]?.trim() ?? "", classification });
    else if (!((status === "없음" || status === "") && name === ""))
      return undefined;
  }
  return majors;
}

const additionalMajorRecipe =
  /^UNIVERSITY_ADDITIONAL_MAJOR_([12])_(NAME|CLASSIFICATION|FIELD)$/;

/**
 * The profile field an additional-major recipe reads in this entry: its slot
 * holds 복수전공 or 부전공 depending on what the entry stores.
 */
export function additionalMajorFieldId(
  recipe: string,
  values: FieldValues,
): string | undefined {
  const [, slot, part] = additionalMajorRecipe.exec(recipe) ?? [];
  const major = slot && universityAdditionalMajors(values)?.[Number(slot) - 1];
  if (!major) return undefined;
  const double = major.classification === "복수전공";
  if (part === "NAME") return double ? "additionalMajorName" : "minorName";
  if (part === "FIELD") return double ? "additionalMajorField" : "minorField";
  return double ? "doubleMajorStatus" : "minorStatus";
}
