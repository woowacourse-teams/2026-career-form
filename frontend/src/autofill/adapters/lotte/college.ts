import type { Profile } from "../../../profile/model";
import type { EmptyRequiredField } from "../workflow";
import { lotteStep } from "./fingerprint";
import { lotteHistoryName, lotteRows } from "./history-controls";
import { hasLotteCollege } from "./profile-rows";

const finalEducation = lotteHistoryName("finalEducation", 0, "level");

function collegeSection(document: Document): HTMLElement | undefined {
  if (lotteStep(document) !== "history") return undefined;
  const sections = document.querySelectorAll<HTMLElement>(
    '#step2 div.form-field[name="collage"]',
  );
  return sections.length === 1 ? sections[0] : undefined;
}

/** 사이트는 최종학력에 따라 전문대학 묶음을 숨긴다. */
const isShown = (section: HTMLElement) =>
  section.ownerDocument.defaultView?.getComputedStyle(section).display !==
  "none";

const inputsOf = (section: Element, type: "text" | "radio") =>
  Array.from(section.querySelectorAll<HTMLInputElement>("input")).filter(
    (input) => input.type === type,
  );

const hasCollegeText = (section: Element) =>
  inputsOf(section, "text").some((input) => input.value.trim() !== "");

/** 지원자가 전문대학 칸에 무엇이든 적거나 고른 상태. 이때는 해당없음을 켜지 않는다. */
const hasCollegeInput = (section: Element) =>
  hasCollegeText(section) ||
  inputsOf(section, "radio").some((input) => input.checked);

/**
 * 전문대학 칸에 이미 값이 있는 상태. 이때는 해당없음을 끄지 않는다. 사이트가 국내를 처음부터
 * 골라 두므로 국내·해외는 처음과 달라졌을 때만 값으로 본다.
 */
const hasCollegeValue = (section: Element) =>
  hasCollegeText(section) ||
  inputsOf(section, "radio").some(
    (input) => input.checked && !input.defaultChecked,
  ) ||
  Array.from(section.querySelectorAll("select")).some(
    (select) => select.selectedIndex > 0,
  );

/**
 * 이력사항의 전문대학 "해당없음"을 프로필에 맞춘다. 전문대학 항목이 없으면 고르고(사용자 결정,
 * 2026-12-15) 결과 화면의 확인 필요에는 넣지 않는다. 항목이 있으면 사이트가 지원서를 열 때 골라 둔
 * 것을 끈다(사용자 결정, 2026-12-23). 전문대학 칸에 값이 있으면 그대로 둔다.
 *
 * 사이트는 최종학력에 따라 이 상자와 묶음을 다시 바꾼다. 그래서 끄는 일은 최종학력이 이번에 쓸
 * `drivers`에 남아 있지 않을 때만 한다. 꺼서 전문대학 칸이 새로 나타났으면 true.
 */
export function syncLotteNoCollege(
  document: Document,
  profile: Profile,
  drivers: readonly { domName: string | undefined }[],
): boolean {
  const section = collegeSection(document);
  const boxes = section?.querySelectorAll<HTMLInputElement>(
    'input[type="checkbox"][name="collageEnable"]',
  );
  if (!section || boxes?.length !== 1 || boxes[0].disabled) return false;
  const [box] = boxes;
  if (!hasLotteCollege(profile)) {
    if (!box.checked && !hasCollegeInput(section)) box.click();
    return false;
  }
  if (
    !box.checked ||
    drivers.some(({ domName }) => domName === finalEducation) ||
    !isShown(section) ||
    hasCollegeValue(section)
  )
    return false;
  box.click();
  return !box.checked;
}

/**
 * 프로필에 전문대학이 있는데 화면이 전문대학 칸을 내주지 않은 묶음. "해당없음"을 끄지 못했거나
 * 묶음 구조가 화면 계약과 다르다. 칸을 수집하지 못해 칸별 결과가 없으므로 묶음 이름으로 알린다.
 */
export function lotteUnfilledCollege(
  document: Document,
  profile: Profile,
): EmptyRequiredField[] {
  const section = collegeSection(document);
  return section &&
    isShown(section) &&
    hasLotteCollege(profile) &&
    !lotteRows(document, "college")?.length
    ? [{ label: "전문대학", element: section }]
    : [];
}
