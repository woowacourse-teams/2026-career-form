import type { Profile } from "../../../profile/model";
import { lotteStep } from "./fingerprint";

const hasCollege = (profile: Profile) =>
  profile.education.some(
    (entry) =>
      entry.sectionId === "university" &&
      entry.values.schoolType === "전문대학",
  );

/** 지원자가 전문대학 칸에 무엇이든 적거나 고른 상태. 이때는 해당없음을 누르지 않는다. */
const hasCollegeInput = (section: Element) =>
  Array.from(section.querySelectorAll<HTMLInputElement>("input")).some(
    (input) =>
      input.name !== "collageEnable" &&
      ((input.type === "text" && input.value.trim() !== "") ||
        (input.type === "radio" && input.checked)),
  );

/**
 * 이력사항의 전문대학 "해당없음"을 프로필에 전문대학 항목이 없을 때 고른다(사용자 결정,
 * 2026-12-15). 결과 화면의 확인 필요에는 넣지 않는다. 이미 골라져 있거나 전문대학 칸에
 * 값이 있으면 그대로 둔다.
 */
export function markLotteNoCollege(document: Document, profile: Profile): void {
  if (lotteStep(document) !== "history" || hasCollege(profile)) return;
  const sections = document.querySelectorAll('#step2 div.form-field[name="collage"]');
  if (sections.length !== 1 || hasCollegeInput(sections[0])) return;
  const boxes = sections[0].querySelectorAll<HTMLInputElement>(
    'input[type="checkbox"][name="collageEnable"]',
  );
  if (boxes.length !== 1 || boxes[0].checked || boxes[0].disabled) return;
  boxes[0].click();
}
