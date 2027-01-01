import type {
  FieldCandidate,
  FieldsAnalyzeRequest,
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
  ownedSamsungBasic,
  samsungBasicControls,
  samsungBasicSectionId,
} from "./basic";

/** 지금 단계의 칸만 보낸다. 선택 칸도 이름으로 고르므로 글자 칸으로 보낸다. */
export function collectSamsungFields(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): CollectedSnapshot<FieldsAnalyzeRequest> {
  const registry = new CandidateRegistry();
  const fields = samsungBasicControls(document).map(
    ({ name, spec, element, shown }, index) => {
      const candidate: FieldCandidate = {
        candidateId: `field-${index + 1}`,
        domId: name,
        domName: name,
        element: "input",
        control: "text",
        displayName: spec.label,
        visibility: "visible",
      };
      const typed = element === shown;
      const handle: FieldCandidateHandle = {
        kind: "field",
        candidateId: candidate.candidateId,
        candidate,
        sectionId: samsungBasicSectionId,
        elements: typed ? [element as HTMLInputElement] : [],
        ...(typed ? {} : { customElements: [shown] }),
        optionElements: new Map(),
        signature: createStructuralSignature([shown]),
        isCurrentContext: () => ownedSamsungBasic(handle) !== undefined,
      };
      registry.registerField(handle);
      return candidate;
    },
  );
  return {
    registry,
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: [{ sectionId: samsungBasicSectionId, fields }],
    },
  };
}

/** 기본인적사항에는 더할 줄이 없다. */
export function collectSamsungPreparation(
  snapshotId: string,
  site: SiteDescriptor,
): PreparationCollectedSnapshot {
  return {
    registry: new CandidateRegistry(),
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: [{ sectionId: samsungBasicSectionId, actionCandidates: [] }],
    },
    isSectionVisible: (id) => id === samsungBasicSectionId,
    countRepeatableGroups: () => undefined,
    repeatableGroupState: () => undefined,
    repeatableGroupLimit: () => undefined,
  };
}
