import type {
  FieldCandidate,
  FieldsAnalyzeRequest,
  PreparationAnalyzeRequest,
  SiteDescriptor,
} from "../../api/types";
import {
  CandidateRegistry,
  createStructuralSignature,
} from "../../dom/candidate-registry";
import type {
  CollectedSnapshot,
  PreparationCollectedSnapshot,
} from "../../dom/collect";
import type { FieldCandidateHandle } from "../../dom/types";
import {
  lottePersonalControls,
  lottePersonalName,
  lottePersonalSectionId,
  lottePersonalSpec,
  ownedLottePersonalControl,
} from "./personal-controls";
import { lotteStep } from "./fingerprint";
import { selectOptions } from "./select";

const text = (element: Element | null | undefined) =>
  element?.textContent?.replace(/\s+/g, " ").trim() ?? "";

export function collectLotteFields(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): CollectedSnapshot<FieldsAnalyzeRequest> {
  const registry = new CandidateRegistry();
  const fields = lottePersonalControls(document).map((control, index) => {
    const spec = lottePersonalSpec(control.key);
    const name = lottePersonalName(control.key);
    const candidate: FieldCandidate = {
      candidateId: `field-${index + 1}`,
      domId: name,
      domName: name,
      element: spec.kind === "select" ? "select" : "input",
      control: spec.kind === "date" ? "text" : spec.kind,
      displayName: spec.label,
      visibility: "visible",
      ...(spec.kind === "select"
        ? {
            options: selectOptions(control.select!).map((option) => ({
              optionId: option.value,
              displayName: text(option),
            })),
          }
        : spec.kind === "radio"
          ? {
              options: Object.entries(spec.options).map(
                ([optionId, displayName]) => ({ optionId, displayName }),
              ),
            }
          : {}),
    };
    const handle: FieldCandidateHandle = {
      kind: "field",
      candidateId: candidate.candidateId,
      candidate,
      sectionId: lottePersonalSectionId,
      elements: control.elements as FieldCandidateHandle["elements"],
      ...(control.custom.length ? { customElements: control.custom } : {}),
      optionElements: control.options,
      signature: createStructuralSignature([
        ...control.elements,
        ...control.custom,
      ]),
      isCurrentContext: () => ownedLottePersonalControl(handle) !== undefined,
    };
    registry.registerField(handle);
    return candidate;
  });
  return {
    registry,
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: fields.length
        ? [{ sectionId: lottePersonalSectionId, fields }]
        : [],
    },
  };
}

/** 개인정보 단계는 추가할 행이 없어 빈 섹션만 보낸다. */
export function collectLottePreparation(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): PreparationCollectedSnapshot {
  const request: PreparationAnalyzeRequest = {
    schemaVersion: 2,
    snapshotId,
    site,
    sections:
      lotteStep(document) === "personal"
        ? [{ sectionId: lottePersonalSectionId, actionCandidates: [] }]
        : [],
  };
  return {
    request,
    registry: new CandidateRegistry(),
    isSectionVisible: () => lotteStep(document) === "personal",
    countRepeatableGroups: () => undefined,
    repeatableGroupState: () => undefined,
    repeatableGroupLimit: () => undefined,
  };
}
