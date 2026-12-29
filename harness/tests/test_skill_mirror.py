import tempfile
import unittest
from pathlib import Path

from harness.lib.skill_mirror import (
    SKILL_MIRROR,
    SKILL_SOURCE,
    compare_skill_trees,
    sync_skill_mirror,
    validate_skill_mirror,
)


def write(root: Path, relative: str, content: str) -> None:
    path = root / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


class SkillMirrorCompareTest(unittest.TestCase):
    def setUp(self) -> None:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        root = Path(directory.name)
        self.source = root / "source"
        self.mirror = root / "mirror"
        for tree in (self.source, self.mirror):
            write(tree, "cf-sample/SKILL.md", "본문\n")
            write(tree, "cf-sample/agents/openai.yaml", "name: sample\n")

    def test_paths_point_to_claude_source_and_agents_mirror(self) -> None:
        self.assertEqual(".claude/skills", SKILL_SOURCE.as_posix())
        self.assertEqual(".agents/skills", SKILL_MIRROR.as_posix())

    def test_accepts_identical_trees(self) -> None:
        difference = compare_skill_trees(self.source, self.mirror)

        self.assertTrue(difference.is_synced)
        self.assertTrue(validate_skill_mirror(self.source, self.mirror).is_valid)

    def test_reports_file_missing_from_mirror(self) -> None:
        write(self.source, "cf-new/SKILL.md", "새 스킬\n")

        difference = compare_skill_trees(self.source, self.mirror)
        result = validate_skill_mirror(self.source, self.mirror)

        self.assertEqual(("cf-new/SKILL.md",), difference.missing)
        self.assertIn("사본에 없는 파일입니다: cf-new/SKILL.md", result.errors)

    def test_reports_file_with_different_content(self) -> None:
        write(self.source, "cf-sample/SKILL.md", "고친 본문\n")

        difference = compare_skill_trees(self.source, self.mirror)
        result = validate_skill_mirror(self.source, self.mirror)

        self.assertEqual(("cf-sample/SKILL.md",), difference.changed)
        self.assertIn(
            "정본과 내용이 다른 파일입니다: cf-sample/SKILL.md", result.errors
        )

    def test_reports_file_only_in_mirror(self) -> None:
        write(self.mirror, "cf-sample/evals/evals.json", "{}\n")

        difference = compare_skill_trees(self.source, self.mirror)
        result = validate_skill_mirror(self.source, self.mirror)

        self.assertEqual(("cf-sample/evals/evals.json",), difference.extra)
        self.assertIn(
            "사본에만 있는 파일입니다: cf-sample/evals/evals.json", result.errors
        )

    def test_reports_symlinked_file_and_folder_in_either_tree(self) -> None:
        (self.source / "cf-linked").symlink_to(
            self.source / "cf-sample", target_is_directory=True
        )
        (self.mirror / "cf-sample" / "LINK.md").symlink_to(
            self.mirror / "cf-sample" / "SKILL.md"
        )

        difference = compare_skill_trees(self.source, self.mirror)
        result = validate_skill_mirror(self.source, self.mirror)

        self.assertEqual(
            ("정본: cf-linked", "사본: cf-sample/LINK.md"), difference.symlinks
        )
        self.assertFalse(difference.is_synced)
        self.assertIn(
            "스킬 폴더에 심볼릭 링크를 둘 수 없습니다: 정본: cf-linked",
            result.errors,
        )
        self.assertIn(
            "스킬 폴더에 심볼릭 링크를 둘 수 없습니다: 사본: cf-sample/LINK.md",
            result.errors,
        )

    def test_ignores_desktop_metadata_files(self) -> None:
        write(self.source, ".DS_Store", "정본 메타데이터")
        write(self.mirror, "cf-sample/.DS_Store", "사본 메타데이터")

        self.assertTrue(compare_skill_trees(self.source, self.mirror).is_synced)

    def test_reports_every_source_file_when_mirror_folder_is_absent(self) -> None:
        absent = self.mirror.parent / "absent"

        difference = compare_skill_trees(self.source, absent)

        self.assertEqual(
            ("cf-sample/SKILL.md", "cf-sample/agents/openai.yaml"),
            difference.missing,
        )

    def test_rejects_absent_source_folder(self) -> None:
        absent = self.source.parent / "absent"

        result = validate_skill_mirror(absent, self.mirror)

        self.assertEqual((f"스킬 정본 폴더가 없습니다: {absent}",), result.errors)


class SkillMirrorSyncTest(unittest.TestCase):
    def setUp(self) -> None:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.source = self.root / "source"
        self.mirror = self.root / "mirror"
        write(self.source, "cf-sample/SKILL.md", "고친 본문\n")
        write(self.source, "cf-sample/agents/openai.yaml", "name: sample\n")
        write(self.mirror, "cf-sample/SKILL.md", "옛 본문\n")

    def test_copies_missing_and_changed_files(self) -> None:
        report = sync_skill_mirror(self.source, self.mirror)

        self.assertEqual(
            ("cf-sample/SKILL.md", "cf-sample/agents/openai.yaml"), report.copied
        )
        self.assertTrue(report.remaining.is_synced)
        self.assertEqual(
            "고친 본문\n",
            (self.mirror / "cf-sample/SKILL.md").read_text(encoding="utf-8"),
        )

    def test_second_run_copies_nothing(self) -> None:
        sync_skill_mirror(self.source, self.mirror)

        report = sync_skill_mirror(self.source, self.mirror)

        self.assertEqual((), report.copied)
        self.assertTrue(report.remaining.is_synced)

    def test_creates_absent_mirror_folder(self) -> None:
        absent = self.root / "absent" / "skills"

        report = sync_skill_mirror(self.source, absent)

        self.assertTrue(report.remaining.is_synced)
        self.assertTrue((absent / "cf-sample/SKILL.md").is_file())

    def test_keeps_and_reports_file_only_in_mirror(self) -> None:
        write(self.mirror, "cf-removed/SKILL.md", "지워진 스킬\n")

        report = sync_skill_mirror(self.source, self.mirror)

        self.assertTrue((self.mirror / "cf-removed/SKILL.md").is_file())
        self.assertEqual(("cf-removed/SKILL.md",), report.remaining.extra)
        self.assertFalse(report.remaining.is_synced)

    def test_does_not_write_through_symlinked_file(self) -> None:
        outside = self.root / "outside.md"
        outside.write_text("바깥 파일\n", encoding="utf-8")
        linked = self.mirror / "cf-sample/SKILL.md"
        linked.unlink()
        linked.symlink_to(outside)

        report = sync_skill_mirror(self.source, self.mirror)

        self.assertEqual("바깥 파일\n", outside.read_text(encoding="utf-8"))
        self.assertNotIn("cf-sample/SKILL.md", report.copied)
        self.assertEqual(("사본: cf-sample/SKILL.md",), report.remaining.symlinks)

    def test_does_not_write_through_symlinked_folder(self) -> None:
        outside = self.root / "outside"
        outside.mkdir()
        write(self.source, "cf-linked/SKILL.md", "새 스킬\n")
        (self.mirror / "cf-linked").symlink_to(outside, target_is_directory=True)

        report = sync_skill_mirror(self.source, self.mirror)

        self.assertEqual((), tuple(outside.iterdir()))
        self.assertNotIn("cf-linked/SKILL.md", report.copied)
        self.assertEqual(("사본: cf-linked",), report.remaining.symlinks)

    def test_fails_without_writing_into_folder_that_replaces_a_file(self) -> None:
        blocked = self.mirror / "cf-sample/agents/openai.yaml"
        blocked.mkdir(parents=True)

        with self.assertRaises(OSError):
            sync_skill_mirror(self.source, self.mirror)

        self.assertEqual((), tuple(blocked.iterdir()))

    def test_rejects_absent_source_folder(self) -> None:
        absent = self.root / "absent"

        with self.assertRaisesRegex(ValueError, "스킬 정본 폴더가 없습니다"):
            sync_skill_mirror(absent, self.mirror)

        self.assertEqual(
            "옛 본문\n",
            (self.mirror / "cf-sample/SKILL.md").read_text(encoding="utf-8"),
        )


class RepositorySkillMirrorTest(unittest.TestCase):
    def test_agents_mirror_matches_claude_source(self) -> None:
        root = Path(__file__).resolve().parents[2]

        result = validate_skill_mirror(root / SKILL_SOURCE, root / SKILL_MIRROR)

        self.assertTrue(result.is_valid, result.errors)


if __name__ == "__main__":
    unittest.main()
