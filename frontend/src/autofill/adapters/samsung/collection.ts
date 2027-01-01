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
  ownedSamsungControl,
  samsungControls,
  samsungSectionId,
} from "./fields";

/** 지금 단계의 칸만 보낸다. 선택 칸도 이름으로 고르므로 글자 칸으로 보낸다. */
export function collectSamsungFields(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): CollectedSnapshot<FieldsAnalyzeRequest> {
  const registry = new CandidateRegistry();
  const sectionId = samsungSectionId(document);
  const fields = samsungControls(document).map(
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
        sectionId,
        elements: typed ? [element as HTMLInputElement] : [],
        ...(typed ? {} : { customElements: [shown] }),
        optionElements: new Map(),
        signature: createStructuralSignature([shown]),
        isCurrentContext: () => ownedSamsungControl(handle) !== undefined,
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
      sections: [{ sectionId, fields }],
    },
  };
}

/** 학력 줄은 승인을 받은 뒤 `fillSamsungEntries`가 더하므로 준비 단계에서 할 일이 없다. */
export function collectSamsungPreparation(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): PreparationCollectedSnapshot {
  const sectionId = samsungSectionId(document);
  return {
    registry: new CandidateRegistry(),
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: [{ sectionId, actionCandidates: [] }],
    },
    isSectionVisible: (id) => id === samsungSectionId(document),
    countRepeatableGroups: () => undefined,
    repeatableGroupState: () => undefined,
    repeatableGroupLimit: () => undefined,
  };
}
