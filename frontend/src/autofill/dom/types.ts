import type { ActionCandidate, FieldCandidate } from "../api/types";
import type { MixedSectionGroup } from "./mixed-section-rows";
import type { ButtonDropdown } from "./button-dropdown";

export type CandidateBlockReason =
  "disabled" | "readonly" | "hidden" | "inert" | "unsupported";

interface CandidateHandleBase {
  owner?: "legacy" | "native";
  unsupportedReason?: string;
  candidateId: string;
  sectionId: string;
  itemId?: string;
  itemIndex?: number;
  itemGroupId?: string;
  signature: string;
}

export interface ActionCandidateHandle extends CandidateHandleBase {
  kind: "action";
  isCurrentContext?: () => boolean;
  candidate: ActionCandidate;
  /** `div`: the Hplace v1 step-2 add area (`div[tabindex="0"]`, CF-509). */
  element:
    HTMLButtonElement | HTMLInputElement | HTMLSelectElement | HTMLDivElement;
}

/** Position of a field inside a mixed-section repeat group (C5). */
export interface MixedSectionRowContext {
  groupKey: string;
  rowIndex: number;
  rowCount: number;
  /** Selected kind-select option text when collected, if any. */
  selectedKind?: string;
  isKindSelect: boolean;
  /** The group the row belonged to when collected. */
  group: MixedSectionGroup;
}

export interface FieldCandidateHandle extends CandidateHandleBase {
  kind: "field";
  buttonDropdown?: ButtonDropdown;
  /** Collection saw this readonly input open one search dialog by itself. */
  selfOpensSearchDialog?: true;
  mixedSectionRow?: MixedSectionRowContext;
  isCurrentContext?: () => boolean;
  candidate: FieldCandidate;
  elements: Array<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>;
  customElements?: HTMLElement[];
  /**
   * The element that tells this field apart when several fields share their
   * elements (롯데: 학교명 and every 전공 are filled through one search button).
   */
  ownElement?: HTMLElement;
  /**
   * Exact option nodes collected with this field. Native controls use option or
   * input nodes; a bounded ARIA combobox may use a role=option HTMLElement.
   */
  optionElements: ReadonlyMap<string, HTMLElement>;
}

export type CandidateLookup<T> =
  | { status: "ready"; handle: T }
  | { status: "blocked"; reason: CandidateBlockReason; handle: T }
  | { status: "stale" }
  | { status: "unknown" };
