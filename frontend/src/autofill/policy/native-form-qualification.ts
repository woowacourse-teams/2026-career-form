import type { Profile, ProfileEntry } from "../../profile/model";
import type { ValueBindingResolution } from "../profile/value-binding";
import type { NativeField } from "./native-form-contract";

const LABEL = "검정고시";
/** The site's own code; the stored policies list only the other graduations. */
const CODE = "08";

export const isQualificationEntry = (entry: ProfileEntry | undefined) =>
  entry?.values.academicProcess === "대입 검정고시";

export const isHighSchoolGraduation = (field: NativeField | undefined) =>
  field?.type === "radio" &&
  field.binding.profileFieldKey === "education.highSchool.completionStatus";

/** The code the page must carry for a label of this field. */
export const nativeOptionCode = (field: NativeField, label: string) =>
  field.options?.[label] ??
  (isHighSchoolGraduation(field) && label === LABEL ? CODE : undefined);

/** The page locks the school fields after 검정고시 instead of opening them. */
export const locksSchoolFields = (
  field: NativeField,
  label: string | undefined,
) => isHighSchoolGraduation(field) && label === LABEL;

/** 졸업구분 of a 검정고시 profile: never its stored 졸업. */
export function qualificationGraduation(
  field: NativeField | undefined,
  profile: Profile,
): ValueBindingResolution | undefined {
  if (!isHighSchoolGraduation(field)) return undefined;
  const entries = profile.education.filter((e) => e.sectionId === "highSchool");
  return entries.length === 1 && isQualificationEntry(entries[0])
    ? {
        status: "resolved",
        value: LABEL,
        sensitive: false,
        profileEntryId: entries[0].id,
      }
    : undefined;
}
