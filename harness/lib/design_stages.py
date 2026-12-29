from dataclasses import dataclass


REQUIRED = "필수"
CONDITIONAL = "조건부"
SKIPPED = "생략"
NOT_APPLICABLE = "해당 없음"
WORK_TYPE_SECTION = "작업 유형"

# 이 번호 이하이고 `작업 유형`이 없는 Issue와 그 PR은 기존 계약으로 검사한다.
LEGACY_CONTRACT_MAX_ISSUE_NUMBER = 545

WORK_TYPES = ("서버·데이터", "제품 기능", "하네스·워크플로", "버그 수정", "문서·조사")

# 유형과 관계없이 항상 내용이 있어야 하는 기존 계약 섹션이다.
BASE_SECTIONS = (
    "배경",
    "목표",
    "포함 범위",
    "제외 범위",
    "인수 조건",
    "자동 검증",
    "수동 검증",
    "위험 작업",
)


@dataclass(frozen=True)
class Stage:
    name: str
    sections: tuple[str, ...]
    in_design: bool


STAGES = (
    Stage(
        "1 요구사항",
        ("배경", "목표", "포함 범위", "제외 범위", "인수 조건", "비기능 요구사항"),
        True,
    ),
    Stage("2 Core Entities", ("Core Entities",), True),
    Stage("3 API", ("API",), True),
    Stage("4 HLD", ("HLD",), True),
    Stage("5 Deep Dive", ("Deep Dive",), True),
    Stage("6 설계 평가", ("설계 평가", "위험 작업"), True),
    Stage("LLD", ("LLD", "자동 검증", "수동 검증"), False),
    Stage("7 배포 전 정할 것", ("배포 전 정할 것",), False),
)

_LEVELS_BY_STAGE = {
    "1 요구사항": (REQUIRED, REQUIRED, REQUIRED, REQUIRED, REQUIRED),
    "2 Core Entities": (REQUIRED, CONDITIONAL, SKIPPED, SKIPPED, SKIPPED),
    "3 API": (REQUIRED, REQUIRED, CONDITIONAL, SKIPPED, SKIPPED),
    "4 HLD": (REQUIRED, REQUIRED, REQUIRED, CONDITIONAL, SKIPPED),
    "5 Deep Dive": (REQUIRED, CONDITIONAL, CONDITIONAL, SKIPPED, SKIPPED),
    "6 설계 평가": (REQUIRED, REQUIRED, REQUIRED, REQUIRED, SKIPPED),
    "LLD": (REQUIRED, REQUIRED, REQUIRED, REQUIRED, CONDITIONAL),
    "7 배포 전 정할 것": (REQUIRED, REQUIRED, REQUIRED, REQUIRED, SKIPPED),
}

_CONFIRMATIONS = {
    "서버·데이터": 2,
    "제품 기능": 2,
    "하네스·워크플로": 2,
    "버그 수정": 1,
    "문서·조사": 1,
}

# 필수 섹션 가운데 `해당 없음`으로 시작할 수 있는 섹션이다.
NOT_APPLICABLE_WITH_REASON_SECTIONS = ("비기능 요구사항",)
NOT_APPLICABLE_FREE_SECTIONS = ("수동 검증", "위험 작업")
_LIST_MARKERS = "-*•"
_EMPHASIS = "`*_"
_REASON_PADDING = " \t\r\n`*_.,:;-–—"


def requirement_level(work_type: str, stage_name: str) -> str:
    index = _work_type_index(work_type)
    levels = _LEVELS_BY_STAGE.get(stage_name)
    if levels is None:
        raise ValueError(f"알 수 없는 단계입니다: {stage_name}")
    return levels[index]


def confirmation_count(work_type: str) -> int:
    _work_type_index(work_type)
    return _CONFIRMATIONS[work_type]


def section_requirements(work_type: str) -> dict[str, str]:
    """본문 섹션 이름을 요구 수준에 대응시킨다. 생략 섹션은 넣지 않는다."""
    requirements = {name: REQUIRED for name in BASE_SECTIONS}
    for stage in STAGES:
        level = requirement_level(work_type, stage.name)
        for name in stage.sections:
            if name in BASE_SECTIONS or level == SKIPPED:
                continue
            requirements = {**requirements, name: level}
    return requirements


def design_scope_sections() -> tuple[str, ...]:
    """PRD·HLD 확정이 승인하는 섹션이다. 작업 유형과 1~6단계를 담는다."""
    names = [WORK_TYPE_SECTION]
    for stage in STAGES:
        if stage.in_design:
            names.extend(name for name in stage.sections if name not in names)
    return tuple(names)


def parse_work_type(text: str) -> str | None:
    first_line = _first_line(text)
    return first_line if first_line in WORK_TYPES else None


def is_not_applicable(text: str) -> bool:
    return _first_line(text).startswith(NOT_APPLICABLE)


def has_not_applicable_reason(text: str) -> bool:
    if not is_not_applicable(text):
        return False
    stripped = text.strip().lstrip(_LIST_MARKERS + _EMPHASIS + " ")
    return bool(stripped[len(NOT_APPLICABLE) :].strip(_REASON_PADDING))


def _first_line(text: str) -> str:
    for line in text.splitlines():
        candidate = line.strip().lstrip(_LIST_MARKERS).strip().strip(_EMPHASIS).strip()
        if candidate:
            return candidate
    return ""


def _work_type_index(work_type: str) -> int:
    if work_type not in WORK_TYPES:
        raise ValueError(f"알 수 없는 작업 유형입니다: {work_type}")
    return WORK_TYPES.index(work_type)
