import unittest
from pathlib import Path

import yaml

from harness.lib.skill_mirror import SKILL_SOURCE


ROOT = Path(__file__).resolve().parents[2]
SKILLS = ROOT / SKILL_SOURCE


class SkillGraphTest(unittest.TestCase):
    def test_repository_contains_only_expected_cf_skills(self) -> None:
        expected = {
            "cf-backend-convention-review",
            "cf-code-understanding",
            "cf-code-review",
            "cf-deep-interview",
            "cf-design-stage-review",
            "cf-design-stages",
            "cf-dom-snapshot-collection",
            "cf-executing-plans",
            "cf-finishing-a-development-branch",
            "cf-github-project-onboarding",
            "cf-grill-me",
            "cf-grilling",
            "cf-issue-lifecycle",
            "cf-issue-workflow",
            "cf-karpathy-llm-wiki",
            "cf-live-autofill-evaluation",
            "cf-llm-wiki-query",
            "cf-post-merge-cleanup",
            "cf-project-issue-planning",
            "cf-site-snapshot-capture",
            "cf-test-driven-development",
            "cf-using-git-worktrees",
            "cf-verification-before-completion",
            "cf-writing-plans",
        }

        actual = {path.name for path in SKILLS.iterdir() if path.is_dir()}

        self.assertEqual(expected, actual)

    def test_lifecycle_connects_planning_delivery_and_cleanup(self) -> None:
        self._assert_references(
            "cf-issue-lifecycle",
            "cf-project-issue-planning",
            "cf-issue-workflow",
            "cf-post-merge-cleanup",
        )

    def test_live_evaluation_connects_separate_snapshot_collection(self) -> None:
        self._assert_references(
            "cf-live-autofill-evaluation",
            "cf-dom-snapshot-collection",
        )

    def test_planning_connects_access_interview_and_grill(self) -> None:
        self._assert_references(
            "cf-project-issue-planning",
            "cf-github-project-onboarding",
            "cf-deep-interview",
            "cf-grill-me",
            "cf-design-stages",
            "cf-design-stage-review",
            "cf-issue-workflow",
        )

    def test_planning_guides_work_type_stages_and_two_confirmations(self) -> None:
        text = (SKILLS / "cf-project-issue-planning" / "SKILL.md").read_text(
            encoding="utf-8"
        )
        ordered = (
            "select_work_type",
            "publish_design",
            "await_design_approval",
            "record_design_approval",
            "publish_planning_contract",
            "await_approval",
            "set_ready",
        )
        rerun = text[text.index("## 재실행") :]

        positions = [rerun.index(f"`{code}`") for code in ordered]
        self.assertEqual(sorted(positions), positions)
        for marker in (
            "harness/policies/design-stages.md",
            "harness/scripts/digest-issue-contract.py",
            "--scope design",
            "--scope contract",
            "PRD·HLD 확정",
            "LLD 확정",
            "단계 검토",
        ):
            self.assertIn(marker, text)

    def test_delivery_connects_all_implementation_stages(self) -> None:
        self._assert_references(
            "cf-issue-workflow",
            "cf-using-git-worktrees",
            "cf-writing-plans",
            "cf-executing-plans",
            "cf-test-driven-development",
            "cf-verification-before-completion",
            "cf-code-review",
            "cf-backend-convention-review",
            "cf-code-understanding",
            "cf-karpathy-llm-wiki",
        )

    def test_delivery_runs_to_result_check_without_waiting(self) -> None:
        text = (SKILLS / "cf-issue-workflow" / "SKILL.md").read_text(encoding="utf-8")
        ordered = (
            "resume_plan",
            "resume_implementation",
            "resume_verification",
            "create_draft_pr",
            "push_branch",
            "record_draft_pr",
            "resume_result_check",
            "resume_knowledge",
            "complete",
        )
        actions = text[text.index("## 3. 계획과 구현") :]

        positions = [actions.index(f"- `{code}`") for code in ordered]
        self.assertEqual(sorted(positions), positions)
        for marker in (
            "code_review=",
            "backend_convention=",
            "not_applicable",
            "-- backend",
            "서브 에이전트",
            "complete result_check",
            "outcome=Approved",
            "approval_digest=<digest>",
            "resume draft_pr`을 실행한 뒤 기존 PR",
            "understanding=",
            "verification_result=passed",
            "인수 조건별 근거",
            "LLD와 달라진 점",
            "배포 전 정할 것",
            "결과 확인",
            "schema 3",
        ):
            self.assertIn(marker, text)

    def test_lifecycle_waits_for_result_check(self) -> None:
        text = (SKILLS / "cf-issue-lifecycle" / "SKILL.md").read_text(encoding="utf-8")

        for marker in (
            "checkpoint_schema",
            "result_check_started",
            "result_check_complete",
            "knowledge_complete",
            "await_result_check",
            "await_pr_edit",
            "review_draft_pr",
        ):
            self.assertIn(marker, text)

    def test_code_understanding_reports_into_result_check(self) -> None:
        text = (SKILLS / "cf-code-understanding" / "SKILL.md").read_text(
            encoding="utf-8"
        )

        for marker in (
            "resume_result_check",
            "resume_understanding",
            "complete result_check",
            "approval_digest",
            "understanding=Answered",
            "report_digest",
        ):
            self.assertIn(marker, text)

    def test_design_stage_skills_read_the_policy_and_stage_references(self) -> None:
        policy = "harness/policies/design-stages.md"
        references = SKILLS / "cf-design-stages" / "references"
        expected = {
            "requirements.md",
            "core-entities.md",
            "api.md",
            "hld.md",
            "deep-dive.md",
            "design-evaluation.md",
            "pre-deploy.md",
        }

        self.assertEqual(expected, {path.name for path in references.iterdir()})
        stages_text = (SKILLS / "cf-design-stages" / "SKILL.md").read_text(encoding="utf-8")
        review_text = (SKILLS / "cf-design-stage-review" / "SKILL.md").read_text(
            encoding="utf-8"
        )
        self.assertIn(policy, stages_text)
        self.assertIn(policy, review_text)
        for name in expected:
            self.assertIn(f"references/{name}", stages_text)
        for verdict in ("충족", "미충족", "해당 없음"):
            self.assertIn(verdict, review_text)
        self.assertNotIn("| 단계 | 검토 질문 | 근거 |", review_text)

    def test_shared_lifecycle_has_no_local_plugin_dependency(self) -> None:
        names = (
            "cf-issue-lifecycle",
            "cf-project-issue-planning",
            "cf-issue-workflow",
            "cf-post-merge-cleanup",
            "cf-writing-plans",
            "cf-executing-plans",
            "cf-grill-me",
        )
        for name in names:
            metadata = self._frontmatter(name).get("metadata", {})
            with self.subTest(name=name):
                self.assertTrue(metadata.get("portable"))
                self.assertEqual([], metadata.get("external_dependencies"))

    def _assert_references(self, source: str, *targets: str) -> None:
        metadata = self._frontmatter(source).get("metadata", {})
        self.assertEqual(list(targets), metadata.get("calls"))

    def _frontmatter(self, name: str) -> dict[str, object]:
        content = (SKILLS / name / "SKILL.md").read_text(encoding="utf-8")
        _, frontmatter, _ = content.split("---", 2)
        value = yaml.safe_load(frontmatter)
        self.assertIsInstance(value, dict)
        return value


if __name__ == "__main__":
    unittest.main()
