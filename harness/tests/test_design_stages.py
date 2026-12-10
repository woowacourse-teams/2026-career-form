import unittest
from pathlib import Path

from harness.lib.design_stages import (
    BASE_SECTIONS,
    CONDITIONAL,
    REQUIRED,
    SKIPPED,
    STAGES,
    WORK_TYPES,
    confirmation_count,
    design_scope_sections,
    NOT_APPLICABLE_FREE_SECTIONS,
    NOT_APPLICABLE_WITH_REASON_SECTIONS,
    has_not_applicable_reason,
    is_not_applicable,
    parse_work_type,
    requirement_level,
    section_requirements,
)
from harness.lib.markdown_sections import extract_sections


ROOT = Path(__file__).resolve().parents[2]
POLICY = ROOT / "harness" / "policies" / "design-stages.md"
STAGE_NAMES = tuple(stage.name for stage in STAGES)


def _table_rows(section: str) -> list[list[str]]:
    rows = [
        [cell.strip() for cell in line.strip().strip("|").split("|")]
        for line in section.splitlines()
        if line.strip().startswith("|")
    ]
    return [row for row in rows if not set("".join(row)) <= set("-: ")]


def _first_table(section: str) -> tuple[list[str], list[list[str]]]:
    lines: list[str] = []
    for line in section.splitlines():
        if line.strip().startswith("|"):
            lines.append(line)
        elif lines:
            break
    rows = _table_rows("\n".join(lines))
    return rows[0], rows[1:]


class DesignStageTableTest(unittest.TestCase):
    def test_lists_five_work_types_and_eight_stages(self) -> None:
        self.assertEqual(
            WORK_TYPES,
            ("서버·데이터", "제품 기능", "하네스·워크플로", "버그 수정", "문서·조사"),
        )
        self.assertEqual(
            STAGE_NAMES,
            (
                "1 요구사항",
                "2 Core Entities",
                "3 API",
                "4 HLD",
                "5 Deep Dive",
                "6 설계 평가",
                "LLD",
                "7 배포 전 정할 것",
            ),
        )

    def test_server_work_requires_every_stage(self) -> None:
        for stage in STAGE_NAMES:
            self.assertEqual(requirement_level("서버·데이터", stage), REQUIRED)

    def test_levels_follow_the_work_type(self) -> None:
        expected = {
            ("제품 기능", "2 Core Entities"): CONDITIONAL,
            ("제품 기능", "5 Deep Dive"): CONDITIONAL,
            ("하네스·워크플로", "2 Core Entities"): SKIPPED,
            ("하네스·워크플로", "3 API"): CONDITIONAL,
            ("버그 수정", "3 API"): SKIPPED,
            ("버그 수정", "4 HLD"): CONDITIONAL,
            ("버그 수정", "6 설계 평가"): REQUIRED,
            ("문서·조사", "1 요구사항"): REQUIRED,
            ("문서·조사", "6 설계 평가"): SKIPPED,
            ("문서·조사", "LLD"): CONDITIONAL,
            ("문서·조사", "7 배포 전 정할 것"): SKIPPED,
        }

        for (work_type, stage), level in expected.items():
            self.assertEqual(requirement_level(work_type, stage), level, (work_type, stage))

    def test_rejects_unknown_work_type_or_stage(self) -> None:
        with self.assertRaises(ValueError):
            requirement_level("모바일", "1 요구사항")
        with self.assertRaises(ValueError):
            requirement_level("서버·데이터", "8 운영")
        with self.assertRaises(ValueError):
            confirmation_count("모바일")

    def test_confirmation_count_follows_the_work_type(self) -> None:
        self.assertEqual(
            {work_type: confirmation_count(work_type) for work_type in WORK_TYPES},
            {
                "서버·데이터": 2,
                "제품 기능": 2,
                "하네스·워크플로": 2,
                "버그 수정": 1,
                "문서·조사": 1,
            },
        )

    def test_base_sections_stay_required_for_every_work_type(self) -> None:
        for work_type in WORK_TYPES:
            requirements = section_requirements(work_type)
            for name in BASE_SECTIONS:
                self.assertEqual(requirements[name], REQUIRED, (work_type, name))

    def test_section_requirements_follow_the_stage_level(self) -> None:
        harness = section_requirements("하네스·워크플로")
        self.assertEqual(harness["비기능 요구사항"], REQUIRED)
        self.assertEqual(harness["API"], CONDITIONAL)
        self.assertEqual(harness["Deep Dive"], CONDITIONAL)
        self.assertEqual(harness["HLD"], REQUIRED)
        self.assertEqual(harness["배포 전 정할 것"], REQUIRED)
        self.assertNotIn("Core Entities", harness)

        document = section_requirements("문서·조사")
        self.assertEqual(document["LLD"], CONDITIONAL)
        self.assertEqual(document["위험 작업"], REQUIRED)
        self.assertEqual(document["자동 검증"], REQUIRED)
        for name in ("Core Entities", "API", "HLD", "Deep Dive", "설계 평가", "배포 전 정할 것"):
            self.assertNotIn(name, document)

    def test_design_scope_covers_work_type_and_stages_one_to_six(self) -> None:
        scope = design_scope_sections()

        self.assertEqual(scope[0], "작업 유형")
        for name in ("배경", "인수 조건", "비기능 요구사항", "Core Entities", "API", "HLD", "Deep Dive", "설계 평가", "위험 작업"):
            self.assertIn(name, scope)
        for name in ("LLD", "자동 검증", "수동 검증", "배포 전 정할 것"):
            self.assertNotIn(name, scope)


class WorkTypeTextTest(unittest.TestCase):
    def test_parses_work_type_from_section_text(self) -> None:
        self.assertEqual(parse_work_type("하네스·워크플로"), "하네스·워크플로")
        self.assertEqual(parse_work_type("\n  버그 수정  \n\n분류 근거: 기존 동작 복구"), "버그 수정")
        self.assertEqual(parse_work_type("- 제품 기능"), "제품 기능")

    def test_returns_none_for_unknown_or_empty_work_type(self) -> None:
        self.assertIsNone(parse_work_type(""))
        self.assertIsNone(parse_work_type("모바일"))
        self.assertIsNone(parse_work_type("서버·데이터 또는 제품 기능"))

    def test_detects_not_applicable_marker(self) -> None:
        self.assertTrue(is_not_applicable("해당 없음. 명령 인자가 바뀌지 않는다"))
        self.assertTrue(is_not_applicable("- `해당 없음`: 대안이 하나다"))
        self.assertTrue(is_not_applicable("해당 없음"))
        self.assertTrue(is_not_applicable("**해당 없음**: 대안이 하나다"))
        self.assertFalse(is_not_applicable("- 성능: 해당 없음. 문서만 바꾼다"))
        self.assertFalse(is_not_applicable("요청과 응답을 바꾼다"))

    def test_emphasis_alone_is_not_a_reason(self) -> None:
        self.assertFalse(has_not_applicable_reason("**해당 없음**"))
        self.assertFalse(has_not_applicable_reason("- _해당 없음_."))
        self.assertTrue(has_not_applicable_reason("**해당 없음**: 대안이 하나다"))

    def test_policy_lists_sections_that_may_be_not_applicable(self) -> None:
        policy = (
            ROOT / "harness" / "policies" / "design-stages.md"
        ).read_text(encoding="utf-8")

        self.assertEqual(("비기능 요구사항",), NOT_APPLICABLE_WITH_REASON_SECTIONS)
        self.assertEqual(("수동 검증", "위험 작업"), NOT_APPLICABLE_FREE_SECTIONS)
        for name in (*NOT_APPLICABLE_WITH_REASON_SECTIONS, *NOT_APPLICABLE_FREE_SECTIONS):
            self.assertIn(f"`{name}`", policy[policy.index("해당 없음 예외") :])

    def test_not_applicable_needs_a_reason(self) -> None:
        self.assertTrue(has_not_applicable_reason("해당 없음. 명령 인자가 바뀌지 않는다"))
        self.assertTrue(has_not_applicable_reason("`해당 없음`\n\n저장 구조가 그대로다"))
        self.assertFalse(has_not_applicable_reason("해당 없음"))
        self.assertFalse(has_not_applicable_reason("- `해당 없음`."))


class DesignStagePolicyTest(unittest.TestCase):
    def setUp(self) -> None:
        self.sections = extract_sections(POLICY.read_text(encoding="utf-8"))

    def test_policy_has_the_contract_sections(self) -> None:
        for name in (
            "작업 유형과 확정 횟수",
            "작업 유형별 단계",
            "조건부 기준",
            "단계별 필수 정보",
            "검토 질문",
            "사람 대기 지점",
        ):
            self.assertIn(name, self.sections)
            self.assertTrue(self.sections[name], name)

    def test_work_type_table_matches_code(self) -> None:
        header, rows = _first_table(self.sections["작업 유형과 확정 횟수"])

        self.assertEqual(header[0], "작업 유형")
        self.assertEqual(header[-1], "확정")
        self.assertEqual(tuple(row[0] for row in rows), WORK_TYPES)
        words = {1: "한 번", 2: "두 번"}
        for row in rows:
            self.assertEqual(row[-1], words[confirmation_count(row[0])], row[0])

    def test_stage_table_matches_code(self) -> None:
        header, rows = _first_table(self.sections["작업 유형별 단계"])

        self.assertEqual(tuple(header[1:]), WORK_TYPES)
        self.assertEqual(tuple(row[0] for row in rows), STAGE_NAMES)
        for row in rows:
            for work_type, level in zip(header[1:], row[1:], strict=True):
                self.assertEqual(level, requirement_level(work_type, row[0]), (work_type, row[0]))

    def test_stage_section_table_matches_code(self) -> None:
        header, rows = _first_table(self.sections["단계별 필수 정보"])

        self.assertEqual(header[:2], ["단계", "본문 섹션"])
        documented = {
            row[0]: tuple(name.strip().strip("`") for name in row[1].split(","))
            for row in rows
        }
        self.assertEqual(documented, {stage.name: stage.sections for stage in STAGES})

    def test_every_stage_has_review_questions(self) -> None:
        header, rows = _first_table(self.sections["검토 질문"])

        self.assertEqual(header, ["단계", "검토 질문", "근거"])
        asked = {row[0] for row in rows}
        self.assertEqual(asked, set(STAGE_NAMES))
        for row in rows:
            self.assertTrue(row[1].endswith("?") or "?" in row[1], row[1])
            self.assertTrue(row[2], row[1])


if __name__ == "__main__":
    unittest.main()
