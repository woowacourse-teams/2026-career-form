import { componentEmploymentStatusValue } from "../policy/components/write";
import { v1HistoryPickedValue } from "../adapters/hplace/v1-history-controls";
import {
  debugV1PickedMismatch,
  debugV1PickedUnread,
  v1ExtraPickedValue,
} from "../adapters/hplace/v1-extra-controls";
import { customFieldValue } from "../dom/custom-field-value";
import {
  hasVisibleWriteElement,
  isVisibleWriteElement,
  readbackWriteElement,
} from "../dom/write-target";
import type { CandidateRegistry } from "../dom/candidate-registry";
import type { ReviewPlanItem } from "../review/review-plan";
import type { ApprovedWriteResult } from "../write/executor";
import type { WriteFailureCode } from "../write/failure";
import { PROFILE_CATEGORIES } from "../../profile/field-definitions";
import { matchesResultValue } from "./result-value-match";
import { resultFieldLabel } from "./result-label";
import { recordOf } from "./row-save-fields";

export interface WriteProgress {
  id: string;
  label: string;
  category: string;
  status: "written" | "skipped";
  candidateId?: string;
  /** The repeated profile row this write filled, for rows the extension saved. */
  recordKey?: string;
  unchanged?: boolean;
  retryRecovered?: boolean;
  failureCode?: WriteFailureCode;
}
export type WorkflowActivity =
  "matching" | "preparing" | "address" | "rechecking";
function uniqueDomId(element: Element): string | undefined {
  return element.id &&
    Array.from(element.ownerDocument.querySelectorAll("[id]")).filter(
      (node) => node.id === element.id,
    ).length === 1
    ? `${element.tagName}:${element.getAttribute("type") ?? ""}:${element.getAttribute("name") ?? ""}:${element.id}`
    : undefined;
}
export function progressCategory(item: ReviewPlanItem): string {
  if (item.pageSection) return item.pageSection;
  const binding = item.analysis?.valueBinding;
  const key = binding?.profileFieldKey ?? item.profileFieldKey;
  const categoryId =
    key?.split(".")[0] ??
    (binding?.type === "DERIVED" && binding.recipe.includes("FULL_NAME")
      ? "personal"
      : undefined);
  return (
    PROFILE_CATEGORIES.find((category) => category.id === categoryId)?.label ??
    "기타 항목"
  ).replaceAll("·", "/");
}
function stillReflected(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
  written?: Element,
): boolean {
  if (
    item.status === "needs-review" &&
    item.analysis?.mappingStatus !== "ADAPTER_VERIFIED" &&
    item.analysis?.mappingStatus !== "LLM_SUGGESTED"
  )
    return false;
  const lookup = registry.lookupField(item.candidateId);
  if (lookup.status !== "ready" && lookup.status !== "blocked") {
    // v1 steps 2 and 3: a picked search input is replaced by the chip showing it.
    const picked = registry.registeredField(item.candidateId);
    const chip =
      picked && (v1HistoryPickedValue(picked) ?? v1ExtraPickedValue(picked));
    if (picked && chip === undefined)
      debugV1PickedUnread(picked, lookup.status);
    const matches =
      chip !== undefined &&
      matchesResultValue(item, chip, item.profileValue ?? "", picked);
    if (picked && chip !== undefined && !matches)
      debugV1PickedMismatch(picked, chip, item.profileValue ?? "");
    return matches;
  }
  const handle = lookup.handle;
  const visible = hasVisibleWriteElement(handle);
  const element =
    readbackWriteElement(handle, written) ?? handle.customElements?.[0];
  if (!element || !element.isConnected) return false;
  let value =
    element instanceof HTMLSelectElement
      ? (element.selectedOptions[0]?.textContent ?? "")
      : element instanceof HTMLInputElement ||
          element instanceof HTMLTextAreaElement
        ? element.value
        : "";
  if (
    handle.candidate.control === "radio" ||
    handle.candidate.control === "checkbox"
  ) {
    value =
      handle.candidate.options
        ?.filter((option) => {
          const control = handle.optionElements.get(option.optionId);
          return (
            control instanceof HTMLInputElement &&
            control.checked &&
            (!visible || isVisibleWriteElement(control))
          );
        })
        .map((option) => option.displayName)
        .join(", ") ?? "";
  }
  return matchesResultValue(
    item,
    componentEmploymentStatusValue(handle) ?? customFieldValue(handle) ?? value,
    item.profileValue ?? "",
    handle,
  );
}
function retryBinding(item: ReviewPlanItem): string | undefined {
  const analysis = item.analysis;
  if (
    analysis?.mappingStatus !== "ADAPTER_VERIFIED" ||
    analysis.writePlan?.command !== "SET_TEXT" ||
    analysis.valueBinding?.type !== "DIRECT"
  )
    return undefined;
  return JSON.stringify([
    analysis.valueBinding.profileFieldKey,
    item.profileEntryId,
    item.itemIndex,
  ]);
}
function visibleDisabledTextField(
  item: ReviewPlanItem,
  registry: CandidateRegistry,
): boolean {
  const lookup = registry.lookupField(item.candidateId);
  if (lookup.status !== "blocked" || lookup.reason !== "disabled") return false;
  const element =
    readbackWriteElement(lookup.handle) ?? lookup.handle.elements[0];
  if (
    !(
      element instanceof HTMLInputElement ||
      element instanceof HTMLTextAreaElement
    ) ||
    !element.disabled ||
    lookup.handle.candidate.visibility === "hidden" ||
    element.closest("[hidden], [inert], [aria-hidden='true']")
  )
    return false;
  for (let node: Element | null = element; node; node = node.parentElement) {
    const style = node.ownerDocument.defaultView?.getComputedStyle(node);
    if (
      style?.display === "none" ||
      style?.visibility === "hidden" ||
      style?.visibility === "collapse"
    )
      return false;
  }
  return true;
}
export function createProgressTracker() {
  const entries = new Map<string, WriteProgress>();
  const elements = new WeakMap<Element, string>();
  const domIds = new Map<
    string,
    { id: string; element: Element; scope: string }
  >();
  const candidateIds = new WeakMap<CandidateRegistry, Map<string, string>>();
  const verifiers = new Map<string, () => boolean>();
  const writeEvidence = new Map<
    string,
    {
      registry: CandidateRegistry;
      candidateId: string;
      element: Element;
      binding: string;
    }
  >();
  let sequence = 0;
  const progressIdFor = (candidateId: string, registry: CandidateRegistry) => {
    const lookup = registry.lookupField(candidateId);
    const element =
      lookup.status === "ready" || lookup.status === "blocked"
        ? (lookup.handle.elements[0] ?? lookup.handle.customElements?.[0])
        : undefined;
    return (
      (element && elements.get(element)) ??
      candidateIds.get(registry)?.get(candidateId)
    );
  };
  return {
    progressIdFor,
    progressStateFor(id: string): boolean {
      return verifiers.get(id)?.() ?? false;
    },
    wasWritten(candidateId: string, registry: CandidateRegistry): boolean {
      const id = progressIdFor(candidateId, registry);
      return !!id && entries.get(id)?.status === "written";
    },
    rebindWritten(
      item: ReviewPlanItem,
      originalRegistry: CandidateRegistry,
      resultRegistry: CandidateRegistry,
    ): boolean {
      const id = progressIdFor(item.candidateId, originalRegistry);
      if (!id || entries.get(id)?.status !== "written") return false;
      const lookup = resultRegistry.lookupField(item.candidateId);
      if (lookup.status !== "ready" && lookup.status !== "blocked")
        return false;
      const element =
        lookup.handle.elements[0] ?? lookup.handle.customElements?.[0];
      if (!element) return false;
      const registryIds =
        candidateIds.get(resultRegistry) ?? new Map<string, string>();
      registryIds.set(item.candidateId, id);
      candidateIds.set(resultRegistry, registryIds);
      elements.set(element, id);
      verifiers.set(id, () => stillReflected(item, resultRegistry));
      return true;
    },
    record(
      item: ReviewPlanItem,
      result: ApprovedWriteResult,
      registry: CandidateRegistry,
    ): WriteProgress[] {
      const lookup = registry.lookupField(item.candidateId);
      const handle =
        lookup.status === "ready" || lookup.status === "blocked"
          ? lookup.handle
          : undefined;
      const element =
        (handle && readbackWriteElement(handle)) ??
        handle?.elements[0] ??
        handle?.customElements?.[0];
      const registryIds =
        candidateIds.get(registry) ?? new Map<string, string>();
      let id = progressIdFor(item.candidateId, registry);
      if (element) {
        const uniqueId = uniqueDomId(element);
        const binding = item.analysis?.valueBinding;
        const bindingKey = binding?.profileFieldKey ?? item.profileFieldKey;
        const recipe = binding?.type === "DERIVED" ? binding.recipe : undefined;
        const scope = JSON.stringify([
          binding?.type,
          bindingKey,
          recipe,
          item.profileEntryId,
          item.itemIndex ?? handle?.itemIndex,
          handle?.itemGroupId,
        ]);
        const previous = uniqueId ? domIds.get(uniqueId) : undefined;
        if (
          !id &&
          previous &&
          (bindingKey || recipe) &&
          !previous.element.isConnected &&
          previous.scope === scope
        )
          id = previous.id;
        id ??= `field-${sequence++}`;
        elements.set(element, id);
        if (uniqueId) domIds.set(uniqueId, { id, element, scope });
      }
      id ??= `field-${sequence++}`;
      registryIds.set(item.candidateId, id);
      candidateIds.set(registry, registryIds);
      const previous = entries.get(id);
      const binding = retryBinding(item);
      const evidence = writeEvidence.get(id);
      const retryRecovered =
        result.status === "skipped" &&
        previous?.status === "written" &&
        !!binding &&
        evidence?.binding === binding &&
        evidence.registry === registry &&
        evidence.candidateId === item.candidateId &&
        evidence.element === element &&
        verifiers.get(id)?.() === true &&
        visibleDisabledTextField(item, registry) &&
        stillReflected(item, registry, evidence.element);
      const status = retryRecovered ? "written" : result.status;
      if (result.status === "written" && binding && element)
        writeEvidence.set(id, {
          registry,
          candidateId: item.candidateId,
          element,
          binding,
        });
      else if (!retryRecovered) writeEvidence.delete(id);
      const currentlyEqual = matchesResultValue(
        item,
        item.currentValue,
        item.profileValue ?? "",
        handle,
      );
      const unchanged = previous
        ? previous.unchanged === true &&
          (result.status !== "written" || currentlyEqual)
        : currentlyEqual;
      const recordKey = recordOf(item)?.key;
      entries.set(id, {
        id,
        candidateId: item.candidateId,
        label: resultFieldLabel(item),
        category: progressCategory(item),
        ...(recordKey ? { recordKey } : {}),
        status,
        unchanged,
        ...(retryRecovered ? { retryRecovered: true } : {}),
        ...(result.status === "skipped" && !retryRecovered && result.failureCode
          ? { failureCode: result.failureCode }
          : {}),
      });
      verifiers.set(
        id,
        () =>
          status === "written" &&
          stillReflected(item, registry) &&
          (!retryRecovered || visibleDisabledTextField(item, registry)),
      );
      return [...entries.values()];
    },
  };
}

/** 현재 기입 묶음에서 처리한 항목 비율(0..100). */
export function batchPercent(done: number, total: number): number {
  return Math.min(100, Math.max(0, Math.round((done / total) * 100)));
}
