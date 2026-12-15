import type {
  ActionCandidate,
  FieldCandidate,
  FieldsAnalyzeRequest,
  PreparationAnalyzeRequest,
  SiteDescriptor,
} from "../../api/types";
import type { Profile } from "../../../profile/model";
import {
  CandidateRegistry,
  createStructuralSignature,
} from "../../dom/candidate-registry";
import type {
  CollectedSnapshot,
  PreparationCollectedSnapshot,
} from "../../dom/collect";
import type {
  ActionCandidateHandle,
  FieldCandidateHandle,
} from "../../dom/types";
import {
  lotteAddActions,
  lotteAddName,
  lotteHistoryControls,
  lotteHistorySectionId,
  lotteRowGroups,
  lotteRowGroup,
  type LotteRowGroup,
  lotteRows,
  ownedLotteAddAction,
  ownedLotteHistoryControl,
  type LotteHistoryControl,
} from "./history-controls";
import {
  lottePersonalControls,
  lottePersonalName,
  lottePersonalSectionId,
  lottePersonalSpec,
  ownedLottePersonalControl,
  type LottePersonalControl,
} from "./personal-controls";
import { lotteStep } from "./fingerprint";
import { selectOptions, type CustomSelect } from "./select";

const text = (element: Element | null | undefined) =>
  element?.textContent?.replace(/\s+/g, " ").trim() ?? "";

const selectCandidateOptions = (select: CustomSelect) =>
  selectOptions(select).map((option) => ({
    optionId: option.value,
    displayName: text(option),
  }));

function personalCandidate(
  control: LottePersonalControl,
): Omit<FieldCandidate, "candidateId"> {
  const spec = lottePersonalSpec(control.key);
  const name = lottePersonalName(control.key);
  return {
    domId: name,
    domName: name,
    element: spec.kind === "select" ? "select" : "input",
    control: spec.kind === "date" ? "text" : spec.kind,
    displayName: spec.label,
    visibility: "visible",
    ...(spec.kind === "select"
      ? { options: selectCandidateOptions(control.select!) }
      : spec.kind === "radio"
        ? {
            options: Object.entries(spec.options).map(
              ([optionId, displayName]) => ({ optionId, displayName }),
            ),
          }
        : {}),
  };
}

function historyCandidate(
  control: LotteHistoryControl,
): Omit<FieldCandidate, "candidateId"> {
  const { kind, label } = control.spec;
  return {
    domId: control.name,
    domName: control.name,
    element: kind === "select" || kind === "textarea" ? kind : "input",
    // 검색 칸은 읽기 전용이지만 값을 직접 쓰지 않고 화면의 검색 창으로 채운다.
    control: kind === "select" || kind === "textarea" ? kind : "text",
    displayName: label,
    visibility: "visible",
    ...(control.select
      ? { options: selectCandidateOptions(control.select) }
      : {}),
  };
}

/** 한 요청에 보이는 단계 하나: 개인정보 또는 이력사항(행마다 itemGroupId·itemIndex). */
export function collectLotteFields(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): CollectedSnapshot<FieldsAnalyzeRequest> {
  const registry = new CandidateRegistry();
  const step = lotteStep(document);
  const sectionId =
    step === "history" ? lotteHistorySectionId : lottePersonalSectionId;
  const controls =
    step === "history"
      ? lotteHistoryControls(document).map((control) => ({
          candidate: historyCandidate(control),
          control,
          row: { itemGroupId: control.group, itemIndex: control.row },
          owned: (handle: FieldCandidateHandle) =>
            ownedLotteHistoryControl(handle) !== undefined,
        }))
      : lottePersonalControls(document).map((control) => ({
          candidate: personalCandidate(control),
          control,
          row: {},
          owned: (handle: FieldCandidateHandle) =>
            ownedLottePersonalControl(handle) !== undefined,
        }));
  const fields = controls.map(({ candidate: base, control, row, owned }, index) => {
    const candidate: FieldCandidate = {
      candidateId: `field-${index + 1}`,
      ...base,
    };
    const handle: FieldCandidateHandle = {
      kind: "field",
      candidateId: candidate.candidateId,
      candidate,
      sectionId,
      ...row,
      elements: control.elements as FieldCandidateHandle["elements"],
      ...(control.custom.length ? { customElements: control.custom } : {}),
      optionElements: control.options,
      signature: createStructuralSignature([
        ...control.elements,
        ...control.custom,
      ]),
      isCurrentContext: () => owned(handle),
    };
    registry.registerField(handle);
    return candidate;
  });
  if (step === "history")
    for (const group of lotteRowGroups) {
      const rows = lotteRows(document, group);
      if (rows)
        registry.setFieldItemCount(
          lotteHistorySectionId,
          Math.min(rows.length, lotteRowGroup(group).maxRows),
          group,
        );
    }
  return {
    registry,
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: fields.length ? [{ sectionId, fields }] : [],
    },
  };
}

const addGroup = (actionDomId: string | undefined): LotteRowGroup | undefined =>
  lotteRowGroups.find((g) => lotteAddName(g) === actionDomId);

/** 행 추가 하나가 채울 프로필 항목 수. 롯데 행 추가가 아니면 undefined. */
export function lotteProfileCount(
  actionDomId: string | undefined,
  profile: Profile,
): number | undefined {
  const group = addGroup(actionDomId);
  if (!group) return undefined;
  const { profileCategory, profileSection } = lotteRowGroup(group);
  return profile[profileCategory].filter(
    (entry) => entry.sectionId === profileSection,
  ).length;
}

/** 개인정보 단계는 빈 섹션, 이력사항 단계는 대학교·경력·프로젝트 행 추가를 보낸다. */
export function collectLottePreparation(
  document: Document,
  snapshotId: string,
  site: SiteDescriptor,
): PreparationCollectedSnapshot {
  const registry = new CandidateRegistry();
  const step = lotteStep(document);
  const names = new Map<string, string>();
  const actionCandidates: ActionCandidate[] = [];
  if (step === "history")
    lotteAddActions(document).forEach((action, index) => {
      const candidate: ActionCandidate = {
        candidateId: `action-${index + 1}`,
        domId: action.name,
        domName: action.name,
        element: "button",
        control: "button",
        displayName: text(action.element) || action.name,
        visibility: "visible",
      };
      const handle: ActionCandidateHandle = {
        kind: "action",
        candidateId: candidate.candidateId,
        candidate,
        sectionId: lotteHistorySectionId,
        element: action.element,
        signature: createStructuralSignature([action.element]),
        isCurrentContext: () => ownedLotteAddAction(handle) !== undefined,
      };
      registry.registerAction(handle);
      names.set(candidate.candidateId, action.name);
      actionCandidates.push(candidate);
    });
  const sectionId =
    step === "history"
      ? lotteHistorySectionId
      : step === "personal"
        ? lottePersonalSectionId
        : undefined;
  const live = (id: string) =>
    lotteAddActions(document).find((a) => a.name === names.get(id));
  return {
    request: {
      schemaVersion: 2,
      snapshotId,
      site,
      sections: sectionId ? [{ sectionId, actionCandidates }] : [],
    } satisfies PreparationAnalyzeRequest,
    registry,
    isSectionVisible: (id) => id === sectionId && lotteStep(document) === step,
    countRepeatableGroups: (id) => live(id)?.count,
    repeatableGroupState: (id) => live(id)?.state(),
    repeatableGroupLimit: (id) => {
      const group = addGroup(names.get(id));
      return group ? lotteRowGroup(group).maxRows : undefined;
    },
  };
}
