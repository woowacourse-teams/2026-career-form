import type { Profile } from "../../profile/model";
import type { ReviewPlanItem } from "../review/review-plan";
import type { WriteProgress } from "./progress-model";
import { savedResultValues } from "./result-preview";

/** One written item of a completed section: its name beside what was saved. */
export interface SectionRow {
  readonly id: string;
  readonly label: string;
  /** Saved profile values, as the pending tab shows them. Empty when unknown. */
  readonly values: readonly string[];
  /** The field to move to; absent when the entry no longer maps to one. */
  readonly candidateId?: string;
}

export function sectionRow(
  entry: Pick<WriteProgress, "id" | "label">,
  item: ReviewPlanItem | undefined,
  profile: Profile | undefined,
): SectionRow {
  return {
    id: entry.id,
    label: entry.label,
    values: item
      ? savedResultValues(item, profile).map(({ value }) => value)
      : [],
    ...(item ? { candidateId: item.candidateId } : {}),
  };
}
