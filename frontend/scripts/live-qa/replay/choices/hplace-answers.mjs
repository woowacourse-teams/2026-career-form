// 에이치닷 옛 방식과 새 방식에서 정답이 같은 칸
import {
  MAJOR_FIELDS,
  NO_OPTION,
  REGIONS,
  each,
  leave,
  none,
  same,
} from "./decision.mjs";

export const gender = { 남성: "남", 여성: "여", 논바이너리: none(NO_OPTION) };
/** 고교 졸업구분에는 수료가 없다. */
export const schoolStatus = {
  재학중: "재학",
  ...same("졸업예정", "졸업", "중퇴", "휴학"),
};
export const region = {
  ...same(...REGIONS),
  해외: none("나라별로 나뉘어 있어 어느 것인지 모름"),
};
export const dayOrNight = same("주간", "야간");
export const majorField = {
  ...each(MAJOR_FIELDS, none("세부 계열로 나뉘어 있어 어느 것인지 모름")),
  기타: "기타",
};
/** 있으면 전공 줄을 더하고 전공구분을 고른다. */
export const secondMajor = (kind) => ({
  있음: kind,
  없음: leave("전공 줄을 더하지 않음"),
});
export const transfer = { 비해당: "입학", 해당: "편입" };
export const gpaScale = {
  "4.00": "4.0",
  "4.30": "4.3",
  "4.50": "4.5",
  "100.00": "100",
};
export const graduateDegree = {
  ...same("석사", "박사"),
  석박사통합: none(NO_OPTION),
};
export const employmentType = {
  정규: "정규직",
  계약: "계약직",
  파견: "파견직",
  ...same("인턴", "프리랜서", "아르바이트", "개인사업", "병역특례", "기타"),
};
export const employmentStatus = { 재직중: "재직중", 퇴직: "퇴사" };
export const militaryStatus = same("군필", "복무중", "미필", "면제", "비대상");
export const militaryRank = same("병장", "상병", "일병", "이병");
export const eligibility = same("대상", "비대상");
export const disabilityGrade = {
  중증: "심한 장애인",
  경증: "심하지 않은 장애인",
};
export const dischargeType = {
  만기전역: "만기제대",
  의가사전역: "의가사제대",
  의병전역: "의병제대",
  불명예전역: "불명예제대",
  상이전역: "상이제대",
  소집해제: "소집해제",
};
export const disabilityType = {
  ...same(
    "간장애",
    "뇌병변장애",
    "시각장애",
    "신장장애",
    "심장장애",
    "정신장애",
    "청각장애",
    "호흡기장애",
    "지체장애",
    "언어장애",
  ),
  뇌전증장애: "뇌전증장애(간질장애)",
  안면장애: "안면변형장애",
  "장루·요루장애": "장루/요루장애",
  지적장애: "지적장애(정신박약/정신지체)",
  자폐성장애: "자폐성장애(발달장애)",
};
