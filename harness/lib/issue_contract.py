import re
from collections.abc import Mapping

from harness.lib.design_stages import (
    BASE_SECTIONS,
    CONDITIONAL,
    LEGACY_CONTRACT_MAX_ISSUE_NUMBER,
    NOT_APPLICABLE_FREE_SECTIONS,
    NOT_APPLICABLE_WITH_REASON_SECTIONS,
    REQUIRED,
    WORK_TYPE_SECTION,
    WORK_TYPES,
    has_not_applicable_reason,
    is_not_applicable,
    parse_work_type,
    section_requirements,
)
from harness.lib.markdown_sections import extract_sections
from harness.lib.result import ValidationResult
from harness.lib.work_title import validate_work_title


REQUIRED_SECTIONS = BASE_SECTIONS
CHECKLIST_PATTERN = re.compile(r"(?m)^- \[[ xX]\]\s+\S")
FINALIZED_STATUS_LABELS = (
    "status:ready",
    "status:in-progress",
    "status:blocked",
    "status:review",
)


def validate_issue_event(event: Mapping[str, object]) -> ValidationResult:
    issue = event.get("issue")
    if not isinstance(issue, Mapping):
        return ValidationResult(("GitHub 이벤트에 Issue 정보가 없습니다",))

    action = event.get("action")
    if action == "edited":
        changes = event.get("changes")
        labels = _label_names(issue.get("labels"))
        body_changed = isinstance(changes, Mapping) and "body" in changes
        if body_changed and any(label in FINALIZED_STATUS_LABELS for label in labels):
            return ValidationResult(("ready 이후에는 Issue 본문을 수정할 수 없습니다",))
        return ValidationResult()

    label = event.get("label")
    if (
        action == "labeled"
        and isinstance(label, Mapping)
        and label.get("name") == "status:ready"
    ):
        return validate_issue(issue)
    return ValidationResult()


def validate_issue(payload: Mapping[str, object]) -> ValidationResult:
    title = payload.get("title")
    body = payload.get("body")
    labels = payload.get("labels")
    errors: list[str] = []

    if not isinstance(title, str):
        errors.append("Issue 제목이 필요합니다")
    else:
        errors.extend(validate_work_title(title).errors)
    if not isinstance(body, str):
        errors.append("Issue 본문이 필요합니다")
        return ValidationResult(tuple(errors))

    label_names = _label_names(labels)
    if "status:ready" not in label_names:
        errors.append("status:ready 라벨이 필요합니다")

    sections = extract_sections(body)
    if _uses_legacy_contract(payload.get("number"), sections):
        errors.extend(_missing_sections(sections, REQUIRED_SECTIONS))
    else:
        errors.extend(_work_type_errors(sections))

    acceptance = sections.get("인수 조건", "")
    if CHECKLIST_PATTERN.search(acceptance) is None:
        errors.append("인수 조건에는 체크리스트가 필요합니다")

    return ValidationResult(tuple(errors))


def _uses_legacy_contract(number: object, sections: Mapping[str, str]) -> bool:
    return (
        WORK_TYPE_SECTION not in sections
        and isinstance(number, int)
        and not isinstance(number, bool)
        and number <= LEGACY_CONTRACT_MAX_ISSUE_NUMBER
    )


def _missing_sections(
    sections: Mapping[str, str],
    names: tuple[str, ...],
) -> list[str]:
    return [
        f"필수 섹션이 없습니다: {name}"
        for name in names
        if not sections.get(name)
    ]


def _required_not_applicable_errors(name: str, content: str) -> list[str]:
    if name in NOT_APPLICABLE_FREE_SECTIONS:
        return []
    if name in NOT_APPLICABLE_WITH_REASON_SECTIONS:
        if has_not_applicable_reason(content):
            return []
        return [f"해당 없음에는 이유가 필요합니다: {name}"]
    return [f"필수 섹션은 해당 없음으로 둘 수 없습니다: {name}"]


def _work_type_errors(sections: Mapping[str, str]) -> list[str]:
    declared = sections.get(WORK_TYPE_SECTION)
    if not declared:
        return [
            f"필수 섹션이 없습니다: {WORK_TYPE_SECTION}",
            *_missing_sections(sections, REQUIRED_SECTIONS),
        ]
    work_type = parse_work_type(declared)
    if work_type is None:
        return [
            f"작업 유형은 {', '.join(WORK_TYPES)} 중 하나여야 합니다",
            *_missing_sections(sections, REQUIRED_SECTIONS),
        ]

    errors: list[str] = []
    for name, level in section_requirements(work_type).items():
        content = sections.get(name, "")
        if level == REQUIRED:
            if not content:
                errors.append(f"필수 섹션이 없습니다: {name}")
            elif is_not_applicable(content):
                errors.extend(_required_not_applicable_errors(name, content))
        elif level == CONDITIONAL:
            if not content:
                errors.append(f"조건부 섹션이 없습니다: {name}")
            elif is_not_applicable(content) and not has_not_applicable_reason(content):
                errors.append(f"해당 없음에는 이유가 필요합니다: {name}")
    return errors


def _label_names(labels: object) -> tuple[str, ...]:
    if not isinstance(labels, list):
        return ()
    return tuple(
        name
        for label in labels
        if isinstance(label, Mapping)
        and isinstance((name := label.get("name")), str)
    )
