import type { Profile } from "../../../profile/model";
import { createStructuralSignature } from "../../dom/candidate-registry";
import type { FieldCandidateHandle } from "../../dom/types";
import { isDisplayed } from "../../dom/write-target";
import { resolveValueBinding } from "../../profile/value-binding";
import { waitFor } from "../hplace/v1-basic-write";
import { v1Text } from "../hplace/v1-dialog";
import { lotteMutationAllowed } from "../lotte/text";
import { labelFor, openDialogs } from "./entry-dialog";
import { careerlinkPersonalSectionId, requiredBlockTitle } from "./personal";

/**
 * 추가 질문 칸에는 회사가 어떤 문구든 넣을 수 있다. 낱말만 보면 동의나 서약도 걸리므로
 * 확인한 병역 문장 전체와 같은 구조일 때만 읽는다. 앞에는 글머리 기호만 올 수 있다.
 */
const militaryStatement =
  /^[^\p{L}\p{N}]*남성\s*지원자는\s*(?:병역필|군필)자?\s*(?:또는|,)\s*면제자만\s*지원\s*가능합니다\.?\s*이에\s*해당하거나,?\s*여성\s*지원자인\s*경우\s*체크해\s*주(?:세요|십시오)\.?$/u;

/** 표준값, 이름, 별칭 어느 것으로 저장돼 있어도 같은 뜻으로 읽는다. 모르는 표기는 증명하지 못한다. */
const proves = (profile: Profile, key: string, values: readonly string[]) =>
  resolveValueBinding(profile, {
    type: "LOOKUP",
    profileFieldKey: key,
    optionMap: Object.fromEntries(values.map((value) => [value, value])),
  }).status === "resolved";
const isEligible = (profile: Profile) =>
  proves(profile, "personal.personal.gender", ["여성"]) ||
  proves(profile, "military.military.militaryStatus", ["군필", "면제"]);

/** 체크 칸 하나뿐인 블록에서 아직 비어 있는 병역 확인 칸. */
function militaryConfirmation(
  document: Document,
): { box: HTMLInputElement; title: string } | undefined {
  const found = [
    ...document.querySelectorAll<HTMLElement>('[id="center-QITM"]'),
  ].flatMap((block) => {
    const boxes = block.querySelectorAll<HTMLInputElement>(
      'input[type="checkbox"]',
    );
    const [box] = boxes;
    const title = requiredBlockTitle(block);
    return boxes.length === 1 &&
      title &&
      militaryStatement.test(v1Text(labelFor(box))) &&
      isDisplayed(box) &&
      !box.disabled &&
      !box.checked
      ? [{ box, title }]
      : [];
  });
  return found.length === 1 ? found[0] : undefined;
}

/** 프로필이 조건을 증명할 때만 한 번 누른다. 체크된 칸을 돌려준다. */
export async function checkMilitaryConfirmation(
  document: Document,
  profile: Profile,
  loadCurrent: () => Promise<Profile>,
  signal: AbortSignal,
): Promise<FieldCandidateHandle | undefined> {
  const found = militaryConfirmation(document);
  if (!found || !isEligible(profile)) return undefined;
  const { box, title } = found;
  const current = () => !signal.aborted && box.isConnected;
  const allowed = await lotteMutationAllowed(
    () =>
      current() &&
      !openDialogs(document).length &&
      militaryConfirmation(document)?.box === box,
    async () => JSON.stringify(await loadCurrent()) === JSON.stringify(profile),
  );
  if (!allowed) return undefined;
  box.click();
  if (!(await waitFor(() => box.checked, current))) return undefined;
  const candidateId = "military-confirmation";
  return {
    kind: "field",
    candidateId,
    candidate: {
      candidateId,
      element: "input",
      control: "checkbox",
      displayName: title,
      visibility: "visible",
      options: [{ optionId: "0", displayName: title }],
    },
    sectionId: careerlinkPersonalSectionId,
    elements: [box],
    optionElements: new Map([["0", box]]),
    signature: createStructuralSignature([box]),
  };
}
