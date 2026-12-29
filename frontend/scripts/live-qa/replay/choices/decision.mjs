// 프로필 선택지마다 사람이 정한 정답을 적는 말. 정답은 사이트 선택지 이름이거나 아래 가운데 하나다.

/** 맞는 선택지가 없거나 하나로 정할 수 없다. 고르지 않고 결과 화면에 알려야 한다. */
export const none = (reason) => ({ none: reason });
/** 이 칸에서 고를 것이 없다. 같은 칸의 다른 정답을 고르면 실패한다. */
export const leave = (reason) => ({ leave: reason });
/** 사이트에 칸이 없다. */
export const ABSENT = "칸 없음";
/** 사이트에서는 직접 쓰는 칸이라 선택지가 없다. */
export const TYPED = "직접 쓰는 칸";

/** 프로필과 사이트의 이름이 같은 선택지 */
export const same = (...labels) =>
  Object.fromEntries(labels.map((label) => [label, label]));
/** 여러 선택지에 같은 정답을 적는다. */
export const each = (labels, answer) =>
  Object.fromEntries(labels.map((label) => [label, answer]));

export const REGIONS = [
  "서울",
  "부산",
  "대구",
  "인천",
  "광주",
  "대전",
  "울산",
  "세종",
  "경기",
  "강원",
  "충북",
  "충남",
  "전북",
  "전남",
  "경북",
  "경남",
  "제주",
];
export const MAJOR_FIELDS = [
  "인문계열",
  "사회계열",
  "교육계열",
  "공학계열",
  "자연과학계열",
  "의약학계열",
  "예체능계열",
  "농수해양/생명자원계열",
];
export const NO_OPTION = "선택지 없음";

/** 프로필에서는 직접 쓰지만 사이트에서는 고르는 칸. 정답표에 적은 표기만 확인한다. */
export const WRITTEN_FIELDS = [
  "military.military.dischargeType",
  "disability.disability.disabilityType",
];
