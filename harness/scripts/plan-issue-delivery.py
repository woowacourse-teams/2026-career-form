#!/usr/bin/env python3
import argparse
import json
import sys
from collections.abc import Mapping
from hashlib import sha256
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))

from harness.lib.cli import read_json
from harness.lib.issue_delivery import (
    DeliveryError,
    DeliveryObservation,
    next_delivery_action,
)
from harness.lib.workflow_checkpoint import (
    SCHEMA_VERSION,
    CheckpointError,
    WorkflowCheckpoint,
    git_is_clean,
    git_lines,
    git_value,
    load_checkpoint,
    stage_checkpoint,
)


BACKEND_DIRECTORY = "backend"
JAVA_SUFFIX = ".java"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cwd", default=".")
    parser.add_argument("snapshot")
    arguments = parser.parse_args()
    try:
        checkpoint = load_checkpoint(arguments.cwd)
        if checkpoint is None:
            raise DeliveryError("현재 worktree에 체크포인트가 없습니다")
        observation = _observation(
            read_json(arguments.snapshot),
            checkpoint,
            Path(arguments.cwd),
        )
        action = next_delivery_action(checkpoint, observation)
    except (CheckpointError, DeliveryError, ValueError) as error:
        print(error, file=sys.stderr)
        return 2
    print(
        json.dumps(
            {"code": action.code, "reason": action.reason},
            ensure_ascii=False,
        )
    )
    return 0


def _observation(
    payload: Mapping[str, object],
    checkpoint: WorkflowCheckpoint,
    cwd: Path,
) -> DeliveryObservation:
    issue_number = payload.get("issue_number")
    if type(issue_number) is not int or issue_number < 1:
        raise DeliveryError("issue_number는 양의 정수여야 합니다")
    pull_request_number = payload.get("pull_request_number")
    if pull_request_number is not None and (
        type(pull_request_number) is not int or pull_request_number < 1
    ):
        raise DeliveryError("pull_request_number는 양의 정수여야 합니다")
    pull_request_head = payload.get("pull_request_head")
    if pull_request_head is not None and not isinstance(pull_request_head, str):
        raise DeliveryError("pull_request_head는 문자열이어야 합니다")
    if pull_request_number is not None and not pull_request_head:
        raise DeliveryError("Draft PR이 있으면 pull_request_head가 필요합니다")
    return DeliveryObservation(
        issue_number=issue_number,
        branch=git_value(cwd, "branch", "--show-current"),
        head=git_value(cwd, "rev-parse", "HEAD"),
        plan_exists=_plan_exists(checkpoint, cwd),
        understanding_report_matches=_understanding_report_matches(checkpoint, cwd),
        worktree_clean=git_is_clean(cwd),
        java_changed=_java_changed(checkpoint, cwd),
        pull_request_number=pull_request_number,
        pull_request_head=pull_request_head,
    )


def _plan_exists(checkpoint: WorkflowCheckpoint, cwd: Path) -> bool:
    try:
        plan = stage_checkpoint(checkpoint, "plan")
    except CheckpointError:
        return False
    path_value = dict(plan.evidence).get("plan_path")
    if not path_value:
        return False
    expected = _git_metadata_path(cwd, "cf-workflow/plan.md")
    recorded = Path(path_value)
    if not recorded.is_absolute():
        recorded = cwd / recorded
    return recorded.resolve() == expected.resolve() and expected.is_file()


def _understanding_report_matches(
    checkpoint: WorkflowCheckpoint,
    cwd: Path,
) -> bool:
    # schema 4는 이해 확인 결과를 result_check 단계의 근거로 남긴다.
    stage = (
        "result_check"
        if checkpoint.schema_version >= SCHEMA_VERSION
        else "understanding"
    )
    try:
        understanding = stage_checkpoint(checkpoint, stage)
    except CheckpointError:
        return False
    values = dict(understanding.evidence)
    report_path = values.get("report_path")
    digest = values.get("report_digest")
    if not report_path or not digest:
        return False
    expected = _git_metadata_path(cwd, "cf-workflow/understanding.md")
    recorded = Path(report_path)
    if not recorded.is_absolute():
        recorded = cwd / recorded
    try:
        actual_digest = sha256(expected.read_bytes()).hexdigest()
    except OSError:
        return False
    return recorded.resolve() == expected.resolve() and actual_digest == digest


def _java_changed(checkpoint: WorkflowCheckpoint, cwd: Path) -> bool:
    """기준 브랜치 이후 backend 아래 Java 파일이 바뀌었는지 본다."""
    if checkpoint.schema_version < SCHEMA_VERSION:
        return False
    setting = f"branch.{checkpoint.branch}.career-form-base"
    try:
        base = git_value(cwd, "config", "--get", setting)
    except CheckpointError as error:
        raise DeliveryError(
            f"기준 브랜치 설정이 없습니다: git config {setting} origin/<기준 브랜치>"
        ) from error
    changed = git_lines(
        cwd,
        "diff",
        "--name-only",
        f"{base}...HEAD",
        "--",
        BACKEND_DIRECTORY,
    )
    return any(name.endswith(JAVA_SUFFIX) for name in changed)


def _git_metadata_path(cwd: Path, value: str) -> Path:
    resolved = Path(git_value(cwd, "rev-parse", "--git-path", value))
    return resolved if resolved.is_absolute() else cwd / resolved


if __name__ == "__main__":
    raise SystemExit(main())
