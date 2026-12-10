from dataclasses import dataclass

from harness.lib.workflow_checkpoint import (
    SCHEMA_VERSION,
    CheckpointError,
    StageCheckpoint,
    WorkflowCheckpoint,
    stage_checkpoint,
)


class DeliveryError(ValueError):
    pass


@dataclass(frozen=True)
class DeliveryObservation:
    issue_number: int
    branch: str
    head: str
    plan_exists: bool
    understanding_report_matches: bool = False
    worktree_clean: bool = True
    java_changed: bool = False
    code_changed_since_verification: bool = False
    pull_request_number: int | None = None
    pull_request_head: str | None = None


@dataclass(frozen=True)
class DeliveryAction:
    code: str
    reason: str


def next_delivery_action(
    checkpoint: WorkflowCheckpoint,
    observation: DeliveryObservation,
) -> DeliveryAction:
    _validate_identity(checkpoint, observation)
    records = {record.name: record for record in checkpoint.stages}
    plan = records.get("plan")
    if plan is None or plan.status != "completed" or not observation.plan_exists:
        return DeliveryAction(
            "resume_plan",
            "계획 완료 근거를 다시 확인해야 합니다.",
        )
    implementation = records.get("implementation")
    if implementation is None or implementation.status != "completed":
        return DeliveryAction(
            "resume_implementation",
            "구현 단계부터 이어서 작업해야 합니다.",
        )
    if checkpoint.schema_version >= SCHEMA_VERSION:
        return _next_result_check_action(records, observation)
    knowledge = records.get("knowledge")
    if checkpoint.schema_version >= 2 and (
        knowledge is None or knowledge.status != "completed"
    ):
        return DeliveryAction(
            "resume_knowledge",
            "지식 후보를 한 번에 확인하고 확정해야 합니다.",
        )
    verification = records.get("verification")
    if verification is None or verification.status != "completed":
        return DeliveryAction(
            "resume_verification",
            "현재 구현 결과를 검증해야 합니다.",
        )
    if (
        verification.completed_head != observation.head
        or not observation.worktree_clean
    ):
        return DeliveryAction(
            "resume_verification",
            "현재 Git 상태가 완료된 검증 근거와 다릅니다.",
        )
    understanding = records.get("understanding")
    if checkpoint.schema_version >= 3 and (
        understanding is None
        or understanding.status != "completed"
        or understanding.completed_head != observation.head
        or not observation.understanding_report_matches
    ):
        return DeliveryAction(
            "resume_understanding",
            "현재 코드 이해 보고서와 확인 기록을 다시 확인해야 합니다.",
        )
    draft_pr = records.get("draft_pr")
    if observation.pull_request_number is not None:
        if observation.pull_request_head != observation.head:
            raise DeliveryError("Draft PR HEAD가 현재 HEAD와 다릅니다")
        if draft_pr is None or draft_pr.status == "running":
            return DeliveryAction(
                "record_draft_pr",
                "기존 Draft PR을 완료 근거로 기록해야 합니다.",
            )
        return DeliveryAction("complete", "Draft PR 생성 단계까지 완료됐습니다.")
    if draft_pr is None:
        return DeliveryAction(
            "create_draft_pr",
            "현재 HEAD 검증이 끝나 Draft PR을 만들 수 있습니다.",
        )
    if draft_pr.status == "running":
        return DeliveryAction(
            "create_draft_pr",
            "Draft PR 생성 단계가 완료되지 않았습니다.",
        )
    raise DeliveryError("완료된 Draft PR의 원격 상태를 확인할 수 없습니다")


def _next_result_check_action(
    records: dict[str, StageCheckpoint],
    observation: DeliveryObservation,
) -> DeliveryAction:
    """schema 4: verification, draft_pr, result_check, knowledge 순서를 판정한다."""
    verification = records.get("verification")
    if verification is None or verification.status != "completed":
        return DeliveryAction(
            "resume_verification",
            "현재 구현 결과를 검증하고 코드 리뷰를 해야 합니다.",
        )
    backend_convention = dict(verification.evidence).get("backend_convention")
    if observation.java_changed and backend_convention == "not_applicable":
        return DeliveryAction(
            "resume_verification",
            "backend Java 변경이 있어 cf-backend-convention-review 근거가 필요합니다.",
        )
    result_check = records.get("result_check")
    if result_check is not None and result_check.status == "completed":
        return _after_result_check_action(records, observation, verification)
    if (
        verification.completed_head != observation.head
        or not observation.worktree_clean
    ):
        return DeliveryAction(
            "resume_verification",
            "현재 Git 상태가 완료된 검증 근거와 다릅니다.",
        )
    return _draft_pr_action(records.get("draft_pr"), observation)


def _draft_pr_action(
    draft_pr: StageCheckpoint | None,
    observation: DeliveryObservation,
) -> DeliveryAction:
    if observation.pull_request_number is None:
        _require_no_completed_draft_pr(draft_pr)
        return DeliveryAction(
            "create_draft_pr",
            "현재 HEAD 검증이 끝나 Draft PR을 만들 수 있습니다.",
        )
    if observation.pull_request_head != observation.head:
        return DeliveryAction(
            "push_branch",
            "Draft PR HEAD가 현재 HEAD와 같아지도록 작업 브랜치를 push해야 합니다.",
        )
    if draft_pr is None or draft_pr.status == "running":
        return DeliveryAction(
            "record_draft_pr",
            "기존 Draft PR을 완료 근거로 기록해야 합니다.",
        )
    return DeliveryAction(
        "resume_result_check",
        "결과 보고, 지식 후보, 코드 이해 질문을 한 번에 제시하고 "
        "사람의 결과 확인을 받아야 합니다.",
    )


def _after_result_check_action(
    records: dict[str, StageCheckpoint],
    observation: DeliveryObservation,
    verification: StageCheckpoint,
) -> DeliveryAction:
    if observation.code_changed_since_verification:
        return DeliveryAction(
            "resume_verification",
            "결과 확인 뒤 llm-wiki 밖의 변경이 있어 검증부터 다시 해야 합니다.",
        )
    if observation.pull_request_number is None:
        _require_no_completed_draft_pr(records.get("draft_pr"))
    if not observation.understanding_report_matches:
        if verification.completed_head != observation.head:
            # 결과 확인은 검증한 HEAD에서만 완료할 수 있다.
            return DeliveryAction(
                "resume_verification",
                "지식 커밋 뒤 결과 확인을 다시 하려면 현재 HEAD를 먼저 검증해야 합니다.",
            )
        return DeliveryAction(
            "resume_result_check",
            "코드 이해 보고서가 결과 확인 때와 달라 결과 확인을 다시 받아야 합니다.",
        )
    knowledge = records.get("knowledge")
    if knowledge is None or knowledge.status != "completed":
        return DeliveryAction(
            "resume_knowledge",
            "승인된 지식 후보를 raw와 Wiki에 반영하거나 "
            "No reusable knowledge로 완료해야 합니다.",
        )
    if knowledge.completed_head != observation.head or not observation.worktree_clean:
        return DeliveryAction(
            "resume_knowledge",
            "지식 반영 뒤 Git 상태가 완료 근거와 다릅니다.",
        )
    if observation.pull_request_head != observation.head:
        return DeliveryAction(
            "push_branch",
            "지식 커밋이 Draft PR에 반영되도록 작업 브랜치를 push해야 합니다.",
        )
    return DeliveryAction("complete", "결과 확인과 지식 반영까지 완료됐습니다.")


def _require_no_completed_draft_pr(draft_pr: StageCheckpoint | None) -> None:
    if draft_pr is not None and draft_pr.status == "completed":
        raise DeliveryError("완료된 Draft PR의 원격 상태를 확인할 수 없습니다")


def _validate_identity(
    checkpoint: WorkflowCheckpoint,
    observation: DeliveryObservation,
) -> None:
    if checkpoint.issue_number != observation.issue_number:
        raise DeliveryError("체크포인트 Issue 번호가 현재 Issue와 다릅니다")
    if checkpoint.branch != observation.branch:
        raise DeliveryError("체크포인트 브랜치가 현재 브랜치와 다릅니다")
    if not observation.head:
        raise DeliveryError("현재 HEAD를 확인할 수 없습니다")
    try:
        stage_checkpoint(checkpoint, checkpoint.current_stage)
    except CheckpointError as error:
        raise DeliveryError(str(error)) from error
