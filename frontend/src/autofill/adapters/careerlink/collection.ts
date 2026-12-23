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
  elementsOf,
  eligible,
  ownedCareerlinkPersonal,
  type CareerlinkPersonalControl,
} from "./personal";

/** 고를 수 있는 버튼과 이름. 선택 칸의 목록은 열어야 보여 담지 않는다. */
function choicesOf(
  control: CareerlinkPersonalControl,
): { element: HTMLElement; label: string }[] {
  if (control.kind === "card")
    return [{ element: control.card, label: eligible }];
  return control.kind === "toggle"
    ? control.buttons.map((button) => ({
        element: button,
        label: button.textContent!.trim(),
      }))
    : [];
}

/** 토글 버튼과 카드는 하나만 고르는 칸이라 서버에는 라디오로 보낸다. */
function candidateOf(
  control: CareerlinkPersonalControl,
  candidateId: string,
): FieldCandidate {
  const choices = choicesOf(control);
  return {
    candidateId,
    domId: control.name,
    domName: control.name,
    element: "input",
    control: choices.length ? "radio" : "text",
    displayName: control.spec.label,
    visibility: "visible",
    ...(choices.length
      ? {
          options: choices.map(({ label }, index) => ({
            optionId: String(index),
            displayName: label,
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
    const inputs = "input" in control ? [control.input] : [];
    const customElements = "input" in control ? [] : elementsOf(control);
    const handle: FieldCandidateHandle = {
      kind: "field",
      candidateId: candidate.candidateId,
      candidate,
      sectionId: careerlinkPersonalSectionId,
      elements: inputs,
      ...(customElements.length ? { customElements } : {}),
      optionElements: new Map(
        choicesOf(control).map(({ element }, option) => [
          String(option),
          element,
        ]),
      ),
      signature: createStructuralSignature([...inputs, ...customElements]),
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
