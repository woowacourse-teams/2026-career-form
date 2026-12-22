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
import { openDialogs } from "./entry-dialog";
import {
  careerlinkPersonalControls,
  careerlinkPersonalSectionId,
  ownedCareerlinkPersonal,
  type CareerlinkPersonalControl,
} from "./personal";

/** 토글 버튼은 하나만 고르는 칸이라 서버에는 라디오로 보낸다. */
function candidateOf(
  control: CareerlinkPersonalControl,
  candidateId: string,
): FieldCandidate {
  return {
    candidateId,
    domId: control.name,
    domName: control.name,
    element: "input",
    control: control.kind === "toggle" ? "radio" : "text",
    displayName: control.label,
    visibility: "visible",
    ...(control.kind === "toggle"
      ? {
          options: control.buttons.map((button, index) => ({
            optionId: String(index),
            displayName: button.textContent!.trim(),
          })),
        }
      : {}),
  };
}

/** 기본정보 칸만 보낸다. 학력·경력 같은 구역은 입력 창에서 따로 채운다. */
export function collectCareerlinkFields(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): CollectedSnapshot<FieldsAnalyzeRequest> {
  const registry = new CandidateRegistry();
  // 입력 창이 열려 있으면 뒤의 본문은 건드리지 않는다.
  const controls = openDialogs(document).length
    ? []
    : careerlinkPersonalControls(document);
  const fields = controls.map((control, index) => {
    const candidate = candidateOf(control, `field-${index + 1}`);
    const buttons = control.kind === "toggle" ? control.buttons : [];
    const inputs = control.kind === "toggle" ? [] : [control.input];
    const handle: FieldCandidateHandle = {
      kind: "field",
      candidateId: candidate.candidateId,
      candidate,
      sectionId: careerlinkPersonalSectionId,
      elements: inputs,
      ...(buttons.length ? { customElements: buttons } : {}),
      optionElements: new Map(
        buttons.map((button, option) => [String(option), button]),
      ),
      signature: createStructuralSignature([...inputs, ...buttons]),
      isCurrentContext: () => ownedCareerlinkPersonal(handle) !== undefined,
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
      sections: [{ sectionId: careerlinkPersonalSectionId, fields }],
    },
  };
}

/** 줄 추가는 입력 창을 여는 일이라 준비 단계에서 하지 않는다. */
export function collectCareerlinkPreparation(
  snapshotId: string,
  site: SiteDescriptor,
): PreparationCollectedSnapshot {
  return {
    registry: new CandidateRegistry(),
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: [
        { sectionId: careerlinkPersonalSectionId, actionCandidates: [] },
      ],
    } satisfies PreparationAnalyzeRequest,
    isSectionVisible: (id) => id === careerlinkPersonalSectionId,
    countRepeatableGroups: () => undefined,
    repeatableGroupState: () => undefined,
    repeatableGroupLimit: () => undefined,
  };
}
