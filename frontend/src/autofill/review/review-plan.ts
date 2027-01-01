import { localWorkflowLog } from "../debug/local-workflow";
import {
  nativeProfileAssignment,
  nativeUnofferedEntries,
} from "../policy/native-form-row-assignment";
import {
  currentNativeOwner,
  nativeOwnership,
} from "../policy/native-form-collection";
import {
  nativeOptionPresence,
  nativeTarget,
} from "../policy/native-form-write";
import { nativeChoiceLabel } from "../policy/native-choice-label";
import {
  nativeOptionCode,
  qualificationGraduation,
} from "../policy/native-form-qualification";
import type { NativeSection } from "../policy/native-form-contract";
import { text } from "../policy/primitives";
import { executionPolicy } from "../workflow/execution-policy";
import { isSplitEmailMember } from "../dom/split-email";
import type { WriteFailureCode } from "../write/failure";
import { resolveDocumentCompany } from "../adapters/company";
import { withHplaceDisabilityNames } from "../adapters/hplace/disability-type";
import { v1SameExistingValue } from "../adapters/hplace/v1-basic-write";
import {
  v1HistoryCampusUnknown,
  v1HistorySameExistingValue,
} from "../adapters/hplace/v1-history-write";
import {
  lottePersonalSameExistingValue,
  withLotteMilitaryStatus,
} from "../adapters/lotte/personal-write";
import { lotteHistorySameExistingValue } from "../adapters/lotte/history-write";
import { lotteProfileAssignment } from "../adapters/lotte/profile-rows";
import { careerlinkPersonalSameValue } from "../adapters/careerlink/personal";
import { samsungSameValue, withSamsungStatus } from "../adapters/samsung/fields";
import {
  approveComponentGpaPairs,
  type ComponentGpaApproval,
} from "../policy/components/gpa";
import { customFieldValue } from "../dom/custom-field-value";
import {
  hasVisibleWriteElement,
  isVisibleWriteElement,
  readbackWriteElement,
} from "../dom/write-target";
import { normalizeDisplayName } from "../write/display-name";
import {
  isReadonlySearchEligible,
  observeReadonlySearch,
} from "../interaction";
import { normalized } from "../interaction/readonly-search";
import { isAutofillProfileFieldKey } from "../profile/profile-field-key";
import type {
  FieldAnalysis,
  FieldsAnalyzeResponse,
  MatchedFieldAnalysis,
  OptionCandidate,
} from "../api/types";
import type { CandidateRegistry } from "../dom/candidate-registry";
import type { FieldCandidateHandle } from "../dom/types";
import { enclosingBlockHeading } from "../dom/semantic-context";
import { PROFILE_CATEGORIES } from "../../profile/field-definitions";
import type {
  FieldValues,
  Profile,
  ProfileEntry,
  ProfileIdentity,
  ProfileCategoryId,
  RepeatedProfileCategoryId,
} from "../../profile/model";
import type { ValueBinding } from "../api/types";
import { resolveValueBinding } from "../profile/value-binding";
import { additionalMajorFieldId } from "../profile/university-additional-majors";
import {
  approveCatalogMatch,
  bindSearchIdentity,
} from "../profile/catalog-identity";
import {
  matchesApprovedCatalog,
  type ApprovedCatalogMatch,
} from "../profile/catalog-match";
import { catalogEvidenceForElement } from "../profile/catalog-evidence";
import { highSchoolSearchRegion } from "../profile/search-region";
import { languageTestSearchLanguage } from "../profile/search-language";
import {
  CERTIFICATE_ISSUER_KEY,
  sameIssuer,
} from "../../profile/certificate-issuer";
import { resolveChoiceOption } from "../profile/choice-option";
import {
  matchStandardOption,
  type StandardOptionMatch,
} from "../profile/standard-option-match";
import { schoolRegionSearchValues } from "../../profile/standard-values";
import type { SearchContextValue } from "../interaction/search-gate";
import { formatProfileDate } from "../profile/date-format";
import {
  buildLocalSearchValuePlan,
  type LocalSearchValuePlan,
} from "../profile/search-value-plan";
import type { DateTargetApproval } from "./date-target-format";
import {
  resolveDateTargetFormat,
  validateDateTargetValue,
} from "./date-target-format";
import type { CalendarApproval } from "./calendar-approval";
import { createCalendarApproval } from "./calendar-approval";
import { calendarSurfaceFor } from "../interaction/calendar-surface";
import { dayCalendarSurfaceFor } from "../interaction/day-calendar-surface";
import {
  calendarUnitProbeSurfaceFor,
  type CalendarUnitProbeSurface,
} from "../interaction/calendar-unit-probe";
import { calendarUnitEvidence } from "../interaction/calendar-unit";
import type { CalendarRepeatRowIdentity } from "./calendar-approval";
import {
  createDayCalendarApproval,
  type DayCalendarApproval,
} from "./day-calendar-approval";
import {
  createDialogDateApproval,
  dialogDateButtonValue,
  isDialogDateButton,
  type DialogDateApproval,
} from "../interaction/dialog-date-picker";
import { assignMixedRows } from "../dom/mixed-section-rows";
import { genericFormGroupFor } from "../dom/generic-form-groups";
import { genericReasonText } from "../generic/grade-reason-text";

/** Choice controls whose current choice the site may have picked by default. */
const SITE_CHOICE_COMMANDS: ReadonlySet<string> = new Set([
  "CHECK_RADIO",
  "CHECK_CHECKBOX",
  "SELECT_OPTION",
]);
export type ProfileValueResolution =
  | {
      status: "resolved";
      value: string;
      sensitive: boolean;
      profileEntryId?: string;
    }
  | { status: "missing"; sensitive: boolean }
  | { status: "ambiguous"; sensitive: boolean }
  | { status: "unknown"; sensitive: false };

/**
 * A readonly calendar whose page names no date unit. The stored full date is
 * approved; the calendar opened at execution decides month or day.
 */
export interface CalendarUnitProbe extends CalendarUnitProbeSurface {
  originalDate: string;
  profileFieldKey?: string;
  profileEntryId?: string;
  itemIndex?: number;
  repeatRow: CalendarRepeatRowIdentity;
}

/** Profile keys that name a stored entry: its school, test or certificate. */
const CATALOG_IDENTITY_KEY = /\.(name|schoolName|testName)$/;

export type UnavailableQualityReason =
  "UNSUPPORTED_FORMAT" | "UNSUPPORTED_CONTROL";

export type ReviewItemStatus =
  "available" | "needs-review" | "conflict" | "unavailable";

export interface ReviewPlanItem {
  /** The page's own section title, for a field no profile field describes. */
  pageSection?: string;
  candidateId: string;
  fieldLabel: string;
  profileFieldKey?: string;
  /** The profile field an additional major's recipe read, for its label. */
  labelFieldKey?: string;
  profileEntryId?: string;
  itemIndex?: number;
  currentValue: string;
  profileValue?: string;
  previewValue: string;
  status: ReviewItemStatus;
  selected: boolean;
  disabled: boolean;
  revealed: boolean;
  reason: string;
  /** Generic-path only: the grade of the field. Static paths never set it. */
  genericGrade?: "AUTO" | "REVIEW" | "BLOCKED";
  /** Generic-path only: the grade reason or section failure code. */
  genericReasonCode?: string;
  /** Generic-path only: the control is hidden on the page; display filter only. */
  hiddenFromReview?: boolean;
  /** Generic-path only: selected by the developer "확인 필요 포함" setting. */
  includedByDeveloper?: boolean;
  /** Generic-path only: why the address search left this field to the user. */
  addressManualReason?: string;
  /**
   * Generic-path only: the stored entry this field matched belongs to another
   * table or block, so the field holds no saved value.
   */
  entryOfOtherGroup?: true;
  failureCode?: WriteFailureCode;
  /**
   * Why an unavailable item with a stored profile value cannot be written.
   * Absent means the profile value itself is missing.
   */
  qualityReason?: UnavailableQualityReason;
  analysis?: MatchedFieldAnalysis;
  dateApproval?: DateTargetApproval;
  calendarApproval?: CalendarApproval;
  /** Separate approval for readonly year-month-day calendars. */
  dayCalendarApproval?: DayCalendarApproval;
  /** Readonly calendar whose month or day unit is read after opening. */
  calendarUnitProbe?: CalendarUnitProbe;
  /** Separate approval for date buttons that open their own dialog. */
  dialogDateApproval?: DialogDateApproval;
  componentGpaApproval?: ComponentGpaApproval;
  verifiedFreshDefaultValue?: string;
  /** Local-only approved search forms; never include these values in API requests. */
  searchValuePlan?: LocalSearchValuePlan;
  /** Local-only same-entry high-school region label; never include in API requests. */
  searchRegion?: string;
  /** Local-only same-entry language of an exam name; never include in API requests. */
  searchLanguage?: string;
  /** Explicit local profile selection; never serialize to the backend. */
  searchIdentity?: ProfileIdentity;
  /** Approved local evidence for one catalog entry; never part of API requests. */
  catalogMatch?: ApprovedCatalogMatch;
  /** Generic search only: other stored values of the same entry; local only. */
  searchContextValues?: readonly SearchContextValue[];
}

export interface ReviewPlan {
  status: "ready" | "partial" | "blocked";
  items: ReviewPlanItem[];
}

export function reviewItemsForDisplay(
  items: readonly ReviewPlanItem[],
): ReviewPlanItem[] {
  return items
    .map((item, index) => ({ item, index }))
    .filter(
      ({ item }) =>
        !item.hiddenFromReview &&
        (item.status !== "unavailable" || item.genericGrade !== undefined),
    )
    .sort((left, right) => {
      const leftOrder = left.item.status === "available" ? 0 : 1;
      const rightOrder = right.item.status === "available" ? 0 : 1;
      return leftOrder - rightOrder || left.index - right.index;
    })
    .map(({ item }) => item);
}

interface ProfileFieldParts {
  categoryId: ProfileCategoryId;
  sectionId: string;
  fieldId: string;
  sensitive: boolean;
  repeatable: boolean;
  topLevel: boolean;
  inputType: string;
}

function profileFieldParts(value: string): ProfileFieldParts | undefined {
  const [categoryId, sectionId, fieldId, ...rest] = value.split(".");
  if (rest.length > 0 || !categoryId || !sectionId || !fieldId)
    return undefined;

  const category = PROFILE_CATEGORIES.find(
    (candidate) => candidate.id === categoryId,
  );
  const section = category?.sections.find(
    (candidate) => candidate.id === sectionId,
  );
  const field =
    section?.fields.find((candidate) => candidate.id === fieldId) ??
    category?.topLevelFields?.find((candidate) => candidate.id === fieldId);
  if (!category || !section || !field || field.id === "evidenceDocumentPath") {
    return undefined;
  }

  return {
    categoryId: category.id,
    sectionId: section.id,
    fieldId: field.id,
    sensitive: category.sensitive,
    repeatable: category.repeatable,
    topLevel:
      category.topLevelFields?.some(
        (candidate) => candidate.id === field.id,
      ) === true,
    inputType: field.inputType,
  };
}

/** The other stored values of the repeatable entry a search field belongs to. */
function entryContextValues(
  profile: Profile,
  profileFieldKey: string,
  profileEntryId: string | undefined,
): SearchContextValue[] {
  const [categoryId, , fieldId] = profileFieldKey.split(".");
  const entries = (profile as unknown as Record<string, unknown>)[
    categoryId ?? ""
  ];
  if (!profileEntryId || !Array.isArray(entries)) return [];
  const entry = (entries as ProfileEntry[]).find(
    ({ id }) => id === profileEntryId,
  );
  return Object.entries(entry?.values ?? {}).flatMap(([id, value]) =>
    id !== fieldId && value?.trim()
      ? [{ key: `${categoryId}.${entry!.sectionId}.${id}`, value }]
      : [],
  );
}

function valueAt(values: FieldValues, fieldId: string): string | undefined {
  const value = values[fieldId];
  return value && value.trim() ? value : undefined;
}

export function resolveProfileFieldValue(
  profile: Profile,
  profileFieldKey: string,
  itemIndex?: number,
): ProfileValueResolution {
  const parts = profileFieldParts(profileFieldKey);
  if (!parts) return { status: "unknown", sensitive: false };

  if (!parts.repeatable) {
    const value = valueAt(
      profile[parts.categoryId] as FieldValues,
      parts.fieldId,
    );
    return value
      ? { status: "resolved", value, sensitive: parts.sensitive }
      : { status: "missing", sensitive: parts.sensitive };
  }

  const entries = profile[parts.categoryId as RepeatedProfileCategoryId];
  const matchingEntries = entries.filter(
    (entry) => entry.sectionId === parts.sectionId,
  );
  if (matchingEntries.length === 0) {
    return { status: "missing", sensitive: parts.sensitive };
  }
  if (itemIndex === undefined && matchingEntries.length > 1) {
    return { status: "ambiguous", sensitive: parts.sensitive };
  }
  const entry = matchingEntries[itemIndex ?? 0];
  if (!entry) return { status: "missing", sensitive: parts.sensitive };
  const value = valueAt(entry.values, parts.fieldId);
  return value
    ? {
        status: "resolved",
        value,
        sensitive: parts.sensitive,
        ...(itemIndex !== undefined ? { profileEntryId: entry.id } : {}),
      }
    : { status: "missing", sensitive: parts.sensitive };
}

/** Native radios carry site codes (50, LEAVE) while profile values are policy
 * labels. A single checked radio whose normalized label maps to exactly its
 * own code reads as that label; anything else keeps the raw code so a foreign
 * value still conflicts. The 작성안함 empty radio stays empty. */
function nativeRadioValue(handle: FieldCandidateHandle): string | undefined {
  const field = nativeOwnership(handle)?.field;
  if (field?.type !== "radio" || handle.candidate.control !== "radio") return;
  const radios = handle.elements.filter(
    (element): element is HTMLInputElement =>
      element instanceof HTMLInputElement,
  );
  const checked = radios.filter((radio) => radio.checked);
  if (checked.length !== 1) return;
  const labelOf = (radio: HTMLInputElement) =>
    text(radio.labels?.[0]?.textContent);
  const [radio] = checked;
  const label = labelOf(radio);
  if (radio.value === "")
    return field.emptyRadioLabel && label === field.emptyRadioLabel
      ? ""
      : undefined;
  return label &&
    nativeOptionCode(field, label) === radio.value &&
    radios.filter((other) => labelOf(other) === label).length === 1 &&
    radios.filter((other) => other.value === radio.value).length === 1
    ? label
    : radio.value;
}

const NATIVE_DECIMAL = /^\d+(?:\.\d+)?$/;

/** A native number input keeps the normalized decimal the run wrote (3.65 for
 * 3.650); the same number is not an existing value. */
/** The page already shows the profile value in the site's own format (e.g. a dotted date). */
function sameNativeTarget(
  handle: FieldCandidateHandle,
  page: string,
  profile: string,
  language: string | undefined,
): boolean {
  return (
    handle.owner === "native" &&
    nativeTarget(handle, profile, language) === page.trim()
  );
}
function sameNativeDecimal(
  handle: FieldCandidateHandle,
  page: string,
  profile: string,
): boolean {
  const left = page.trim(),
    right = profile.trim();
  return (
    nativeOwnership(handle)?.field.type === "number" &&
    NATIVE_DECIMAL.test(left) &&
    NATIVE_DECIMAL.test(right) &&
    Number(left) === Number(right)
  );
}

function dialogDateButtonOf(
  handle: FieldCandidateHandle,
): HTMLButtonElement | undefined {
  const button =
    handle.candidate.element === "custom" &&
    handle.candidate.control === "button" &&
    handle.elements.length === 0 &&
    handle.customElements?.length === 1
      ? handle.customElements[0]
      : undefined;
  return button && isDialogDateButton(button) ? button : undefined;
}

function currentValue(handle: FieldCandidateHandle): string {
  const dialogButton = dialogDateButtonOf(handle);
  if (dialogButton) return dialogDateButtonValue(dialogButton);
  const customValue = customFieldValue(handle);
  if (customValue !== undefined) return customValue;
  const nativeRadio = nativeRadioValue(handle);
  if (nativeRadio !== undefined) return nativeRadio;
  if (
    handle.candidate.control === "radio" ||
    handle.candidate.control === "checkbox"
  ) {
    const visible = hasVisibleWriteElement(handle);
    return handle.elements
      .filter(
        (element): element is HTMLInputElement =>
          element instanceof HTMLInputElement &&
          element.checked &&
          (!visible || isVisibleWriteElement(element)),
      )
      .map((element) => element.value)
      .join(", ");
  }
  const select = readbackWriteElement(handle);
  if (select instanceof HTMLSelectElement) {
    const selected = select.selectedOptions[0];
    return selected?.value ? (selected.textContent ?? "") : "";
  }
  return select?.value ?? "";
}

export const NATIVE_OPTION_ABSENT_REASON =
  "지원서 선택지에 프로필 값과 같은 항목이 없어 자동 기입하지 않았습니다.";
const NATIVE_UNOFFERED_ROW_REASON =
  "지원서 선택지에 없는 항목이라 행을 추가하지 않았습니다.";

/**
 * Whether a native select/radio offers the profile label (C9). Search,
 * search-gated (options arrive with the result) and disabled controls (the
 * row gate is still closed) are left to the write-time checks.
 */
function nativeChoicePresence(
  handle: FieldCandidateHandle,
  label: string,
): "present" | "absent" | "structural" | undefined {
  const owner = currentNativeOwner(handle);
  if (
    !owner ||
    owner.field.search ||
    owner.field.gate ||
    (owner.field.type !== "select" && owner.field.type !== "radio") ||
    handle.elements.some((element) => element.matches(":disabled"))
  )
    return;
  return nativeOptionPresence(owner, handle, label);
}

/**
 * The option a static adapter writes for a standard value. A site that offers
 * none of the value's own names may still offer the name its LOOKUP maps to
 * (해병대 → 해병); only a single exact match counts.
 */
function matchAdapterOption(
  binding: ValueBinding,
  standardValueId: string,
  siteLabel: string,
  options: readonly OptionCandidate[],
): StandardOptionMatch {
  const match = matchStandardOption(standardValueId, options);
  if (match.status !== "none" || binding.type !== "LOOKUP") return match;
  const named = options.filter(({ displayName }) => displayName === siteLabel);
  return named.length === 1 ? { status: "unique", option: named[0] } : match;
}

/** Profile entries left without a row because the tenant does not offer
 * their row driver label (C9, H4): reported once each, never written. */
function nativeUnofferedItems(
  analysis: FieldsAnalyzeResponse,
  profile: Profile,
  registry: CandidateRegistry,
): ReviewPlanItem[] {
  const sections = new Map<
    string,
    { document: Document; section: NativeSection }
  >();
  for (const field of analysis.fields) {
    const lookup = registry.lookupField(field.candidateId);
    if (lookup.status !== "ready" && lookup.status !== "blocked") continue;
    const owner = nativeOwnership(lookup.handle);
    if (owner?.section.rows && !sections.has(owner.section.id))
      sections.set(owner.section.id, {
        document: owner.row.ownerDocument,
        section: owner.section,
      });
  }
  return [...sections.values()].flatMap(({ document, section }) =>
    nativeUnofferedEntries(document, section, profile).map(
      ({ field, index, entryId, value }) => ({
        candidateId: `native-unoffered-${section.id}-${index}`,
        fieldLabel: field.label,
        ...(field.binding.profileFieldKey
          ? { profileFieldKey: field.binding.profileFieldKey }
          : {}),
        profileEntryId: entryId,
        itemIndex: index,
        currentValue: "",
        profileValue: value,
        previewValue: value,
        status: "unavailable" as const,
        selected: false,
        disabled: true,
        revealed: false,
        reason: NATIVE_UNOFFERED_ROW_REASON,
        failureCode: "OPTION_UNMATCHED" as const,
      }),
    ),
  );
}

function unavailableItem(
  candidateId: string,
  fieldLabel: string,
  reason: string,
  analysis?: MatchedFieldAnalysis,
  qualityReason?: UnavailableQualityReason,
): ReviewPlanItem {
  localWorkflowLog("review-unavailable", {
    key:
      analysis?.valueBinding?.type === "DIRECT" ||
      analysis?.valueBinding?.type === "LOOKUP"
        ? analysis.valueBinding.profileFieldKey
        : undefined,
    reason,
  });
  return {
    candidateId,
    fieldLabel,
    currentValue: "",
    previewValue: "입력 예정 값 없음",
    status: "unavailable",
    selected: false,
    disabled: true,
    revealed: false,
    reason,
    ...(analysis ? { analysis } : {}),
    ...(qualityReason ? { qualityReason } : {}),
  };
}

function labelFor(candidateId: string, registry: CandidateRegistry): string {
  const lookup = registry.lookupField(candidateId);
  if (lookup.status === "ready" || lookup.status === "blocked") {
    return lookup.handle.candidate.displayName ?? "지원서 필드";
  }
  return "지원서 필드";
}

function certificateSearchValuePlan(
  profile: Profile,
  profileFieldKey: string,
  profileEntryId: string | undefined,
  originalName: string,
): LocalSearchValuePlan | undefined {
  if (
    profileFieldKey !== "certifications.certificate.name" ||
    !profileEntryId
  ) {
    return undefined;
  }
  const gradeCandidates = profile.certifications
    .filter(
      (entry) =>
        entry.sectionId === "certificate" && entry.id === profileEntryId,
    )
    .map((entry) => ({
      profileEntryId: entry.id,
      grade: entry.values.grade ?? "",
    }));
  return buildLocalSearchValuePlan({
    profileEntryId,
    originalName,
    gradeCandidates,
  });
}

/**
 * A single editable input without a calendar widget whose accepted date
 * format, read from its own type, placeholder and constraints, is year-month.
 */
function isYearMonthOnlyTarget(handle: FieldCandidateHandle): boolean {
  const element = handle.elements[0];
  if (handle.elements.length !== 1 || !(element instanceof HTMLInputElement))
    return false;
  if (calendarSurfaceFor(element) || dayCalendarSurfaceFor(element))
    return false;
  const target = resolveDateTargetFormat(handle);
  return (
    target.status === "resolved" &&
    (target.format === "YYYY-MM" || target.format === "YYYY.MM")
  );
}

/**
 * A SELECT_DATE target that is a plain editable year-month-only control needs
 * no calendar interaction: plan it as an ordinary text write so the date
 * format path derives and validates YYYY-MM. Anything else is unchanged.
 */
function withYearMonthWritePlan(
  analysis: FieldAnalysis,
  registry: CandidateRegistry,
  generic: boolean,
): FieldAnalysis {
  if (
    !generic ||
    analysis.matchType === "NO_MATCH" ||
    analysis.interactionStatus !== "READY" ||
    analysis.writePlan?.command !== "SELECT_DATE"
  )
    return analysis;
  const binding =
    analysis.valueBinding ??
    (analysis.profileFieldKey
      ? { type: "DIRECT" as const, profileFieldKey: analysis.profileFieldKey }
      : undefined);
  if (
    binding?.type !== "DIRECT" ||
    profileFieldParts(binding.profileFieldKey)?.inputType !== "date"
  )
    return analysis;
  const lookup = registry.lookupField(analysis.candidateId);
  return lookup.status === "ready" && isYearMonthOnlyTarget(lookup.handle)
    ? { ...analysis, writePlan: { command: "SET_TEXT" } }
    : analysis;
}

function itemForAnalysis(
  analysis: FieldAnalysis,
  profile: Profile,
  registry: CandidateRegistry,
  ignoreCurrentValueCandidateIds: ReadonlySet<string>,
  freshDefaultCandidateIds: ReadonlySet<string>,
  normalizeDirectValue?: (profileFieldKey: string, value: string) => string,
  generic = true,
  components = false,
  ungroupedRows: ReadonlySet<string> = new Set(),
  singleRowEntryOffsets?: ReadonlyMap<string, number>,
): ReviewPlanItem {
  const lookup = registry.lookupField(analysis.candidateId);
  const handle = "handle" in lookup ? lookup.handle : undefined;
  const item = itemForResolvedAnalysis(
    withHplaceDisabilityNames(
      withSamsungStatus(
        withLotteMilitaryStatus(
          withYearMonthWritePlan(analysis, registry, generic),
          handle,
          profile,
        ),
        handle,
        profile,
      ),
      handle,
    ),
    profile,
    registry,
    ignoreCurrentValueCandidateIds,
    freshDefaultCandidateIds,
    normalizeDirectValue,
    generic,
    components,
    ungroupedRows,
    singleRowEntryOffsets,
  );
  return withAdditionalMajorLabel(item, profile, handle?.itemIndex);
}

/** 복수전공 and 부전공 share their recipes: name the one this entry stores. */
function withAdditionalMajorLabel(
  item: ReviewPlanItem,
  profile: Profile,
  rowIndex: number | undefined,
): ReviewPlanItem {
  const binding = item.analysis?.valueBinding;
  if (binding?.type !== "DERIVED") return item;
  const section = binding.profileFieldKey?.split(".")[1];
  const itemIndex = item.itemIndex ?? rowIndex;
  const entry = profile.education.filter((e) => e.sectionId === section)[
    itemIndex ?? 0
  ];
  const fieldId = entry && additionalMajorFieldId(binding.recipe, entry.values);
  return fieldId
    ? {
        ...item,
        ...(itemIndex === undefined ? {} : { itemIndex }),
        labelFieldKey: `education.${section}.${fieldId}`,
      }
    : item;
}

function ungroupedRowKey(sectionId: string | undefined, categoryId: string) {
  return `${sectionId ?? ""}\u0000${categoryId}`;
}

/** Section direct fields covering two or more fields of one repeated category form one implicit row. */
function ungroupedRepeatRows(
  analysis: FieldsAnalyzeResponse,
  registry: CandidateRegistry,
): ReadonlySet<string> {
  const fieldIds = new Map<string, Set<string>>();
  for (const field of analysis.fields) {
    if (field.matchType === "NO_MATCH") continue;
    const key =
      field.valueBinding?.type === "DIRECT"
        ? field.valueBinding.profileFieldKey
        : field.profileFieldKey;
    const parts = key ? profileFieldParts(key) : undefined;
    const lookup = registry.lookupField(field.candidateId);
    if (
      !parts?.repeatable ||
      parts.topLevel ||
      !("handle" in lookup) ||
      lookup.handle.itemId !== undefined
    )
      continue;
    const row = ungroupedRowKey(lookup.handle.sectionId, parts.categoryId);
    fieldIds.set(row, (fieldIds.get(row) ?? new Set()).add(parts.fieldId));
  }
  return new Set(
    [...fieldIds].filter(([, ids]) => ids.size > 1).map(([row]) => row),
  );
}

function itemForResolvedAnalysis(
  analysis: FieldAnalysis,
  profile: Profile,
  registry: CandidateRegistry,
  ignoreCurrentValueCandidateIds: ReadonlySet<string>,
  freshDefaultCandidateIds: ReadonlySet<string>,
  normalizeDirectValue?: (profileFieldKey: string, value: string) => string,
  generic = true,
  components = false,
  ungroupedRows: ReadonlySet<string> = new Set(),
  singleRowEntryOffsets?: ReadonlyMap<string, number>,
): ReviewPlanItem {
  const fieldLabel = labelFor(analysis.candidateId, registry);
  const local = registry.lookupField(analysis.candidateId);
  if ("handle" in local && local.handle.unsupportedReason)
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      local.handle.unsupportedReason,
    );
  if (analysis.matchType === "NO_MATCH") {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "handle" in local &&
        local.handle.candidate.domName === "hplace.detail.englishName"
        ? "영문 이름 순서 안내 없음"
        : "연결할 프로필 항목이 없습니다.",
    );
  }
  if (analysis.interactionStatus !== "READY" || !analysis.writePlan) {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "현재 상태에서는 안전하게 입력할 수 없습니다.",
      analysis,
    );
  }

  const lookup = registry.lookupField(analysis.candidateId);
  const componentDocument =
    "handle" in lookup
      ? (lookup.handle.elements[0] ?? lookup.handle.customElements?.[0])
          ?.ownerDocument
      : undefined;
  const component = componentDocument
    ? executionPolicy(componentDocument)?.componentPolicy
    : undefined;
  const searchCommand = analysis.writePlan.command === "SEARCH_SELECTION";
  const componentSearch =
    components &&
    searchCommand &&
    analysis.mappingStatus === "ADAPTER_VERIFIED" &&
    ((analysis.valueBinding?.type === "DIRECT" &&
      isAutofillProfileFieldKey(analysis.valueBinding.profileFieldKey)) ||
      (analysis.valueBinding?.type === "DERIVED" &&
        /^UNIVERSITY_ADDITIONAL_MAJOR_[12]_NAME$/.test(
          analysis.valueBinding.recipe,
        ))) &&
    lookup.status === "ready" &&
    !!component &&
    (new RegExp(component.patterns.searchField).test(
      lookup.handle.candidate.domName ?? "",
    ) ||
      (component.scopedSearches ?? []).some(
        (rule) =>
          lookup.handle.candidate.domName === rule.name &&
          lookup.handle.candidate.displayName === rule.label &&
          analysis.valueBinding!.profileFieldKey === rule.key,
      ));
  if (
    searchCommand &&
    !componentSearch &&
    (!generic ||
      analysis.mappingStatus !== "LLM_SUGGESTED" ||
      analysis.valueBinding?.type !== "DIRECT" ||
      !isAutofillProfileFieldKey(analysis.valueBinding.profileFieldKey))
  ) {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "검색 대상의 프로필 연결과 실행 경로를 확인할 수 없습니다.",
      analysis,
    );
  }
  const readonlySearch =
    analysis.mappingStatus === "LLM_SUGGESTED" &&
    analysis.writePlan.command === "SEARCH_SELECTION" &&
    lookup.status === "blocked" &&
    lookup.reason === "readonly" &&
    isReadonlySearchEligible(
      lookup.handle,
      lookup.handle.elements[0]!.ownerDocument,
    );
  const readonlyCalendar =
    analysis.writePlan.command === "SELECT_DATE" &&
    lookup.status === "blocked" &&
    lookup.reason === "readonly";
  if (
    (searchCommand && !readonlySearch && !componentSearch) ||
    (lookup.status !== "ready" && !readonlySearch && !readonlyCalendar)
  ) {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      analysis.writePlan.command === "SEARCH_SELECTION" &&
        lookup.status === "blocked" &&
        lookup.reason === "readonly"
        ? observeReadonlySearch(lookup.handle).status === "ambiguous"
          ? "검색 버튼이 여러 개여서 원래 입력칸과 유일하게 연결할 수 없습니다."
          : "원래 입력칸과 같은 필드 그룹에서 안전한 검색 버튼을 찾지 못했습니다."
        : "지원서 필드 상태가 변경되었거나 입력할 수 없습니다.",
      analysis,
    );
  }

  const binding: ValueBinding | undefined =
    analysis.valueBinding ??
    (analysis.profileFieldKey
      ? { type: "DIRECT", profileFieldKey: analysis.profileFieldKey }
      : undefined);
  if (!binding) {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "프로필 값 연결 방식이 없습니다.",
      analysis,
    );
  }
  const parts =
    binding.type === "DERIVED" &&
    /^UNIVERSITY_ADDITIONAL_MAJOR_[12]_(NAME|CLASSIFICATION|FIELD)$/.test(
      binding.recipe,
    )
      ? profileFieldParts(
          binding.profileFieldKey ?? "education.university.additionalMajorName",
        )
      : binding.profileFieldKey
        ? profileFieldParts(binding.profileFieldKey)
        : undefined;
  const qualification = qualificationGraduation(
    nativeOwnership(lookup.handle)?.field,
    profile,
  );
  // Lotte keeps 전문대학 and 대학교 entries of one profile section in
  // separate page groups, so its rows name their entry the same way.
  const nativeIndex =
    nativeProfileAssignment(lookup.handle, profile) ??
    lotteProfileAssignment(lookup.handle, profile);
  if (typeof nativeIndex === "object") {
    const item = unavailableItem(
      analysis.candidateId,
      fieldLabel,
      nativeIndex.reason,
      analysis,
    );
    // A retained row keeps its matched entry, so the result can tell a value
    // the page already holds from one that really differs.
    const retained =
      nativeIndex.index !== undefined
        ? (qualification ??
          resolveValueBinding(profile, binding, nativeIndex.index))
        : undefined;
    if (nativeIndex.index === undefined) return item;
    const searchLanguage = languageTestSearchLanguage(
      profile,
      binding.profileFieldKey,
      nativeIndex.index,
    );
    const retainedValue =
      retained?.status === "resolved"
        ? (nativeChoiceLabel(
            nativeOwnership(lookup.handle)?.field,
            binding.type === "DIRECT" && normalizeDirectValue
              ? normalizeDirectValue(binding.profileFieldKey, retained.value)
              : retained.value,
            lookup.handle.elements,
          ) ?? retained.value)
        : undefined;
    return {
      ...item,
      itemIndex: nativeIndex.index,
      ...(retained?.status === "resolved"
        ? {
            ...(binding.type === "DIRECT"
              ? { profileFieldKey: binding.profileFieldKey }
              : {}),
            ...(retained.profileEntryId
              ? { profileEntryId: retained.profileEntryId }
              : {}),
            currentValue: currentValue(lookup.handle),
            profileValue: retainedValue!,
            previewValue: retainedValue!,
            ...(searchLanguage ? { searchLanguage } : {}),
          }
        : {}),
    };
  }
  let itemIndex = nativeIndex ?? lookup.handle.itemIndex;
  let firstEntrySingleRow = false;
  let spareRowIndex: number | undefined;
  // A mixed-section row is bound through its local assignment (C8).
  const mixed = lookup.handle.mixedSectionRow;
  if (mixed?.isKindSelect) {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "학력 구분은 행 준비 단계에서 처리했습니다.",
      analysis,
    );
  }
  const mixedRow = mixed
    ? assignMixedRows(profile, mixed.group)[mixed.rowIndex]
    : undefined;
  if (mixed) {
    if (
      !mixedRow?.optionText ||
      assignMixedRows(profile, mixed.group).length !== mixed.rowCount ||
      mixed.selectedKind !== mixedRow.optionText ||
      parts?.sectionId !== mixedRow.sectionId
    ) {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "학력 행의 구분과 저장된 프로필 항목이 일치하지 않아 안전하게 연결할 수 없습니다.",
        analysis,
      );
    }
    itemIndex = mixedRow.sectionIndex;
  }
  // A field inside a repeated row whose group boundary could not be proven
  // has a row but no index; it must not fall back to the sole profile entry.
  const unindexedRepeatRow =
    lookup.handle.itemId !== undefined && lookup.handle.itemIndex === undefined;
  if (
    nativeIndex === undefined &&
    !mixedRow &&
    parts?.repeatable &&
    !parts.topLevel
  ) {
    const profileEntries = profile[
      parts.categoryId as RepeatedProfileCategoryId
    ].filter((entry) => entry.sectionId === parts.sectionId);
    const formItemCount = registry.fieldItemCount(analysis.candidateId);
    // A single box refilled after each saved entry binds the next entry.
    const entryOffset = generic
      ? singleRowEntryOffsets?.get(`${parts.categoryId}.${parts.sectionId}`)
      : undefined;
    // Structure preparation has finished. A remaining single row without an
    // available add control can offer entry zero, but only with user approval.
    // Section direct fields that form one implicit row are that single row too.
    firstEntrySingleRow =
      generic &&
      analysis.mappingStatus === "LLM_SUGGESTED" &&
      lookup.handle.owner !== "legacy" &&
      (formItemCount === 1 ||
        (!formItemCount &&
          lookup.handle.itemId === undefined &&
          ungroupedRows.has(
            ungroupedRowKey(lookup.handle.sectionId, parts.categoryId),
          ))) &&
      profileEntries.length > 1 &&
      (itemIndex === undefined || itemIndex === 0);
    if (firstEntrySingleRow) {
      const element = lookup.handle.elements[0];
      const addControl = element && genericFormGroupFor(element)?.action;
      firstEntrySingleRow =
        !addControl ||
        !isVisibleWriteElement(addControl) ||
        addControl.matches(":disabled, [inert], [inert] *");
    }
    // The page may already offer more rows than there are stored entries. A
    // row with a proven index then binds to the entry at the same position;
    // rows past the last entry have no value and stay empty.
    const spareRows =
      analysis.mappingStatus === "LLM_SUGGESTED" &&
      lookup.handle.owner !== "legacy" &&
      lookup.handle.itemIndex !== undefined &&
      !unindexedRepeatRow &&
      formItemCount !== undefined &&
      formItemCount > profileEntries.length &&
      profileEntries.length > 0;
    if (
      entryOffset !== undefined &&
      (firstEntrySingleRow ||
        (profileEntries.length === 1 && !unindexedRepeatRow)) &&
      entryOffset >= profileEntries.length
    ) {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "입력할 프로필 값이 없습니다.",
        analysis,
      );
    }
    if (firstEntrySingleRow) {
      itemIndex = entryOffset ?? 0;
    } else if (spareRows) {
      itemIndex = lookup.handle.itemIndex;
      if (itemIndex! >= profileEntries.length) spareRowIndex = itemIndex;
    } else if (profileEntries.length === 1 && !unindexedRepeatRow) {
      itemIndex = entryOffset ?? 0;
    }
    const soleUngroupedProfileEntry =
      itemIndex === 0 &&
      (formItemCount === undefined || formItemCount === 0) &&
      profileEntries.length === 1;
    if (
      itemIndex === undefined ||
      (!soleUngroupedProfileEntry &&
        !firstEntrySingleRow &&
        !spareRows &&
        (formItemCount === undefined ||
          formItemCount !== profileEntries.length))
    ) {
      localWorkflowLog("repeat-count-mismatch", {
        category: parts.categoryId,
        formItemCount: formItemCount ?? -1,
        profileEntries: profileEntries.length,
        itemIndex: itemIndex ?? -1,
        unindexedRepeatRow,
      });
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "반복 입력 행과 저장된 프로필 항목의 개수가 달라 안전하게 연결할 수 없습니다.",
        analysis,
      );
    }
  }

  const singleRowReview: Partial<ReviewPlanItem> = firstEntrySingleRow
    ? {
        genericGrade: "REVIEW",
        genericReasonCode: "FIRST_ENTRY_SINGLE_ROW",
        status: "needs-review",
        selected: false,
        reason: genericReasonText("FIRST_ENTRY_SINGLE_ROW"),
      }
    : {};
  const boundProfileValue =
    qualification ?? resolveValueBinding(profile, binding, itemIndex);
  if (boundProfileValue.status !== "resolved") {
    const reason =
      boundProfileValue.status === "ambiguous"
        ? "반복 프로필 항목을 하나로 안전하게 결정할 수 없습니다."
        : "입력할 프로필 값이 없습니다.";
    const item = unavailableItem(
      analysis.candidateId,
      fieldLabel,
      reason,
      analysis,
    );
    // A native row bound to its own entry, or a spare row past the last
    // entry, keeps its index, so another entry's value is never reported as
    // this row's saved value.
    const ownIndex =
      typeof nativeIndex === "number" ? nativeIndex : spareRowIndex;
    return ownIndex === undefined ? item : { ...item, itemIndex: ownIndex };
  }
  const catalogSource =
    binding.type !== "DERIVED"
      ? resolveValueBinding(
          profile,
          { type: "DIRECT", profileFieldKey: binding.profileFieldKey },
          itemIndex,
        )
      : undefined;
  const searchIdentity =
    binding.type !== "DERIVED" && catalogSource?.status === "resolved"
      ? bindSearchIdentity(
          profile,
          binding.profileFieldKey,
          catalogSource.profileEntryId,
          catalogSource.value,
        )
      : undefined;
  const catalogApproval =
    binding.type !== "DERIVED" && catalogSource?.status === "resolved"
      ? approveCatalogMatch(
          searchIdentity,
          binding.profileFieldKey,
          catalogSource.value,
        )
      : undefined;
  if (
    binding.type !== "DERIVED" &&
    CATALOG_IDENTITY_KEY.test(binding.profileFieldKey)
  ) {
    const category = binding.profileFieldKey.split(".")[0];
    const pool =
      category === "education"
        ? profile.education
        : category === "languages"
          ? profile.languages
          : category === "certifications"
            ? profile.certifications
            : [];
    localWorkflowLog("catalog-identity", {
      key: binding.profileFieldKey,
      itemIndex: itemIndex ?? -1,
      source: catalogSource?.status ?? "none",
      hasEntryId:
        catalogSource?.status === "resolved" && !!catalogSource.profileEntryId,
      entriesWithIdentity: pool.filter((entry) => !!entry.identity).length,
      entries: pool.length,
      identity: searchIdentity?.status ?? "none",
      approval: catalogApproval?.status ?? "none",
    });
  }
  if (catalogApproval?.status === "invalid")
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "선택한 항목의 식별 정보를 확인할 수 없습니다. 프로필에서 다시 선택해 주세요.",
      analysis,
    );
  const catalogMatch =
    catalogApproval?.status === "selected" ? catalogApproval.match : undefined;
  let dateApproval: DateTargetApproval | undefined;
  let calendarApproval: CalendarApproval | undefined;
  let dayCalendarApproval: DayCalendarApproval | undefined;
  let calendarUnitProbe: CalendarUnitProbe | undefined;
  let dialogDateApproval: DialogDateApproval | undefined;
  let finalizedProfileValue = boundProfileValue;
  const dialogButton =
    generic && analysis.writePlan.command === "SELECT_DATE"
      ? dialogDateButtonOf(lookup.handle)
      : undefined;
  if (dialogButton) {
    if (binding.type !== "DIRECT" || parts?.inputType !== "date")
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "달력 버튼과 프로필 날짜 연결을 확인할 수 없습니다.",
        analysis,
        "UNSUPPORTED_CONTROL",
      );
    try {
      dialogDateApproval = createDialogDateApproval({
        target: dialogButton,
        originalDate: boundProfileValue.value,
        profileFieldKey: binding.profileFieldKey,
        ...(boundProfileValue.profileEntryId
          ? { profileEntryId: boundProfileValue.profileEntryId }
          : {}),
        ...(itemIndex !== undefined ? { itemIndex } : {}),
      });
    } catch {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "달력 버튼의 대상이나 저장된 날짜를 확인할 수 없습니다.",
        analysis,
        "UNSUPPORTED_CONTROL",
      );
    }
  }
  if (
    generic &&
    analysis.writePlan.command === "SELECT_DATE" &&
    !dialogButton
  ) {
    if (
      binding.type !== "DIRECT" ||
      parts?.inputType !== "date" ||
      lookup.handle.elements.length !== 1 ||
      !(lookup.handle.elements[0] instanceof HTMLInputElement)
    ) {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "월 달력 대상과 프로필 날짜 연결을 확인할 수 없습니다.",
        analysis,
        "UNSUPPORTED_CONTROL",
      );
    }
    const calendarTarget = lookup.handle.elements[0];
    const repeatRow = {
      itemId: lookup.handle.itemId,
      itemGroupId: lookup.handle.itemGroupId,
      itemIndex,
    };
    const daySurface = dayCalendarSurfaceFor(calendarTarget);
    if (daySurface && calendarSurfaceFor(calendarTarget)) {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "월 달력과 연월일 달력이 함께 연결되어 있어 날짜 단위를 하나로 확인할 수 없습니다.",
        analysis,
        "UNSUPPORTED_CONTROL",
      );
    }
    if (daySurface) {
      try {
        dayCalendarApproval = createDayCalendarApproval({
          target: calendarTarget,
          originalDate: boundProfileValue.value,
          profileFieldKey: binding.profileFieldKey,
          profileEntryId: boundProfileValue.profileEntryId,
          itemIndex,
          repeatRow,
        });
      } catch {
        return unavailableItem(
          analysis.candidateId,
          fieldLabel,
          "읽기 전용 연월일 달력의 대상, 날짜 형식 또는 소유권을 확인할 수 없습니다.",
          analysis,
          "UNSUPPORTED_CONTROL",
        );
      }
      finalizedProfileValue = {
        ...boundProfileValue,
        value: dayCalendarApproval.displayValue,
      };
    } else if (!calendarSurfaceFor(calendarTarget)) {
      const probeSurface = calendarUnitProbeSurfaceFor(calendarTarget);
      if (probeSurface) {
        if (
          formatProfileDate(boundProfileValue.value, "YYYY-MM-DD").status !==
          "resolved"
        )
          return unavailableItem(
            analysis.candidateId,
            fieldLabel,
            "달력에 사용할 저장된 날짜를 확인할 수 없습니다.",
            analysis,
            "UNSUPPORTED_FORMAT",
          );
        calendarUnitProbe = {
          ...probeSurface,
          originalDate: boundProfileValue.value,
          profileFieldKey: binding.profileFieldKey,
          ...(boundProfileValue.profileEntryId
            ? { profileEntryId: boundProfileValue.profileEntryId }
            : {}),
          ...(itemIndex !== undefined ? { itemIndex } : {}),
          repeatRow,
        };
      } else if (calendarUnitEvidence(calendarTarget) === undefined) {
        return unavailableItem(
          analysis.candidateId,
          fieldLabel,
          "읽기 전용 달력의 날짜 단위(연월 또는 연월일)와 여는 버튼을 확인할 수 없습니다.",
          analysis,
          "UNSUPPORTED_CONTROL",
        );
      }
    }
  }
  if (
    generic &&
    analysis.writePlan.command === "SELECT_DATE" &&
    !dayCalendarApproval &&
    !calendarUnitProbe &&
    binding.type === "DIRECT" &&
    lookup.handle.elements[0] instanceof HTMLInputElement
  ) {
    const source = formatProfileDate(boundProfileValue.value, "YYYY-MM");
    if (source.status !== "resolved") {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        `달력에 사용할 원본 날짜를 확인할 수 없습니다: ${source.reason}`,
        analysis,
        "UNSUPPORTED_FORMAT",
      );
    }
    try {
      calendarApproval = createCalendarApproval({
        target: lookup.handle.elements[0],
        originalDate: boundProfileValue.value,
        targetYearMonth: source.value,
        profileFieldKey: binding.profileFieldKey,
        profileEntryId: boundProfileValue.profileEntryId,
        itemIndex,
        repeatRow: {
          itemId: lookup.handle.itemId,
          itemGroupId: lookup.handle.itemGroupId,
          itemIndex,
        },
      });
    } catch {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        // A day-unit field reaches here only when its day calendar was not found.
        calendarUnitEvidence(lookup.handle.elements[0])?.unit === "day"
          ? "읽기 전용 연월일 달력의 대상과 여는 버튼을 확인할 수 없습니다."
          : "읽기 전용 월 달력의 대상과 소유권을 확인할 수 없습니다.",
        analysis,
        "UNSUPPORTED_CONTROL",
      );
    }
    finalizedProfileValue = { ...boundProfileValue, value: source.value };
  }
  if (
    generic &&
    analysis.writePlan.command !== "SELECT_DATE" &&
    binding.type === "DIRECT" &&
    parts?.inputType === "date"
  ) {
    const target = resolveDateTargetFormat(lookup.handle);
    if (target.status !== "resolved") {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        `날짜 입력 형식을 확인할 수 없습니다: ${target.reason}`,
        analysis,
        "UNSUPPORTED_FORMAT",
      );
    }
    const converted = formatProfileDate(boundProfileValue.value, target.format);
    if (converted.status !== "resolved") {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        `저장된 날짜를 변환할 수 없습니다: ${converted.reason}`,
        analysis,
        "UNSUPPORTED_FORMAT",
      );
    }
    const validation = validateDateTargetValue(
      target.approval,
      converted.value,
    );
    if (validation.status !== "valid") {
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        `날짜 입력값이 대상 조건과 맞지 않습니다: ${validation.reason}`,
        analysis,
        "UNSUPPORTED_FORMAT",
      );
    }
    dateApproval = target.approval;
    finalizedProfileValue = { ...boundProfileValue, value: converted.value };
  }
  const profileValue =
    binding.type === "DIRECT" &&
    normalizeDirectValue &&
    !dateApproval &&
    !dayCalendarApproval &&
    !calendarUnitProbe &&
    !dialogDateApproval
      ? {
          ...finalizedProfileValue,
          value: normalizeDirectValue(
            binding.profileFieldKey,
            finalizedProfileValue.value,
          ),
        }
      : finalizedProfileValue;

  const adapterOptionMatch =
    !generic &&
    analysis.writePlan.command === "SELECT_OPTION" &&
    profileValue.standardValueId
      ? matchAdapterOption(
          binding,
          profileValue.standardValueId,
          profileValue.value,
          lookup.handle.candidate.options ?? [],
        )
      : undefined;
  const genericOptionMatch =
    generic &&
    binding.type === "DIRECT" &&
    (analysis.writePlan.command === "SELECT_OPTION" ||
      analysis.writePlan.command === "CHECK_RADIO")
      ? resolveChoiceOption(
          binding.profileFieldKey,
          profileValue.standardValueId ?? profileValue.value,
          lookup.handle.candidate.options,
          {
            militaryStatus: profile.military.militaryStatus,
            militaryType: profile.military.militaryType,
            militaryRank: profile.military.militaryRank,
          },
        )
      : undefined;
  const liveOptionMatch = adapterOptionMatch ?? genericOptionMatch;
  const nativeLabel = nativeChoiceLabel(
    nativeOwnership(lookup.handle)?.field,
    profileValue.value,
    lookup.handle.elements,
  );
  if (
    nativeLabel === undefined ||
    (profileValue.standardValueId &&
      liveOptionMatch &&
      (liveOptionMatch.status === "none" ||
        liveOptionMatch.status === "ambiguous"))
  ) {
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "지원서 선택값을 하나로 확인할 수 없어 자동 기입하지 않았습니다.",
      analysis,
    );
  }
  let resolvedProfileValue =
    liveOptionMatch?.status === "unique"
      ? { ...profileValue, value: liveOptionMatch.option.displayName }
      : { ...profileValue, value: nativeLabel };
  const choiceReview =
    genericOptionMatch?.status === "unique" &&
    (genericOptionMatch.reason === "GRADE_OTHER_OPTION" ||
      (binding.type === "DIRECT" &&
        binding.profileFieldKey.startsWith("military.military.") &&
        normalizeDisplayName(profileValue.value) !==
          normalizeDisplayName(genericOptionMatch.option.displayName)));
  const catalogChoices =
    catalogMatch &&
    !(lookup.handle.buttonDropdown && catalogMatch.requiredDetail) &&
    (analysis.writePlan.command === "SELECT_OPTION" ||
      (analysis.writePlan.command === "SET_TEXT" &&
        lookup.handle.elements[0]?.getAttribute("role") === "combobox"))
      ? (lookup.handle.candidate.options ?? []).filter((option) => {
          const element = lookup.handle.optionElements.get(option.optionId);
          const evidence = element
            ? catalogEvidenceForElement(
                element,
                element instanceof HTMLOptionElement
                  ? (element.parentElement?.parentElement ??
                      element.parentElement ??
                      element)
                  : (element.parentElement ?? element),
                option.displayName,
              )
            : { label: option.displayName };
          return matchesApprovedCatalog(catalogMatch, evidence);
        })
      : undefined;
  if (catalogChoices) {
    if (catalogChoices.length !== 1)
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "선택한 항목과 일치하는 지원서 선택지를 하나로 확인할 수 없습니다.",
        analysis,
      );
    resolvedProfileValue = {
      ...profileValue,
      value: catalogChoices[0].displayName,
    };
  }
  if (
    generic &&
    lookup.handle.buttonDropdown &&
    !catalogMatch?.requiredDetail
  ) {
    const matches = (lookup.handle.candidate.options ?? []).filter(
      (option) =>
        normalizeDisplayName(option.displayName) ===
        normalizeDisplayName(resolvedProfileValue.value),
    );
    if (analysis.writePlan.command !== "SELECT_OPTION" || matches.length !== 1)
      return unavailableItem(
        analysis.candidateId,
        fieldLabel,
        "지원서 드롭다운의 일치 옵션을 하나로 확인할 수 없습니다.",
        analysis,
      );
    const option = matches[0];
    if (option)
      resolvedProfileValue = {
        ...resolvedProfileValue,
        value: option.displayName,
      };
  }
  const searchContextValues =
    searchCommand && binding.type === "DIRECT"
      ? entryContextValues(
          profile,
          binding.profileFieldKey,
          resolvedProfileValue.profileEntryId,
        )
      : [];
  const searchValuePlan =
    searchCommand && binding.type === "DIRECT"
      ? certificateSearchValuePlan(
          profile,
          binding.profileFieldKey,
          resolvedProfileValue.profileEntryId,
          resolvedProfileValue.value,
        )
      : undefined;
  const searchRegion =
    binding.type === "DIRECT"
      ? highSchoolSearchRegion(
          profile,
          binding.profileFieldKey,
          resolvedProfileValue.profileEntryId,
        )
      : undefined;
  const searchLanguage = languageTestSearchLanguage(
    profile,
    binding.profileFieldKey,
    itemIndex,
  );

  const pageValue = currentValue(lookup.handle);
  const verifiedFreshDefault =
    components &&
    freshDefaultCandidateIds.has(analysis.candidateId) &&
    analysis.mappingStatus === "ADAPTER_VERIFIED" &&
    analysis.writePlan.command === "SELECT_BUTTON_OPTION" &&
    !!(component?.freshDefaults ?? []).some(
      (rule) =>
        rule.binding === binding.type &&
        rule.key ===
          (binding.type === "DERIVED"
            ? binding.recipe
            : binding.profileFieldKey) &&
        new RegExp(rule.pattern).test(lookup.handle.candidate.domName ?? "") &&
        pageValue.trim() === rule.value,
    );
  const hasConflict =
    !ignoreCurrentValueCandidateIds.has(analysis.candidateId) &&
    !verifiedFreshDefault &&
    pageValue.trim().length > 0 &&
    (searchCommand
      ? !(
          binding.type === "DIRECT" &&
          binding.profileFieldKey.endsWith(".schoolRegion")
            ? schoolRegionSearchValues(resolvedProfileValue.value)
            : [resolvedProfileValue.value]
        ).some((value) => normalized(pageValue) === normalized(value))
      : pageValue.trim() !== resolvedProfileValue.value.trim() &&
        // A site's own spelling of the same issuer is not a different value.
        !(
          generic &&
          analysis.mappingStatus === "LLM_SUGGESTED" &&
          binding.type === "DIRECT" &&
          binding.profileFieldKey === CERTIFICATE_ISSUER_KEY &&
          sameIssuer(pageValue, resolvedProfileValue.value)
        ) &&
        // Sites often redisplay a written date (202003 → 2020-03); the same
        // year, month and day is the same value, not a conflicting one.
        !(
          dateApproval &&
          pageValue.replace(/\D/g, "") ===
            resolvedProfileValue.value.replace(/\D/g, "")
        ) &&
        !sameNativeDecimal(
          lookup.handle,
          pageValue,
          resolvedProfileValue.value,
        ) &&
        !sameNativeTarget(
          lookup.handle,
          pageValue,
          resolvedProfileValue.value,
          searchLanguage,
        ) &&
        !v1SameExistingValue(
          lookup.handle,
          { analysis },
          pageValue,
          resolvedProfileValue.value,
        ) &&
        !v1HistorySameExistingValue(
          lookup.handle,
          { analysis },
          pageValue,
          resolvedProfileValue.value,
        ) &&
        !lottePersonalSameExistingValue(
          lookup.handle,
          { analysis },
          pageValue,
          resolvedProfileValue.value,
        ) &&
        !lotteHistorySameExistingValue(
          lookup.handle,
          { analysis },
          pageValue,
          resolvedProfileValue.value,
        ) &&
        !careerlinkPersonalSameValue(
          lookup.handle,
          { analysis },
          pageValue,
          resolvedProfileValue.value,
        ) &&
        !samsungSameValue(
          lookup.handle,
          { analysis },
          pageValue,
          resolvedProfileValue.value,
        ));
  if (hasConflict) {
    // A site default is one of the control's own choices; a value that is no
    // choice of the dropdown came from elsewhere and stays protected.
    const replacesSiteChoice =
      generic &&
      SITE_CHOICE_COMMANDS.has(analysis.writePlan.command) &&
      (analysis.writePlan.command !== "SELECT_OPTION" ||
        (lookup.handle.candidate.options ?? []).some(
          (option) => option.displayName.trim() === pageValue.trim(),
        ));
    return {
      candidateId: analysis.candidateId,
      fieldLabel,
      ...(binding.type === "DIRECT" ||
      (binding.type !== "DERIVED" && catalogMatch)
        ? { profileFieldKey: binding.profileFieldKey }
        : {}),
      ...(resolvedProfileValue.profileEntryId
        ? { profileEntryId: resolvedProfileValue.profileEntryId }
        : {}),
      ...(itemIndex !== undefined ? { itemIndex } : {}),
      currentValue: pageValue,
      profileValue: resolvedProfileValue.value,
      previewValue: resolvedProfileValue.value,
      status: "conflict",
      // A choice control (radio, dropdown, checkbox) often shows a choice the
      // site picked before the applicant arrived. The profile choice replaces
      // it; the writer still stops if the page changes away from this choice.
      selected: replacesSiteChoice,
      disabled: false,
      revealed: true,
      reason: replacesSiteChoice
        ? "지원서에 선택된 값을 프로필 값으로 바꿉니다."
        : "지원서에 기존 값이 있습니다.",
      ...singleRowReview,
      ...(firstEntrySingleRow ? { status: "conflict" as const } : {}),
      analysis,
      ...(dateApproval ? { dateApproval } : {}),
      ...(calendarApproval ? { calendarApproval } : {}),
      ...(dayCalendarApproval ? { dayCalendarApproval } : {}),
      ...(calendarUnitProbe ? { calendarUnitProbe } : {}),
      ...(dialogDateApproval ? { dialogDateApproval } : {}),
      ...(searchValuePlan ? { searchValuePlan } : {}),
      ...(searchContextValues.length ? { searchContextValues } : {}),
      ...(searchRegion ? { searchRegion } : {}),
      ...(searchLanguage ? { searchLanguage } : {}),
      ...(searchIdentity
        ? { searchIdentity, ...(catalogMatch ? { catalogMatch } : {}) }
        : {}),
    };
  }
  // Preselect only when the write-time search compares results with the stored
  // name or its exact grade-appended form. Alternative query forms (certificate
  // name+grade splits, region aliases, approved catalog queries) can select a
  // different name.
  const selectsOriginalSearchName =
    generic &&
    searchCommand &&
    binding.type === "DIRECT" &&
    !catalogMatch &&
    !binding.profileFieldKey.endsWith(".schoolRegion") &&
    (!searchValuePlan ||
      searchValuePlan.forms.every(
        (form) =>
          form.kind === "original-exact" || form.kind === "name-with-grade",
      ));
  const optionPresence = nativeChoicePresence(
    lookup.handle,
    resolvedProfileValue.value,
  );
  if (optionPresence === "absent") {
    return {
      ...unavailableItem(
        analysis.candidateId,
        fieldLabel,
        NATIVE_OPTION_ABSENT_REASON,
        analysis,
      ),
      ...(binding.type === "DIRECT"
        ? { profileFieldKey: binding.profileFieldKey }
        : {}),
      ...(resolvedProfileValue.profileEntryId
        ? { profileEntryId: resolvedProfileValue.profileEntryId }
        : {}),
      ...(itemIndex !== undefined ? { itemIndex } : {}),
      currentValue: pageValue,
      profileValue: resolvedProfileValue.value,
      previewValue: resolvedProfileValue.value,
      failureCode: "OPTION_UNMATCHED",
    };
  }
  if (optionPresence === "structural")
    return unavailableItem(
      analysis.candidateId,
      fieldLabel,
      "지원서 선택값을 하나로 확인할 수 없어 자동 기입하지 않았습니다.",
      analysis,
    );
  if (analysis.autofillPolicy === "CONDITIONAL") {
    return {
      candidateId: analysis.candidateId,
      fieldLabel,
      ...(binding.type === "DIRECT" ||
      (binding.type !== "DERIVED" && catalogMatch)
        ? { profileFieldKey: binding.profileFieldKey }
        : {}),
      ...(resolvedProfileValue.profileEntryId
        ? { profileEntryId: resolvedProfileValue.profileEntryId }
        : {}),
      ...(itemIndex !== undefined ? { itemIndex } : {}),
      currentValue: pageValue,
      profileValue: resolvedProfileValue.value,
      previewValue: resolvedProfileValue.value,
      status: selectsOriginalSearchName ? "available" : "needs-review",
      selected: selectsOriginalSearchName,
      disabled: false,
      revealed: true,
      reason: selectsOriginalSearchName
        ? "검색 결과에서 저장된 값과 정확히 일치하는 항목만 선택해 입력합니다."
        : "지원서 조건을 확인한 뒤 선택해 주세요.",
      ...singleRowReview,
      analysis,
      ...(verifiedFreshDefault
        ? { verifiedFreshDefaultValue: component!.labels.defaultMajor }
        : {}),
      ...(dateApproval ? { dateApproval } : {}),
      ...(calendarApproval ? { calendarApproval } : {}),
      ...(dayCalendarApproval ? { dayCalendarApproval } : {}),
      ...(calendarUnitProbe ? { calendarUnitProbe } : {}),
      ...(dialogDateApproval ? { dialogDateApproval } : {}),
      ...(searchValuePlan ? { searchValuePlan } : {}),
      ...(searchContextValues.length ? { searchContextValues } : {}),
      ...(searchRegion ? { searchRegion } : {}),
      ...(searchLanguage ? { searchLanguage } : {}),
      ...(searchIdentity
        ? { searchIdentity, ...(catalogMatch ? { catalogMatch } : {}) }
        : {}),
    };
  }
  return {
    candidateId: analysis.candidateId,
    fieldLabel,
    ...(binding.type === "DIRECT" ||
    (binding.type !== "DERIVED" && catalogMatch)
      ? { profileFieldKey: binding.profileFieldKey }
      : {}),
    ...(resolvedProfileValue.profileEntryId
      ? { profileEntryId: resolvedProfileValue.profileEntryId }
      : {}),
    ...(itemIndex !== undefined ? { itemIndex } : {}),
    currentValue: pageValue,
    profileValue: resolvedProfileValue.value,
    previewValue: resolvedProfileValue.value,
    status: choiceReview ? "needs-review" : "available",
    // A calendar target whose approval was built from a complete profile date
    // (format resolved by the calendar surface) is a format difference, not an
    // ambiguity, so it is auto-selected. Conflicts returned earlier.
    selected: choiceReview
      ? false
      : analysis.writePlan.command === "SELECT_DATE"
        ? generic &&
          !!(
            calendarApproval ||
            dayCalendarApproval ||
            calendarUnitProbe ||
            dialogDateApproval
          )
        : true,
    disabled: false,
    revealed: true,
    reason: choiceReview
      ? genericOptionMatch?.status === "unique" &&
        genericOptionMatch.reason === "GRADE_OTHER_OPTION"
        ? genericReasonText("GRADE_OTHER_OPTION")
        : "프로필 병역 정보에 맞는 지원서 선택지예요. 맞는지 확인한 뒤 포함해 주세요."
      : analysis.writePlan.command === "SELECT_DATE"
        ? currentValue(lookup.handle).trim() === finalizedProfileValue.value
          ? dayCalendarApproval
            ? "지원서에 같은 날짜가 이미 입력되어 있습니다."
            : "지원서에 같은 연월이 이미 입력되어 있습니다."
          : calendarUnitProbe
            ? "달력을 열어 연월 또는 연월일 단위를 확인한 뒤 저장된 날짜를 선택해 입력합니다."
            : dayCalendarApproval || dialogDateApproval
              ? "달력을 열어 저장된 날짜를 선택해 입력합니다."
              : calendarApproval
                ? "달력을 열어 저장된 연월을 선택해 입력합니다."
                : "달력 연월을 확인한 뒤 선택해 주세요."
        : "저장된 값과 지원서 필드가 명확히 연결되었습니다.",
    ...singleRowReview,
    analysis,
    ...(verifiedFreshDefault
      ? { verifiedFreshDefaultValue: component!.labels.defaultMajor }
      : {}),
    ...(dateApproval ? { dateApproval } : {}),
    ...(calendarApproval ? { calendarApproval } : {}),
    ...(dayCalendarApproval ? { dayCalendarApproval } : {}),
    ...(calendarUnitProbe ? { calendarUnitProbe } : {}),
    ...(dialogDateApproval ? { dialogDateApproval } : {}),
    ...(searchValuePlan ? { searchValuePlan } : {}),
    ...(searchContextValues.length ? { searchContextValues } : {}),
    ...(searchRegion ? { searchRegion } : {}),
    ...(searchLanguage ? { searchLanguage } : {}),
    ...(searchIdentity
      ? { searchIdentity, ...(catalogMatch ? { catalogMatch } : {}) }
      : {}),
  };
}

function splitEmailMember(
  field: FieldAnalysis,
  registry: CandidateRegistry,
): boolean {
  if (field.matchType !== "MATCH" || field.mappingStatus !== "LLM_SUGGESTED")
    return false;
  const key = field.valueBinding?.profileFieldKey ?? field.profileFieldKey;
  if (key !== "contact.contact.email") return false;
  const lookup = registry.lookupField(field.candidateId);
  if (lookup.status !== "ready" && lookup.status !== "blocked") return false;
  const [element, ...rest] = lookup.handle.elements;
  return !!element && rest.length === 0 && isSplitEmailMember(element);
}

function repeatedProfileFieldKey(item: ReviewPlanItem): string | undefined {
  return (
    item.analysis?.valueBinding?.profileFieldKey ??
    item.analysis?.profileFieldKey ??
    item.profileFieldKey
  );
}

function repeatedBindingKey(item: ReviewPlanItem): string | undefined {
  if (item.analysis?.mappingStatus !== "LLM_SUGGESTED") return undefined;
  const profileFieldKey = repeatedProfileFieldKey(item);
  return item.profileEntryId && profileFieldKey
    ? `${item.profileEntryId}:${profileFieldKey}`
    : undefined;
}

/** A writable choice item whose options hold exactly the value it writes. */
function choiceMatchesEntry(
  item: ReviewPlanItem,
  handle: FieldCandidateHandle,
): boolean {
  const command = item.analysis?.writePlan?.command;
  return (
    item.status !== "unavailable" &&
    (command === "SELECT_OPTION" || command === "CHECK_RADIO") &&
    item.profileValue !== undefined &&
    (handle.candidate.options ?? []).filter(
      (option) =>
        normalizeDisplayName(option.displayName) ===
        normalizeDisplayName(item.profileValue!),
    ).length === 1
  );
}

interface EntryBinding {
  item: ReviewPlanItem;
  handle: FieldCandidateHandle;
  /** The repeat group of rows the field belongs to. */
  group: string;
  /** The stage or group block around the field, or its repeat group. */
  block: Element | string;
}

/** Some binding key of one entry is bound from more than one unit. */
function sharedAcross(
  bindings: readonly EntryBinding[],
  unitOf: (binding: EntryBinding) => unknown,
): boolean {
  const unitsByKey = new Map<string, Set<unknown>>();
  for (const binding of bindings) {
    const key = repeatedBindingKey(binding.item)!;
    unitsByKey.set(
      key,
      (unitsByKey.get(key) ?? new Set()).add(unitOf(binding)),
    );
  }
  return [...unitsByKey.values()].some((units) => units.size > 1);
}

function unitsWith(
  bindings: readonly EntryBinding[],
  unitOf: (binding: EntryBinding) => unknown,
  evidence: (binding: EntryBinding) => boolean,
): Set<unknown> {
  return new Set(bindings.filter(evidence).map(unitOf));
}

const choiceEvidence = ({ item, handle }: EntryBinding) =>
  choiceMatchesEntry(item, handle);
const identityEvidence = ({ item }: EntryBinding) =>
  CATALOG_IDENTITY_KEY.test(repeatedProfileFieldKey(item)!);

/**
 * One stored entry bound from several stage blocks belongs to the only block
 * that binds its identity field, or, when no block does, to the only block
 * whose choice control offers that entry's value. Inside that block, an entry
 * bound from rows of several repeat groups belongs to the only group whose
 * choice offers the value. Returns the items of the other blocks and groups;
 * without exactly one owner, none.
 */
function itemsOfOtherRepeatGroups(
  items: readonly ReviewPlanItem[],
  registry: CandidateRegistry,
): Set<ReviewPlanItem> {
  const byEntry = new Map<string, EntryBinding[]>();
  for (const item of items) {
    if (!repeatedBindingKey(item) || item.status === "unavailable") continue;
    const lookup = registry.lookupField(item.candidateId);
    if (lookup.status !== "ready" && lookup.status !== "blocked") continue;
    const { handle } = lookup;
    const entry = `${repeatedProfileFieldKey(item)!.split(".")[0]}:${item.profileEntryId}`;
    const group = `${handle.sectionId}::${handle.itemGroupId ?? ""}`;
    const element = handle.elements[0] ?? handle.customElements?.[0];
    const bindings = byEntry.get(entry) ?? [];
    bindings.push({
      item,
      handle,
      group,
      block: (element && enclosingBlockHeading(element)?.container) ?? group,
    });
    byEntry.set(entry, bindings);
  }
  const others = new Set<ReviewPlanItem>();
  const blockOf = ({ block }: EntryBinding) => block;
  const groupOf = ({ group }: EntryBinding) => group;
  for (const entryBindings of byEntry.values()) {
    let bindings = entryBindings;
    if (sharedAcross(bindings, blockOf)) {
      const identified = unitsWith(bindings, blockOf, identityEvidence);
      const owners = identified.size
        ? identified
        : unitsWith(bindings, blockOf, choiceEvidence);
      if (owners.size === 1) {
        for (const binding of bindings)
          if (!owners.has(binding.block)) others.add(binding.item);
        bindings = bindings.filter(({ block }) => owners.has(block));
      }
    }
    if (!sharedAcross(bindings, groupOf)) continue;
    const owners = unitsWith(bindings, groupOf, choiceEvidence);
    if (owners.size !== 1) continue;
    for (const binding of bindings)
      if (!owners.has(binding.group)) others.add(binding.item);
  }
  return others;
}

function rejectDuplicateRepeatedBindings(
  items: ReviewPlanItem[],
  registry: CandidateRegistry,
): ReviewPlanItem[] {
  const otherGroups = itemsOfOtherRepeatGroups(items, registry);
  const counts = new Map<string, number>();
  items.forEach((item) => {
    const key = repeatedBindingKey(item);
    if (key && !otherGroups.has(item))
      counts.set(key, (counts.get(key) ?? 0) + 1);
  });
  const rejected = new Map<string, number>();
  const resolved = new Map<string, number>();
  const result = items.map((item): ReviewPlanItem => {
    const key = repeatedBindingKey(item);
    if (!key) return item;
    const category = repeatedProfileFieldKey(item)!.split(".")[0]!;
    if (otherGroups.has(item)) {
      resolved.set(category, (resolved.get(category) ?? 0) + 1);
      return {
        ...item,
        profileEntryId: undefined,
        profileValue: undefined,
        previewValue: "",
        entryOfOtherGroup: true,
        status: "unavailable",
        selected: false,
        disabled: true,
        reason:
          "같은 프로필 항목이 다른 입력 표에 연결되어 이 표에는 자동 입력하지 않았습니다.",
      };
    }
    if (counts.get(key) === 1 || item.status === "unavailable") return item;
    rejected.set(category, (rejected.get(category) ?? 0) + 1);
    return {
      ...item,
      status: "unavailable",
      selected: false,
      disabled: true,
      reason:
        "같은 반복 프로필 항목이 여러 지원서 행에 연결되어 자동 입력하지 않았습니다.",
    };
  });
  for (const [category, count] of rejected)
    localWorkflowLog("repeat-duplicate-binding", { category, count });
  for (const [category, count] of resolved)
    localWorkflowLog("repeat-duplicate-binding", {
      category,
      count,
      resolvedBy: "option-match",
    });
  return result;
}

export function buildReviewPlan({
  analysis,
  profile,
  registry,
  ignoreCurrentValueCandidateIds = new Set<string>(),
  freshDefaultCandidateIds = new Set<string>(),
  normalizeDirectValue,
  singleRowEntryOffsets,
}: {
  analysis: FieldsAnalyzeResponse;
  profile: Profile;
  registry: CandidateRegistry;
  ignoreCurrentValueCandidateIds?: ReadonlySet<string>;
  freshDefaultCandidateIds?: ReadonlySet<string>;
  normalizeDirectValue?: (profileFieldKey: string, value: string) => string;
  /** Generic single entry boxes: next stored entry per "category.section". */
  singleRowEntryOffsets?: ReadonlyMap<string, number>;
}): ReviewPlan {
  if (analysis.analysisStatus === "BLOCKED") {
    return { status: "blocked", items: [] };
  }
  const components = analysis.fields.some((field) => {
    const lookup = registry.lookupField(field.candidateId);
    if (lookup.status !== "ready" && lookup.status !== "blocked") return false;
    const document = (
      lookup.handle.elements[0] ?? lookup.handle.customElements?.[0]
    )?.ownerDocument;
    return (
      document !== undefined &&
      resolveDocumentCompany(document) === "components"
    );
  });
  const ungroupedRows =
    analysis.mode === "GENERIC"
      ? ungroupedRepeatRows(analysis, registry)
      : new Set<string>();
  // The domain select or input of a split email pair is written by the pair.
  const fields =
    analysis.mode === "GENERIC"
      ? analysis.fields.filter((field) => !splitEmailMember(field, registry))
      : analysis.fields;
  const items = fields.map((field) => {
    const item = itemForAnalysis(
      field,
      profile,
      registry,
      ignoreCurrentValueCandidateIds,
      freshDefaultCandidateIds,
      normalizeDirectValue,
      analysis.mode === "GENERIC",
      components && analysis.mode === "ADAPTER",
      ungroupedRows,
      singleRowEntryOffsets,
    );
    if (analysis.mode !== "GENERIC") return item;
    const lookup = registry.lookupField(field.candidateId);
    return lookup.status === "blocked" && lookup.reason === "hidden"
      ? { ...item, hiddenFromReview: true }
      : item;
  });
  // hplace v1 본교/분교 of a school the catalog cannot place: the page keeps
  // its own choice and the field is not part of the run.
  const offered = items.filter((item) => {
    const lookup = registry.lookupField(item.candidateId);
    return !(
      (lookup.status === "ready" || lookup.status === "blocked") &&
      v1HistoryCampusUnknown(lookup.handle, item.profileValue)
    );
  });
  const unoffered =
    analysis.mode === "ADAPTER"
      ? nativeUnofferedItems(analysis, profile, registry)
      : [];
  return {
    status: analysis.analysisStatus === "PARTIAL" ? "partial" : "ready",
    items: [
      ...(components && analysis.mode === "ADAPTER"
        ? approveComponentGpaPairs(
            rejectDuplicateRepeatedBindings(offered, registry),
            registry,
          )
        : rejectDuplicateRepeatedBindings(offered, registry)),
      ...unoffered,
    ],
  };
}
