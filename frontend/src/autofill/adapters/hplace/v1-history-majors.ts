import type { Profile } from "../../../profile/model";
import { universityAdditionalMajors } from "../../profile/university-additional-majors";
import {
  historyProfileSection,
  isSearchField,
  majorNameField,
  v1HistoryChipShows,
  type HistoryControl,
  type HistoryGroup,
  type MajorLine,
} from "./v1-history-controls";

export interface ProfileMajor {
  line: MajorLine;
  name: string;
  category: string;
  /** Profile field ids of the two values. */
  nameField: string;
  categoryField: string;
}

/** The profile majors of one school card, in line order: 주전공 first. */
export function v1ProfileMajors(
  profile: Profile,
  group: HistoryGroup,
  index: number,
): ProfileMajor[] {
  if (group !== "college" && group !== "graduateSchool") return [];
  const { sectionId } = historyProfileSection[group];
  const values = profile.education.filter((e) => e.sectionId === sectionId)[
    index
  ]?.values;
  if (!values) return [];
  const main: ProfileMajor = {
    line: 0,
    name: values.majorName?.replace(/\s+/g, " ").trim() ?? "",
    category: values.majorField?.trim() ?? "",
    nameField: "majorName",
    categoryField: "majorField",
  };
  return [
    main,
    ...(universityAdditionalMajors(values) ?? []).map(
      ({ name, field, classification }, i): ProfileMajor => ({
        line: (i + 1) as MajorLine,
        name: name.replace(/\s+/g, " "),
        category: field,
        nameField:
          classification === "복수전공" ? "additionalMajorName" : "minorName",
        categoryField:
          classification === "복수전공" ? "additionalMajorField" : "minorField",
      }),
    ),
  ];
}

/** The profile of the running analysis (browser-local). */
const profiles = new WeakMap<Document, Profile>();
export function rememberV1HistoryProfile(
  document: Document,
  profile: Profile,
): void {
  profiles.set(document, profile);
}

/**
 * A control of a major line may be written only while the line shows the
 * profile's own major for it: a line the applicant filled is left alone.
 */
export function v1MajorLineIsOurs({
  spec,
  field,
  group,
  index,
  row,
}: HistoryControl): boolean {
  if (!("line" in spec) || spec.line === undefined || isSearchField(field))
    return true;
  const document = row.ownerDocument;
  const profile = profiles.get(document);
  const name =
    profile && v1ProfileMajors(profile, group, index)[spec.line]?.name;
  return (
    !!name &&
    v1HistoryChipShows(document, group, index, majorNameField(spec.line), name)
  );
}
