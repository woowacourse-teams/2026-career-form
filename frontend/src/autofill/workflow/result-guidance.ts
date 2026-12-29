import { SPLIT_EMAIL_REASON } from "../dom/split-email";
import type { WriteFailureCode } from "../write/failure";

const guidance: Record<WriteFailureCode, string> = {
  SPLIT_EMAIL_UNSUPPORTED: SPLIT_EMAIL_REASON,
  SEARCH_NO_RESULTS: "검색 결과가 없어요. 다른 이름으로 찾아 주세요.",
  SEARCH_NO_EXACT_MATCH:
    "등록한 값과 정확히 일치하는 검색 결과가 없어요. 목록에서 다른 이름을 찾아 주세요.",
  SEARCH_AMBIGUOUS:
    "일치하는 검색 결과가 여러 개예요. 목록에서 직접 골라 주세요.",
  SEARCH_TIMEOUT:
    "검색 결과를 기다렸지만 응답을 확인하지 못했어요. 지원서에서 다시 검색해 주세요.",
  SEARCH_UNCONFIRMED: "목록 선택을 확인하지 못했어요. 항목을 직접 골라 주세요.",
  SEARCH_FORM_UNVERIFIED:
    "검색창 구조를 안전하게 확인하지 못해 입력을 보류했어요.",
  SEARCH_NAVIGATION_UNSAFE:
    "검색 화면 이동을 안전하게 확인하지 못해 입력을 보류했어요.",
  SEARCH_RESULTS_INCOMPLETE:
    "전체 검색 결과를 확인하지 못해 선택을 보류했어요.",
  SEARCH_ACTIVATION_UNSAFE:
    "검색 결과의 선택 동작을 안전하게 확인하지 못해 입력을 보류했어요.",
  SEARCH_FOLLOWUP_HALTED: "앞선 검색 실패로 후속 입력을 보류했어요.",
  NESTED_MAJOR_NOT_READY: "입력 불가(학교 확정 후 다시 실행)",
  STRUCTURE_UNVERIFIED: "입력 불가(화면 구조 확인 불가)",
  EXAM_SCORE_NOT_READY:
    "시험명 선택 뒤에도 점수 칸을 확인하지 못했어요. 시험명을 목록에서 다시 고른 뒤 점수를 입력해 주세요.",
  EXAM_CERTIFICATION_REQUIRED:
    "점수 인증이 필요한 시험이에요. 직접 골라 주세요.",
  ROW_SEARCH_UNCONFIRMED:
    "같은 행의 검색 항목을 확정하지 못해 입력을 보류했어요. 검색 항목을 목록에서 고른 뒤 이 값을 입력해 주세요.",
  FIELD_DISABLED:
    "지금은 비활성화된 칸이에요. 지원서의 입력 방법을 확인해 주세요.",
  FIELD_READONLY:
    "지금은 수정할 수 없는 칸이에요. 지원서의 입력 방법을 확인해 주세요.",
  FIELD_CHANGED:
    "입력 중 지원서의 필드 상태가 바뀌었어요. 해당 항목을 확인한 뒤 직접 입력해 주세요.",
  VALUE_NOT_RETAINED:
    "다른 항목을 입력한 뒤 선택값이 유지되지 않았어요. 목록에서 다시 골라 주세요.",
  DATE_UNCONFIRMED:
    "날짜 선택을 확인하지 못했어요. 달력에서 날짜를 직접 골라 주세요.",
  DATE_ROLLBACK_FAILED:
    "달력이 다른 날짜를 확정했지만 지우지 못했어요. 날짜를 확인해 직접 고쳐 주세요.",
  SEARCH_SELECTION_UNVERIFIED:
    "보이는 값은 프로필과 같지만 사이트가 목록 선택 상태를 보여 주지 않아 확인하지 못했어요. 필요하면 목록에서 다시 골라 주세요.",
  VALUE_MATCH_UNRECORDED:
    "보이는 값은 프로필과 같지만 이번 자동 입력 기록과 연결하지 못했어요. 값만 확인해 주세요.",
  OPTION_UNMATCHED:
    "지원서 선택지에서 프로필 값과 일치하는 항목을 찾지 못했어요. 프로필 값을 확인해 주세요.",
  DRIVER_LIMIT_REACHED:
    "입력 분석 한도에 도달해 자동으로 입력하지 않았어요. 지원서에서 직접 입력해 주세요.",
  DRIVER_SELECTION_UNCONFIRMED:
    "조건부 선택 결과를 확인하지 못했어요. 이 항목을 직접 골라 주세요.",
  ROW_DRIVER_UNCONFIRMED:
    "같은 행의 선택 항목을 확정하지 못해 입력을 보류했어요. 선택 항목을 먼저 고른 뒤 이 값을 입력해 주세요.",
};

// Only trusted codes and our own classification labels reach this presentation layer.
// Raw site/backend errors may contain profile values and must never be rendered here.
export function resultGuidance(
  reason: string,
  code?: WriteFailureCode,
): string {
  if (code && Object.hasOwn(guidance, code)) return guidance[code];
  switch (reason) {
    case "승인 필요":
      return "민감한 정보라 자동으로 입력하지 않았어요. 필요한 경우 직접 입력해 주세요.";
    case "기존 값과 다름":
      return "지원서 값과 등록한 값이 달라요. 사용할 값을 확인해 주세요.";
    case "선택 필요":
      return "자동으로 선택하기 어려운 항목이에요. 지원서 목록에서 직접 골라 주세요.";
    case "입력 결과 확인":
      return "입력 결과를 확인하지 못했어요. 지원서에 값이 들어갔는지 확인해 주세요.";
    default:
      return "자동으로 입력하지 못했어요. 지원서에서 이 값을 직접 입력해 주세요.";
  }
}
