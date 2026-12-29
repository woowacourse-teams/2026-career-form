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

type ProgressIdFor = (candidateId: string) => string | undefined;

/** The plan item an entry wrote, or none when its ID now names another field. */
export function entryItem(
  entry: Pick<WriteProgress, "id" | "candidateId">,
  reviewItems: readonly ReviewPlanItem[],
  progressIdFor: ProgressIdFor | undefined,
): ReviewPlanItem | undefined {
  // Never bind an earlier scan's candidate ID to a new field.
  return reviewItems.find(
    (item) =>
      item.candidateId === entry.candidateId &&
      (!progressIdFor || progressIdFor(item.candidateId) === entry.id),
  );
}

export function sectionLabel(entry: Pick<WriteProgress, "category">): string {
  return entry.category.replaceAll("·", "/");
}

/** The written items grouped by section, in the order they were written. */
export function completedSections(
  entries: readonly WriteProgress[],
  reviewItems: readonly ReviewPlanItem[],
  profile: Profile | undefined,
  progressIdFor: ProgressIdFor | undefined,
): { label: string; rows: SectionRow[] }[] {
  const sections = new Map<string, SectionRow[]>();
  for (const entry of entries) {
    const label = sectionLabel(entry);
    sections.set(label, [
      ...(sections.get(label) ?? []),
      sectionRow(entry, entryItem(entry, reviewItems, progressIdFor), profile),
    ]);
  }
  return [...sections].map(([label, rows]) => ({ label, rows }));
}
