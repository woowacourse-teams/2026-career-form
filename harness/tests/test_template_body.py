import tempfile
import unittest
from pathlib import Path

from harness.lib.issue_contract import validate_issue
from harness.lib.design_stages import LEGACY_CONTRACT_MAX_ISSUE_NUMBER
from harness.lib.pr_contract import (
    REQUIRED_SECTIONS,
    REQUIRED_VERIFICATION_SECTIONS,
    RESULT_CHECK_SECTIONS,
    validate_pr,
)
from harness.lib.template_body import render_issue_form, render_pr_template


ROOT = Path(__file__).resolve().parents[2]


class TemplateBodyTest(unittest.TestCase):
    def test_issue_body_uses_labels_and_defaults_from_selected_form(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            form = Path(directory) / "technical.yml"
            form.write_text(
                """name: 기술 작업
description: 테스트
body:
  - type: markdown
    attributes:
      value: 개인정보를 기록하지 않습니다.
  - type: textarea
    id: background
    attributes:
      label: 변경된 배경
  - type: textarea
    id: acceptance
    attributes:
      label: 인수 조건
      value: \"- [ ] \"
""",
                encoding="utf-8",
            )

            body = render_issue_form(
                form,
                {"background": "Windows에서 실행되지 않습니다."},
            )

            self.assertIn("개인정보를 기록하지 않습니다.", body)
            self.assertIn("## 변경된 배경\n\nWindows에서 실행되지 않습니다.", body)
            self.assertIn("## 인수 조건\n\n- [ ]", body)

    def test_issue_body_omits_empty_optional_sections(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            form = Path(directory) / "technical.yml"
            form.write_text(
                """name: 기술 작업
description: 테스트
body:
  - type: textarea
    id: background
    attributes:
      label: 배경
    validations:
      required: true
  - type: textarea
    id: core-entities
    attributes:
      label: Core Entities
  - type: textarea
    id: goal
    attributes:
      label: 목표
    validations:
      required: true
""",
                encoding="utf-8",
            )

            body = render_issue_form(form, {"background": "배경 내용"})

            self.assertNotIn("Core Entities", body)
            self.assertIn("## 배경\n\n배경 내용", body)
            self.assertIn("## 목표", body)

    def test_issue_body_rejects_value_outside_dropdown_options(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            form = Path(directory) / "technical.yml"
            form.write_text(
                """name: 기술 작업
description: 테스트
body:
  - type: dropdown
    id: work-type
    attributes:
      label: 작업 유형
      options:
        - 서버·데이터
        - 문서·조사
""",
                encoding="utf-8",
            )

            self.assertIn(
                "## 작업 유형\n\n문서·조사",
                render_issue_form(form, {"work-type": "문서·조사"}),
            )
            with self.assertRaisesRegex(ValueError, "Issue Form 선택지가 아닙니다: 작업 유형"):
                render_issue_form(form, {"work-type": "모바일"})

    def test_issue_body_rejects_unknown_answer_id(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            form = Path(directory) / "technical.yml"
            form.write_text(
                """name: 기술 작업
description: 테스트
body:
  - type: textarea
    id: background
    attributes:
      label: 배경
""",
                encoding="utf-8",
            )

            with self.assertRaisesRegex(ValueError, "알 수 없는 Issue Form 입력"):
                render_issue_form(form, {"missing": "값"})

    def test_pr_body_replaces_answer_markers_and_preserves_template_structure(
        self,
    ) -> None:
        template = """## 무엇이 바뀌었나요?
<!-- 결과를 작성합니다. -->
<!-- cf-answer: 무엇이 바뀌었나요? -->

<details>
<summary>검증 기록</summary>

### 자동 검증
<!-- cf-answer: 자동 검증 -->
</details>

Closes #
"""

        try:
            body = render_pr_template(
                template,
                {
                    "무엇이 바뀌었나요?": "- 새 동작",
                    "자동 검증": "- 전체 검증 통과",
                },
                issue_number=32,
            )
        except ValueError as error:
            self.fail(f"답변 표식을 사용한 렌더링이 실패했습니다: {error}")

        self.assertIn("<!-- 결과를 작성합니다. -->", body)
        self.assertIn("<details>", body)
        self.assertIn("- 전체 검증 통과", body)
        self.assertNotIn("cf-answer:", body)
        self.assertIn("Closes #32", body)

    def test_pr_body_uses_actual_template_and_closing_issue(self) -> None:
        template = """안내문

## 문제

- 작성 안내

## 해결

- 작성 안내

Closes #
"""

        body = render_pr_template(
            template,
            {"문제": "실행 경로가 다릅니다.", "해결": "공통 선택기를 사용합니다."},
            issue_number=14,
        )

        self.assertIn("안내문", body)
        self.assertIn("## 문제\n\n실행 경로가 다릅니다.", body)
        self.assertIn("## 해결\n\n공통 선택기를 사용합니다.", body)
        self.assertIn("Closes #14", body)
        self.assertNotIn("작성 안내", body)

    def test_pr_body_requires_an_answer_for_every_template_section(self) -> None:
        template = "## 문제\n\n- 작성 안내\n\n## 해결\n\n- 작성 안내\n\nCloses #\n"

        with self.assertRaisesRegex(ValueError, "PR 템플릿 섹션 응답"):
            render_pr_template(template, {"문제": "문제"}, issue_number=14)

    def test_pr_body_rejects_duplicate_answer_markers(self) -> None:
        template = """## 변경
<!-- cf-answer: 변경 -->
<!-- cf-answer: 변경 -->

Closes #
"""

        with self.assertRaisesRegex(ValueError, "중복"):
            render_pr_template(template, {"변경": "새 동작"}, issue_number=14)

    def test_pr_body_does_not_replace_closing_example_inside_answer(self) -> None:
        template = """## 변경
<!-- cf-answer: 변경 -->

Closes #
"""

        body = render_pr_template(
            template,
            {"변경": "예시:\nCloses #"},
            issue_number=14,
        )

        self.assertIn("예시:\nCloses #", body)
        self.assertTrue(body.rstrip().endswith("Closes #14"))

    def test_repository_templates_render_bodies_that_pass_independent_contracts(self) -> None:
        issue_answers = {
            "work-type": "하네스·워크플로",
            "non-functional": "- 전체 검증 시간 10분 이하",
            "api": "해당 없음. 명령 인자가 바뀌지 않습니다",
            "hld": "실행 진입점이 운영체제에 맞는 Python을 고릅니다",
            "deep-dive": "해당 없음. 대안이 하나입니다",
            "design-evaluation": "- 기존 POSIX 경로 회귀를 테스트로 확인합니다",
            "lld": "1. feat: 실행 경로 선택 추가",
            "pre-deploy": "- 되돌리는 방법: revert PR 10분",
            "background": "Windows와 POSIX 실행 경로가 다릅니다.",
            "goal": "운영체제별 Python을 선택합니다.",
            "in-scope": "- 하네스 실행 경로",
            "out-of-scope": "- 제품 기능",
            "acceptance": "- [ ] 두 운영체제에서 검증이 통과합니다",
            "automated-validation": "- 전체 하네스 검증",
            "manual-validation": "- Windows PowerShell 확인",
            "risky-operations": "- 없음",
            "references": "- Issue #14",
        }
        issue_body = render_issue_form(
            ROOT / ".github" / "ISSUE_TEMPLATE" / "technical-task.yml",
            issue_answers,
        )
        issue_result = validate_issue(
            {
                "title": "[Harness] 공용 하네스 실행 경로 정비",
                "body": issue_body,
                "labels": [{"name": "status:ready"}],
            }
        )
        self.assertNotIn("## Core Entities", issue_body)

        pr_template = (ROOT / ".github" / "pull_request_template.md").read_text(
            encoding="utf-8"
        )
        pr_body = render_pr_template(
            pr_template,
            {
                section: f"{section}에 대한 검증된 내용"
                for section in (*REQUIRED_SECTIONS, *REQUIRED_VERIFICATION_SECTIONS)
            },
            issue_number=14,
        )
        pr_result = validate_pr(
            {
                "title": "[Harness] 공용 하네스 실행 경로 정비",
                "body": pr_body,
                "head": {"ref": "CF-14"},
                "base": {"ref": "develop"},
            },
            linked_issue_title="[Harness] 공용 하네스 실행 경로 정비",
        )

        self.assertTrue(issue_result.is_valid, issue_result.errors)
        self.assertTrue(pr_result.is_valid, pr_result.errors)

    def test_repository_pr_template_renders_result_check_record(self) -> None:
        number = LEGACY_CONTRACT_MAX_ISSUE_NUMBER + 1
        sections = (
            *REQUIRED_SECTIONS,
            *REQUIRED_VERIFICATION_SECTIONS,
            *RESULT_CHECK_SECTIONS,
        )
        template = (ROOT / ".github" / "pull_request_template.md").read_text(
            encoding="utf-8"
        )

        body = render_pr_template(
            template,
            {section: f"{section}에 대한 검증된 내용" for section in sections},
            issue_number=number,
        )
        result = validate_pr(
            {
                "title": "[Harness] 공용 하네스 실행 경로 정비",
                "body": body,
                "head": {"ref": f"CF-{number}"},
                "base": {"ref": "develop"},
            }
        )

        self.assertTrue(result.is_valid, result.errors)
        for section in RESULT_CHECK_SECTIONS:
            self.assertIn(f"### {section}\n", body)
        with self.assertRaisesRegex(ValueError, "누락: 인수 조건별 근거"):
            render_pr_template(
                template,
                {
                    section: "내용"
                    for section in (*REQUIRED_SECTIONS, *REQUIRED_VERIFICATION_SECTIONS)
                },
                issue_number=number,
            )

    def test_legacy_issue_pr_fills_missing_result_check_record(self) -> None:
        template = (ROOT / ".github" / "pull_request_template.md").read_text(
            encoding="utf-8"
        )

        body = render_pr_template(
            template,
            {
                section: "내용"
                for section in (*REQUIRED_SECTIONS, *REQUIRED_VERIFICATION_SECTIONS)
            },
            issue_number=LEGACY_CONTRACT_MAX_ISSUE_NUMBER,
        )

        for section in RESULT_CHECK_SECTIONS:
            self.assertRegex(body, rf"### {section}\n<!--[^\n]*-->\n해당 없음\n")


if __name__ == "__main__":
    unittest.main()
