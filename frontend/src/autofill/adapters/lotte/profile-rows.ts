import type { Profile, ProfileEntry } from "../../../profile/model";
import type { FieldCandidateHandle } from "../../dom/types";
import { kindOfEntry } from "../../profile/education-row-kind";
import {
  lotteAddName,
  lotteRowGroup,
  lotteRowGroups,
  lotteRows,
  ownedLotteHistoryControl,
  type LotteRowGroup,
} from "./history-controls";

/**
 * 묶음의 행이 차례로 받는 프로필 항목과 그 항목의 섹션 안 순번. 롯데는 전문대학과
 * 대학교를 다른 칸에 두지만 프로필은 둘 다 대학교 섹션에 둔다. 그래서 행 번호가 아니라
 * 학력 구분으로 걸러 낸 순서로 항목을 고른다.
 */
function groupEntries(
  group: LotteRowGroup,
  profile: Profile,
): { entry: ProfileEntry; index: number }[] {
  const rows = lotteRowGroup(group).profile;
  if (!rows) return [];
  return profile[rows.category]
    .filter((entry) => entry.sectionId === rows.section)
    .map((entry, index) => ({ entry, index }))
    .filter(({ entry }) => !rows.education || rows.education(kindOfEntry(entry)));
}

/** 행 추가 하나가 채울 프로필 항목 수. 롯데 행 추가가 아니면 undefined. */
export function lotteProfileCount(
  actionDomId: string | undefined,
  profile: Profile,
): number | undefined {
  const group = lotteRowGroups.find((g) => lotteAddName(g) === actionDomId);
  return group ? groupEntries(group, profile).length : undefined;
}

export const hasLotteCollege = (profile: Profile) =>
  groupEntries("college", profile).length > 0;

const mismatch =
  "반복 입력 행과 저장된 프로필 항목의 개수가 달라 안전하게 연결할 수 없습니다.";

/**
 * 롯데 이력사항 칸이 받을 프로필 항목의 섹션 안 순번. 롯데 칸이 아니거나 행이 아닌 칸
 * (최종학력)이면 undefined. 연결할 항목이 없거나 행 수와 항목 수가 다르면 이유를 돌려준다.
 */
export function lotteProfileAssignment(
  handle: FieldCandidateHandle,
  profile: Profile,
): number | { reason: string; index?: number } | undefined {
  const control = ownedLotteHistoryControl(handle);
  if (!control || !lotteRowGroup(control.group).profile) return undefined;
  const entries = groupEntries(control.group, profile);
  if (!entries.length) return { reason: "입력할 프로필 값이 없습니다." };
  const rows = lotteRows(control.rowElement.ownerDocument, control.group);
  const count = Math.min(rows?.length ?? 0, lotteRowGroup(control.group).maxRows);
  if (count === 1 && entries.length > 1)
    return { reason: "같은 학력 항목이 여러 개라 한 칸에 안전하게 연결할 수 없습니다." };
  return count === entries.length && entries[control.row]
    ? entries[control.row].index
    : { reason: mismatch };
}
