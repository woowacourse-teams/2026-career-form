import unittest

from harness.lib.design_stages import LEGACY_CONTRACT_MAX_ISSUE_NUMBER
from harness.lib.issue_contract import validate_issue, validate_issue_event


LEGACY_BODY = """## 배경
채용 사이트마다 입력 필드 구조가 다르다.

## 목표
삼성 채용 사이트의 필드를 안전하게 입력한다.

## 포함 범위
- 삼성 지원서 필드 매핑

## 제외 범위
- 실제 지원서 제출

## 인수 조건
- [ ] 지원하는 필드가 한 번씩 입력된다

## 자동 검증
- Adapter 단위 테스트

## 수동 검증
- 개발 서버에서 입력 결과 확인

## 위험 작업
- 없음
"""

VALID_BODY = f"""## 작업 유형
문서·조사

{LEGACY_BODY}
## 비기능 요구사항
- 성능, 가용성: 해당 없음. 코드 동작이 바뀌지 않는다

## LLD
해당 없음. 커밋이 하나다
"""

DESIGN_SECTIONS = {
    "비기능 요구사항": "- 응답 시간 p99 300ms 이하",
    "Core Entities": "- Profile: 사용자가 저장한 지원 정보",
    "API": "- GET /profiles/me: 저장된 프로필을 돌려준다",
    "HLD": "요청은 API 서버를 거쳐 저장소에 닿는다",
    "Deep Dive": "- 단순한 안: 매번 조회. 한계: 지연. 개선안: 캐시. 잃는 것: 최신성",
    "설계 평가": "- 저장소가 멈추면 조회가 실패한다. 통합 테스트로 확인한다",
    "LLD": "1. feat: 프로필 조회 추가",
    "배포 전 정할 것": "- 되돌리는 방법: 이전 버전 재배포 10분",
}


def _typed_body(work_type: str, **overrides: str | None) -> str:
    sections = {**DESIGN_SECTIONS, **overrides}
    blocks = [f"## 작업 유형\n{work_type}", LEGACY_BODY.strip()]
    blocks.extend(
        f"## {name}\n{content}"
        for name, content in sections.items()
        if content is not None
    )
    return "\n\n".join(blocks) + "\n"


def _ready(body: str, **extra: object) -> dict[str, object]:
    return {
        "title": "[BE] 프로필 조회 API 추가",
        "body": body,
        "labels": [{"name": "status:ready"}],
        **extra,
    }


class IssueContractTest(unittest.TestCase):
    def test_accepts_ready_issue_with_contract_sections(self) -> None:
        result = validate_issue(
            {
                "title": "[FE] 삼성 채용 사이트 자동 입력",
                "body": VALID_BODY,
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertTrue(result.is_valid)

    def test_accepts_ready_plan_issue(self) -> None:
        result = validate_issue(
            {
                "title": "[Plan] 프로필 저장 구조 결정",
                "body": VALID_BODY,
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertTrue(result.is_valid, result.errors)

    def test_accepts_ready_ai_issue(self) -> None:
        result = validate_issue(
            {
                "title": "[AI] LLM 필드 매핑",
                "body": VALID_BODY,
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertTrue(result.is_valid, result.errors)

    def test_rejects_issue_that_is_not_ready(self) -> None:
        result = validate_issue(
            {
                "title": "[FE] 삼성 채용 사이트 자동 입력",
                "body": VALID_BODY,
                "labels": [{"name": "status:planning"}],
            }
        )

        self.assertIn("status:ready 라벨이 필요합니다", result.errors)

    def test_rejects_missing_contract_section(self) -> None:
        result = validate_issue(
            {
                "body": VALID_BODY.replace("## 제외 범위", "## 기타"),
                "title": "[FE] 삼성 채용 사이트 자동 입력",
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertIn("필수 섹션이 없습니다: 제외 범위", result.errors)

    def test_rejects_unchecked_acceptance_criteria_absence(self) -> None:
        result = validate_issue(
            {
                "body": VALID_BODY.replace(
                    "- [ ] 지원하는 필드가 한 번씩 입력된다",
                    "결과를 확인한다",
                ),
                "title": "[FE] 삼성 채용 사이트 자동 입력",
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertIn("인수 조건에는 체크리스트가 필요합니다", result.errors)

    def test_rejects_empty_acceptance_checkbox(self) -> None:
        result = validate_issue(
            {
                "body": VALID_BODY.replace(
                    "- [ ] 지원하는 필드가 한 번씩 입력된다",
                    "- [ ] ",
                ),
                "title": "[FE] 삼성 채용 사이트 자동 입력",
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertIn("인수 조건에는 체크리스트가 필요합니다", result.errors)

    def test_rejects_body_edit_after_issue_is_ready(self) -> None:
        result = validate_issue_event(
            {
                "action": "edited",
                "changes": {"body": {"from": "이전 본문"}},
                "issue": {
                    "title": "[FE] 삼성 채용 사이트 자동 입력",
                    "body": VALID_BODY,
                    "labels": [{"name": "status:in-progress"}],
                },
            }
        )

        self.assertIn("ready 이후에는 Issue 본문을 수정할 수 없습니다", result.errors)

    def test_allows_body_edit_while_issue_is_planning(self) -> None:
        result = validate_issue_event(
            {
                "action": "edited",
                "changes": {"body": {"from": "이전 본문"}},
                "issue": {
                    "title": "[FE] 삼성 채용 사이트 자동 입력",
                    "body": VALID_BODY,
                    "labels": [{"name": "status:planning"}],
                },
            }
        )

        self.assertTrue(result.is_valid)

    def test_rejects_ready_issue_without_area_prefix(self) -> None:
        result = validate_issue(
            {
                "title": "삼성 채용 사이트 자동 입력",
                "body": VALID_BODY,
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertIn("제목은 [영역] 작업명 형식이어야 합니다", result.errors)

    def test_rejects_ready_issue_with_declarative_handa_ending(self) -> None:
        result = validate_issue(
            {
                "title": "[FE] 삼성 채용 사이트 자동 입력을 지원한다",
                "body": VALID_BODY,
                "labels": [{"name": "status:ready"}],
            }
        )

        self.assertIn("작업명은 한다로 끝낼 수 없습니다", result.errors)


class WorkTypeIssueContractTest(unittest.TestCase):
    def test_accepts_server_issue_with_every_stage_section(self) -> None:
        result = validate_issue(_ready(_typed_body("서버·데이터")))

        self.assertTrue(result.is_valid, result.errors)

    def test_rejects_missing_required_stage_section(self) -> None:
        body = _typed_body("서버·데이터", **{"Core Entities": None})

        result = validate_issue(_ready(body))

        self.assertIn("필수 섹션이 없습니다: Core Entities", result.errors)

    def test_rejects_required_stage_section_marked_not_applicable(self) -> None:
        body = _typed_body("서버·데이터", API="해당 없음. 호출이 바뀌지 않는다")

        result = validate_issue(_ready(body))

        self.assertIn("필수 섹션은 해당 없음으로 둘 수 없습니다: API", result.errors)

    def test_accepts_base_section_marked_not_applicable(self) -> None:
        body = _typed_body("서버·데이터").replace(
            "## 수동 검증\n- 개발 서버에서 입력 결과 확인",
            "## 수동 검증\n해당 없음",
        )

        result = validate_issue(_ready(body))

        self.assertTrue(result.is_valid, result.errors)

    def test_rejects_scope_and_goal_sections_marked_not_applicable(self) -> None:
        for name in ("배경", "목표", "포함 범위", "제외 범위", "인수 조건", "자동 검증"):
            body = _typed_body("서버·데이터").replace(
                f"## {name}\n", f"## {name}\n해당 없음. 정하지 않았다\n", 1
            )

            result = validate_issue(_ready(body))

            self.assertIn(
                f"필수 섹션은 해당 없음으로 둘 수 없습니다: {name}", result.errors
            )

    def test_accepts_risk_section_marked_not_applicable(self) -> None:
        body = _typed_body("서버·데이터").replace(
            "## 위험 작업\n", "## 위험 작업\n해당 없음\n", 1
        )

        self.assertTrue(validate_issue(_ready(body)).is_valid)

    def test_non_functional_section_may_be_not_applicable_with_reason(self) -> None:
        with_reason = _typed_body(
            "문서·조사", **{"비기능 요구사항": "해당 없음: 문서만 바꾼다"}
        )
        without_reason = _typed_body("문서·조사", **{"비기능 요구사항": "**해당 없음**"})

        self.assertTrue(validate_issue(_ready(with_reason)).is_valid)
        self.assertIn(
            "해당 없음에는 이유가 필요합니다: 비기능 요구사항",
            validate_issue(_ready(without_reason)).errors,
        )

    def test_accepts_conditional_section_marked_not_applicable_with_reason(self) -> None:
        body = _typed_body(
            "하네스·워크플로",
            **{
                "Core Entities": None,
                "API": "해당 없음. 명령 인자와 형식이 바뀌지 않는다",
                "Deep Dive": "- `해당 없음`: 대안이 하나다",
            },
        )

        result = validate_issue(_ready(body))

        self.assertTrue(result.is_valid, result.errors)

    def test_rejects_conditional_section_without_reason(self) -> None:
        body = _typed_body("제품 기능", **{"Core Entities": "해당 없음"})

        result = validate_issue(_ready(body))

        self.assertIn("해당 없음에는 이유가 필요합니다: Core Entities", result.errors)

    def test_rejects_missing_conditional_section(self) -> None:
        body = _typed_body("제품 기능", **{"Deep Dive": None})

        result = validate_issue(_ready(body))

        self.assertIn("조건부 섹션이 없습니다: Deep Dive", result.errors)

    def test_accepts_bug_issue_without_skipped_sections(self) -> None:
        body = _typed_body(
            "버그 수정",
            **{
                "Core Entities": None,
                "API": None,
                "Deep Dive": None,
                "HLD": "해당 없음. 원인이 한 컴포넌트 안에 있다",
            },
        )

        result = validate_issue(_ready(body))

        self.assertTrue(result.is_valid, result.errors)

    def test_rejects_unknown_work_type(self) -> None:
        result = validate_issue(_ready(_typed_body("모바일")))

        self.assertIn(
            "작업 유형은 서버·데이터, 제품 기능, 하네스·워크플로, 버그 수정, 문서·조사 중 하나여야 합니다",
            result.errors,
        )

    def test_rejects_new_issue_without_work_type(self) -> None:
        for extra in ({}, {"number": LEGACY_CONTRACT_MAX_ISSUE_NUMBER + 1}):
            result = validate_issue(_ready(LEGACY_BODY, **extra))

            self.assertIn("필수 섹션이 없습니다: 작업 유형", result.errors, extra)

    def test_accepts_legacy_issue_without_work_type(self) -> None:
        for number in (1, LEGACY_CONTRACT_MAX_ISSUE_NUMBER):
            result = validate_issue(_ready(LEGACY_BODY, number=number))

            self.assertTrue(result.is_valid, (number, result.errors))

    def test_legacy_issue_still_needs_the_base_sections(self) -> None:
        body = LEGACY_BODY.replace("## 제외 범위", "## 기타")

        result = validate_issue(_ready(body, number=1))

        self.assertIn("필수 섹션이 없습니다: 제외 범위", result.errors)

    def test_legacy_number_with_work_type_uses_the_new_contract(self) -> None:
        body = _typed_body("서버·데이터", **{"HLD": None})

        result = validate_issue(_ready(body, number=1))

        self.assertIn("필수 섹션이 없습니다: HLD", result.errors)

    def test_ready_label_event_validates_the_work_type_contract(self) -> None:
        result = validate_issue_event(
            {
                "action": "labeled",
                "label": {"name": "status:ready"},
                "issue": _ready(
                    LEGACY_BODY,
                    number=LEGACY_CONTRACT_MAX_ISSUE_NUMBER + 1,
                ),
            }
        )

        self.assertIn("필수 섹션이 없습니다: 작업 유형", result.errors)


if __name__ == "__main__":
    unittest.main()
