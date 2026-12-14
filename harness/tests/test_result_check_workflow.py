import json
import os
import subprocess
import sys
import tempfile
import unittest
from dataclasses import replace
from hashlib import sha256
from pathlib import Path

from harness.lib.issue_delivery import (
    DeliveryError,
    DeliveryObservation,
    next_delivery_action,
)
from harness.lib.issue_lifecycle import (
    LifecycleSnapshot,
    lifecycle_snapshot_from,
    next_lifecycle_action,
)
from harness.lib.tool_guard import evaluate_tool_use
from harness.lib.workflow_checkpoint import (
    LOCAL_GIT_ENVIRONMENT,
    SCHEMA_VERSION,
    WORKFLOW_STAGES,
    CheckpointError,
    StageCheckpoint,
    WorkflowCheckpoint,
    approve_knowledge,
    begin_stage,
    checkpoint_from,
    checkpoint_payload,
    complete_stage,
    knowledge_digest,
    initialize_checkpoint,
    replace_knowledge_candidates,
    save_checkpoint,
)


ROOT = Path(__file__).resolve().parents[2]
SCRIPTS = ROOT / "harness" / "scripts"


VERIFICATION = {
    "command": "harness/scripts/verify.py",
    "result": "passed",
    "code_review": "passed",
    "backend_convention": "not_applicable",
}
NO_CANDIDATES_DIGEST = sha256(b"[]").hexdigest()
RESULT_CHECK = {
    "outcome": "Approved",
    "approval_digest": NO_CANDIDATES_DIGEST,
    "understanding": "Skipped",
    "report_path": ".git/cf-workflow/understanding.md",
    "report_digest": "a" * 64,
}
OBSERVED = DeliveryObservation(
    issue_number=900,
    branch="CF-900",
    head="verified-head",
    plan_exists=True,
    understanding_report_matches=True,
)
WITH_PR = replace(OBSERVED, pull_request_number=901, pull_request_head="verified-head")
PR_EVIDENCE = {
    "pr_number": "901",
    "pr_url": "https://github.com/woowacourse-teams/2026-career-form/pull/901",
}


def _initial() -> WorkflowCheckpoint:
    return WorkflowCheckpoint(
        schema_version=SCHEMA_VERSION,
        issue_number=900,
        branch="CF-900",
        current_stage="plan",
        stages=(StageCheckpoint("plan", "running", "start-head"),),
    )


def _advance(
    checkpoint: WorkflowCheckpoint,
    stage: str,
    head: str,
    evidence: dict[str, str],
) -> WorkflowCheckpoint:
    started = begin_stage(checkpoint, stage=stage, head=head)
    return complete_stage(started, stage=stage, head=head, evidence=evidence)


def _implemented() -> WorkflowCheckpoint:
    checkpoint = complete_stage(
        _initial(),
        stage="plan",
        head="plan-head",
        evidence={"plan_path": ".git/cf-workflow/plan.md"},
    )
    return _advance(
        checkpoint, "implementation", "verified-head", {"commit": "verified-head"}
    )


def _verified(**overrides: str) -> WorkflowCheckpoint:
    return _advance(
        _implemented(), "verification", "verified-head", {**VERIFICATION, **overrides}
    )


def _draft_pr_recorded() -> WorkflowCheckpoint:
    return _advance(_verified(), "draft_pr", "verified-head", PR_EVIDENCE)


def _result_checked() -> WorkflowCheckpoint:
    checkpoint = begin_stage(
        _draft_pr_recorded(), stage="result_check", head="verified-head"
    )
    checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))
    return complete_stage(
        checkpoint, stage="result_check", head="verified-head", evidence=RESULT_CHECK
    )


def _knowledge_done() -> WorkflowCheckpoint:
    checkpoint = _result_checked()
    return _advance(
        checkpoint,
        "knowledge",
        "verified-head",
        {
            "outcome": "No reusable knowledge",
            "approval_digest": knowledge_digest(checkpoint),
        },
    )


class ResultCheckCheckpointTest(unittest.TestCase):
    def test_schema_four_orders_result_check_before_knowledge(self) -> None:
        self.assertEqual(4, SCHEMA_VERSION)
        self.assertEqual(
            ("plan", "implementation", "verification", "draft_pr", "result_check", "knowledge"),
            WORKFLOW_STAGES,
        )

    def test_schema_four_cannot_start_knowledge_after_implementation(self) -> None:
        with self.assertRaisesRegex(CheckpointError, "단계 순서"):
            begin_stage(_implemented(), stage="knowledge", head="verified-head")

    def test_verification_needs_review_evidence(self) -> None:
        started = begin_stage(_implemented(), stage="verification", head="verified-head")

        for missing in ("code_review", "backend_convention"):
            evidence = {key: value for key, value in VERIFICATION.items() if key != missing}
            with self.assertRaisesRegex(CheckpointError, missing):
                complete_stage(
                    started, stage="verification", head="verified-head", evidence=evidence
                )
        with self.assertRaisesRegex(CheckpointError, "backend_convention"):
            complete_stage(
                started,
                stage="verification",
                head="verified-head",
                evidence={**VERIFICATION, "backend_convention": "skipped"},
            )

    def test_result_check_needs_human_approval_of_current_candidates(self) -> None:
        checkpoint = begin_stage(
            _draft_pr_recorded(), stage="result_check", head="verified-head"
        )

        with self.assertRaisesRegex(CheckpointError, "사람 승인"):
            complete_stage(
                checkpoint, stage="result_check", head="verified-head", evidence=RESULT_CHECK
            )

    def test_result_check_needs_understanding_outcome_and_report(self) -> None:
        checkpoint = begin_stage(
            _draft_pr_recorded(), stage="result_check", head="verified-head"
        )
        checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))

        for evidence in (
            {**RESULT_CHECK, "outcome": "Pending"},
            {**RESULT_CHECK, "understanding": "Passed"},
            {**RESULT_CHECK, "report_digest": "short"},
        ):
            with self.assertRaisesRegex(CheckpointError, "result_check"):
                complete_stage(
                    checkpoint, stage="result_check", head="verified-head", evidence=evidence
                )

    def test_recorded_knowledge_needs_a_new_verification_result(self) -> None:
        checkpoint = replace_knowledge_candidates(
            begin_stage(_draft_pr_recorded(), stage="result_check", head="verified-head"),
            ("유형별 설계 단계는 design_stages.py 한 곳에 둔다",),
        )
        checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))
        checkpoint = complete_stage(
            checkpoint,
            stage="result_check",
            head="verified-head",
            evidence={**RESULT_CHECK, "approval_digest": knowledge_digest(checkpoint)},
        )
        started = begin_stage(checkpoint, stage="knowledge", head="verified-head")
        recorded = {
            "outcome": "Recorded",
            "approval_digest": knowledge_digest(checkpoint),
            "manifest": "llm-wiki/raw/issues/CF-900/manifest.json",
        }

        with self.assertRaisesRegex(CheckpointError, "verification_result"):
            complete_stage(started, stage="knowledge", head="knowledge-head", evidence=recorded)
        completed = complete_stage(
            started,
            stage="knowledge",
            head="knowledge-head",
            evidence={
                **recorded,
                "verification_command": "harness/scripts/verify.py",
                "verification_result": "passed",
            },
        )
        self.assertEqual("knowledge-head", completed.stages[-1].completed_head)

    def test_result_check_must_finish_at_the_verified_head(self) -> None:
        checkpoint = begin_stage(
            _draft_pr_recorded(), stage="result_check", head="verified-head"
        )
        checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))

        with self.assertRaisesRegex(CheckpointError, "검증한 HEAD"):
            complete_stage(
                checkpoint, stage="result_check", head="unverified-head", evidence=RESULT_CHECK
            )

    def test_result_check_records_the_approved_candidate_digest(self) -> None:
        checkpoint = begin_stage(
            _draft_pr_recorded(), stage="result_check", head="verified-head"
        )
        checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))

        with self.assertRaisesRegex(CheckpointError, "approval_digest"):
            complete_stage(
                checkpoint,
                stage="result_check",
                head="verified-head",
                evidence={**RESULT_CHECK, "approval_digest": "b" * 64},
            )

    def test_knowledge_must_match_candidates_approved_at_result_check(self) -> None:
        checkpoint = replace_knowledge_candidates(
            _result_checked(), ("결과 확인 뒤에 바꾼 후보",)
        )
        checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))
        started = begin_stage(checkpoint, stage="knowledge", head="verified-head")

        with self.assertRaisesRegex(CheckpointError, "결과 확인에서 승인"):
            complete_stage(
                started,
                stage="knowledge",
                head="verified-head",
                evidence={
                    "outcome": "Recorded",
                    "approval_digest": knowledge_digest(checkpoint),
                    "manifest": "llm-wiki/raw/issues/CF-900/manifest.json",
                    "verification_command": "harness/scripts/verify.py",
                    "verification_result": "passed",
                },
            )

    def test_no_knowledge_outcome_cannot_move_past_the_verified_head(self) -> None:
        checkpoint = _result_checked()
        started = begin_stage(checkpoint, stage="knowledge", head="verified-head")

        with self.assertRaisesRegex(CheckpointError, "검증한 HEAD"):
            complete_stage(
                started,
                stage="knowledge",
                head="unverified-head",
                evidence={
                    "outcome": "No reusable knowledge",
                    "approval_digest": knowledge_digest(checkpoint),
                },
            )

    def test_schema_four_checkpoint_round_trips(self) -> None:
        checkpoint = _knowledge_done()

        self.assertEqual(checkpoint, checkpoint_from(checkpoint_payload(checkpoint)))

    def test_schema_three_keeps_knowledge_before_verification(self) -> None:
        legacy = replace(_initial(), schema_version=3)
        legacy = complete_stage(
            legacy, stage="plan", head="plan-head", evidence={"plan_path": "plan.md"}
        )
        legacy = _advance(legacy, "implementation", "head", {"commit": "head"})
        legacy = begin_stage(legacy, stage="knowledge", head="head")

        self.assertEqual("knowledge", legacy.current_stage)
        with self.assertRaisesRegex(CheckpointError, "지원하지 않는 단계"):
            begin_stage(legacy, stage="result_check", head="head")
        self.assertEqual(3, checkpoint_from(checkpoint_payload(legacy)).schema_version)


class ResultCheckDeliveryTest(unittest.TestCase):
    def test_verification_follows_implementation_without_knowledge(self) -> None:
        action = next_delivery_action(_implemented(), OBSERVED)

        self.assertEqual("resume_verification", action.code)

    def test_creates_draft_pr_right_after_verification(self) -> None:
        action = next_delivery_action(_verified(), OBSERVED)

        self.assertEqual("create_draft_pr", action.code)

    def test_java_change_needs_backend_convention_review(self) -> None:
        java = replace(OBSERVED, java_changed=True)

        self.assertEqual("resume_verification", next_delivery_action(_verified(), java).code)
        for outcome in ("passed", "reported"):
            action = next_delivery_action(_verified(backend_convention=outcome), java)
            self.assertEqual("create_draft_pr", action.code, outcome)

    def test_changed_head_needs_verification_again(self) -> None:
        action = next_delivery_action(_verified(), replace(OBSERVED, head="other-head"))

        self.assertEqual("resume_verification", action.code)

    def test_records_existing_draft_pr(self) -> None:
        self.assertEqual("record_draft_pr", next_delivery_action(_verified(), WITH_PR).code)

    def test_pushes_when_draft_pr_head_is_behind(self) -> None:
        behind = replace(WITH_PR, pull_request_head="older-head")

        self.assertEqual("push_branch", next_delivery_action(_verified(), behind).code)

    def test_result_check_follows_draft_pr(self) -> None:
        action = next_delivery_action(_draft_pr_recorded(), WITH_PR)

        self.assertEqual("resume_result_check", action.code)

    def test_knowledge_follows_result_check(self) -> None:
        self.assertEqual("resume_knowledge", next_delivery_action(_result_checked(), WITH_PR).code)

    def test_result_check_repeats_when_report_changed(self) -> None:
        changed = replace(WITH_PR, understanding_report_matches=False)

        self.assertEqual("resume_result_check", next_delivery_action(_result_checked(), changed).code)

    def test_code_change_after_result_check_needs_verification_again(self) -> None:
        changed = replace(WITH_PR, code_changed_since_verification=True)

        for checkpoint in (_result_checked(), _knowledge_done()):
            action = next_delivery_action(checkpoint, changed)

            self.assertEqual("resume_verification", action.code)

    def test_changed_report_after_knowledge_commit_needs_verification(self) -> None:
        moved = replace(
            WITH_PR,
            head="knowledge-head",
            pull_request_head="knowledge-head",
            understanding_report_matches=False,
        )

        action = next_delivery_action(_result_checked(), moved)

        self.assertEqual("resume_verification", action.code)

    def test_completes_after_knowledge_at_pushed_head(self) -> None:
        self.assertEqual("complete", next_delivery_action(_knowledge_done(), WITH_PR).code)

    def test_pushes_knowledge_commit_before_completion(self) -> None:
        checkpoint = _knowledge_done()
        knowledge = replace(checkpoint.stages[-1], completed_head="knowledge-head")
        moved = replace(checkpoint, stages=(*checkpoint.stages[:-1], knowledge))
        local = replace(WITH_PR, head="knowledge-head")

        self.assertEqual("push_branch", next_delivery_action(moved, local).code)
        pushed = replace(local, pull_request_head="knowledge-head")
        self.assertEqual("complete", next_delivery_action(moved, pushed).code)

    def test_completed_draft_pr_without_remote_pr_is_an_error(self) -> None:
        with self.assertRaises(DeliveryError):
            next_delivery_action(_draft_pr_recorded(), OBSERVED)


class ResultCheckGuardTest(unittest.TestCase):
    PAYLOAD = {
        "tool_name": "Bash",
        "tool_input": {"command": "gh pr create --draft --body-file /tmp/pr.md"},
    }

    def _decide(self, checkpoint: WorkflowCheckpoint, head: str = "verified-head", clean: bool = True):
        return evaluate_tool_use(
            self.PAYLOAD,
            branch="CF-900",
            checkpoint=checkpoint,
            current_head=head,
            worktree_clean=clean,
        )

    def test_allows_draft_pr_with_verification_only(self) -> None:
        self.assertFalse(self._decide(_verified()).blocked)

    def test_blocks_draft_pr_without_current_verification(self) -> None:
        self.assertTrue(self._decide(_implemented()).blocked)
        self.assertTrue(self._decide(_verified(), head="other-head").blocked)
        self.assertTrue(self._decide(_verified(), clean=False).blocked)


class ResultCheckLifecycleTest(unittest.TestCase):
    DRAFT = LifecycleSnapshot(
        issue_number=900,
        issue_status="status:in-progress",
        pull_request_state="OPEN",
        pull_request_is_draft=True,
        checkpoint_schema=4,
        result_check_started=True,
    )

    def test_waits_for_result_check_on_schema_four(self) -> None:
        action = next_lifecycle_action(replace(self.DRAFT, pr_edit_confirmed=True))

        self.assertEqual("await_result_check", action.code)

    def test_keeps_delivering_until_result_check_starts(self) -> None:
        action = next_lifecycle_action(replace(self.DRAFT, result_check_started=False))

        self.assertEqual("deliver_issue", action.code)
        self.assertEqual("cf-issue-workflow", action.skill)

    def test_delivers_knowledge_after_result_check(self) -> None:
        action = next_lifecycle_action(replace(self.DRAFT, result_check_complete=True))

        self.assertEqual("deliver_issue", action.code)
        self.assertEqual("cf-issue-workflow", action.skill)

    def test_reviews_draft_pr_after_result_check_and_knowledge(self) -> None:
        action = next_lifecycle_action(
            replace(self.DRAFT, result_check_complete=True, knowledge_complete=True)
        )

        self.assertEqual("review_draft_pr", action.code)

    def test_schema_three_still_waits_for_pr_edit(self) -> None:
        for schema in (None, 3):
            legacy = replace(self.DRAFT, checkpoint_schema=schema)

            self.assertEqual("await_pr_edit", next_lifecycle_action(legacy).code)
            self.assertEqual(
                "review_draft_pr",
                next_lifecycle_action(replace(legacy, pr_edit_confirmed=True)).code,
            )

    def test_snapshot_reads_result_check_fields(self) -> None:
        snapshot = lifecycle_snapshot_from(
            {
                "issue_number": 900,
                "issue_status": "status:in-progress",
                "checkpoint_schema": 4,
                "result_check_started": True,
                "result_check_complete": True,
                "knowledge_complete": False,
            }
        )

        self.assertEqual(4, snapshot.checkpoint_schema)
        self.assertTrue(snapshot.result_check_started)
        self.assertTrue(snapshot.result_check_complete)
        with self.assertRaises(ValueError):
            lifecycle_snapshot_from({"checkpoint_schema": "4"})


class ResultCheckScriptTest(unittest.TestCase):
    def test_checkpoint_script_initializes_schema_four(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))

            result = self._script(
                "manage-workflow-checkpoint", "--cwd", str(repository), "init", "900"
            )

        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual(4, json.loads(result.stdout)["schema_version"])

    def test_delivery_script_requires_convention_review_for_java_change(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._commit_file(repository, "backend/src/Profile.java", "class Profile {}")
            not_applicable = self._delivery(repository, backend_convention="not_applicable")
            reviewed = self._delivery(repository, backend_convention="passed")

        self.assertEqual("resume_verification", not_applicable["code"])
        self.assertIn("cf-backend-convention-review", not_applicable["reason"])
        self.assertEqual("create_draft_pr", reviewed["code"])

    def test_delivery_script_ignores_changes_outside_backend_java(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._commit_file(repository, "backend/README.md", "문서")
            self._commit_file(repository, "frontend/src/App.java", "class App {}")
            action = self._delivery(repository, backend_convention="not_applicable")

        self.assertEqual("create_draft_pr", action["code"])

    def test_delivery_script_detects_non_ascii_java_path(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._commit_file(repository, "backend/src/프로필.java", "class 프로필 {}")
            action = self._delivery(repository, backend_convention="not_applicable")

        self.assertEqual("resume_verification", action["code"])

    def test_delivery_script_needs_base_branch_setting(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._git(repository, "config", "--unset", "branch.CF-900.career-form-base")
            self._save(repository, "verification")
            result = self._run_delivery(repository)

        self.assertEqual(2, result.returncode)
        self.assertIn("career-form-base", result.stderr)

    def test_delivery_script_rejects_base_that_is_not_a_long_lived_branch(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._git(repository, "config", "branch.CF-900.career-form-base", "HEAD")
            self._save(repository, "verification")
            result = self._run_delivery(repository)

        self.assertEqual(2, result.returncode)
        self.assertIn("허용되지 않은 검증 기준 ref", result.stderr)

    def test_delivery_script_reads_base_only_after_verification(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._git(repository, "config", "--unset", "branch.CF-900.career-form-base")
            self._save(repository, "implementation")
            result = self._run_delivery(repository)

        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual("resume_verification", json.loads(result.stdout)["code"])

    def test_delivery_script_reverifies_code_committed_after_result_check(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._save(repository, "result_check")
            self._commit_file(repository, "llm-wiki/wiki/topics/note.md", "지식")
            wiki_only = self._run_delivery(repository, with_pull_request=True)
            self._commit_file(repository, "harness/lib/late.py", "LATE = True")
            code = self._run_delivery(repository, with_pull_request=True)

        self.assertEqual("resume_knowledge", json.loads(wiki_only.stdout)["code"])
        self.assertEqual("resume_verification", json.loads(code.stdout)["code"])

    def test_delivery_script_reverifies_uncommitted_code_after_result_check(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repository = self._repository(Path(directory))
            self._save(repository, "result_check")
            (repository / "late.py").write_text("LATE = True", encoding="utf-8")
            result = self._run_delivery(repository, with_pull_request=True)

        self.assertEqual("resume_verification", json.loads(result.stdout)["code"])

    def _delivery(self, repository: Path, *, backend_convention: str) -> dict[str, str]:
        self._save(repository, "verification", backend_convention=backend_convention)
        result = self._run_delivery(repository)
        self.assertEqual(0, result.returncode, result.stderr)
        return json.loads(result.stdout)

    def _run_delivery(
        self,
        repository: Path,
        *,
        with_pull_request: bool = False,
    ) -> subprocess.CompletedProcess[str]:
        payload: dict[str, object] = {"issue_number": 900}
        if with_pull_request:
            payload = {
                **payload,
                "pull_request_number": 901,
                "pull_request_head": self._git(repository, "rev-parse", "HEAD"),
            }
        snapshot = repository.parent / "snapshot.json"
        snapshot.write_text(json.dumps(payload), encoding="utf-8")
        return self._script(
            "plan-issue-delivery", "--cwd", str(repository), str(snapshot)
        )

    def _save(
        self,
        repository: Path,
        last_stage: str,
        *,
        backend_convention: str = "not_applicable",
    ) -> None:
        """현재 HEAD에서 last_stage까지 완료한 schema 4 체크포인트를 저장한다."""
        head = self._git(repository, "rev-parse", "HEAD")
        metadata = Path(self._git(repository, "rev-parse", "--git-path", "cf-workflow"))
        metadata = metadata if metadata.is_absolute() else repository / metadata
        metadata.mkdir(parents=True, exist_ok=True)
        plan = metadata / "plan.md"
        plan.write_text("# 계획\n", encoding="utf-8")
        report = metadata / "understanding.md"
        report.write_text("# 보고서\n", encoding="utf-8")
        checkpoint_file = metadata / "checkpoint.json"
        if checkpoint_file.exists():
            checkpoint_file.unlink()
        checkpoint = initialize_checkpoint(
            repository, issue_number=900, branch="CF-900", head=head
        )
        checkpoint = complete_stage(
            checkpoint, stage="plan", head=head, evidence={"plan_path": str(plan)}
        )
        evidence = {
            "implementation": {"commit": head},
            "verification": {**VERIFICATION, "backend_convention": backend_convention},
            "draft_pr": PR_EVIDENCE,
            "result_check": {
                **RESULT_CHECK,
                "report_path": str(report),
                "report_digest": sha256(report.read_bytes()).hexdigest(),
            },
        }
        for stage, values in evidence.items():
            if stage == "result_check":
                checkpoint = begin_stage(checkpoint, stage=stage, head=head)
                checkpoint = approve_knowledge(checkpoint, knowledge_digest(checkpoint))
                checkpoint = complete_stage(
                    checkpoint, stage=stage, head=head, evidence=values
                )
            else:
                checkpoint = _advance(checkpoint, stage, head, values)
            if stage == last_stage:
                break
        save_checkpoint(repository, checkpoint)

    def _repository(self, root: Path) -> Path:
        repository = root / "repository"
        repository.mkdir()
        self._git(repository, "init", "-q", "-b", "develop")
        self._git(repository, "config", "user.name", "Harness Test")
        self._git(repository, "config", "user.email", "harness@example.invalid")
        self._git(repository, "config", "commit.gpgsign", "false")
        self._git(repository, "commit", "--allow-empty", "-q", "-m", "initial")
        self._git(repository, "update-ref", "refs/remotes/origin/develop", "HEAD")
        self._git(repository, "switch", "-q", "-c", "CF-900")
        self._git(
            repository, "config", "branch.CF-900.career-form-base", "origin/develop"
        )
        return repository

    def _commit_file(self, repository: Path, name: str, content: str) -> None:
        path = repository / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        self._git(repository, "add", name)
        self._git(repository, "commit", "-q", "-m", f"add {name}")

    def _git(self, repository: Path, *arguments: str) -> str:
        return subprocess.run(
            ("git", *arguments),
            cwd=repository,
            env=self._environment(),
            capture_output=True,
            text=True,
            check=True,
        ).stdout.strip()

    def _script(self, script: str, *arguments: str) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            (sys.executable, str(SCRIPTS / f"{script}.py"), *arguments),
            cwd=ROOT,
            env=self._environment(),
            capture_output=True,
            text=True,
            check=False,
        )

    def _environment(self) -> dict[str, str]:
        return {
            key: value
            for key, value in os.environ.items()
            if key not in LOCAL_GIT_ENVIRONMENT
        }


if __name__ == "__main__":
    unittest.main()
