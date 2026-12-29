import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SCRIPTS = ROOT / "harness" / "scripts"


def write(root: Path, relative: str, content: str) -> None:
    path = root / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


class SkillMirrorCliTest(unittest.TestCase):
    def setUp(self) -> None:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        write(self.root, ".claude/skills/cf-sample/SKILL.md", "고친 본문\n")
        write(self.root, ".agents/skills/cf-sample/SKILL.md", "옛 본문\n")

    def run_script(self, name: str) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            (sys.executable, str(SCRIPTS / name), "--root", str(self.root)),
            capture_output=True,
            text=True,
            check=False,
        )

    def test_validate_reports_difference_and_how_to_fix_it(self) -> None:
        result = self.run_script("validate-skill-mirror.py")

        self.assertEqual(1, result.returncode)
        self.assertIn(
            "오류: 정본과 내용이 다른 파일입니다: cf-sample/SKILL.md", result.stderr
        )
        self.assertIn("harness/scripts/sync-skills.py", result.stderr)

    def test_sync_copies_then_validate_passes(self) -> None:
        synced = self.run_script("sync-skills.py")
        validated = self.run_script("validate-skill-mirror.py")

        self.assertEqual(0, synced.returncode, synced.stderr)
        self.assertIn("복사: cf-sample/SKILL.md", synced.stdout)
        self.assertEqual(0, validated.returncode, validated.stderr)
        self.assertEqual("", validated.stderr)

    def test_sync_keeps_file_only_in_mirror_and_fails(self) -> None:
        write(self.root, ".agents/skills/cf-removed/SKILL.md", "지워진 스킬\n")

        result = self.run_script("sync-skills.py")

        self.assertEqual(1, result.returncode)
        self.assertIn(
            "오류: 사본에만 있는 파일입니다: cf-removed/SKILL.md", result.stderr
        )
        self.assertTrue(
            (self.root / ".agents/skills/cf-removed/SKILL.md").is_file()
        )

    def test_sync_fails_without_source_folder(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            result = subprocess.run(
                (sys.executable, str(SCRIPTS / "sync-skills.py"), "--root", directory),
                capture_output=True,
                text=True,
                check=False,
            )

        self.assertEqual(1, result.returncode)
        self.assertIn("스킬 정본 폴더가 없습니다", result.stderr)


if __name__ == "__main__":
    unittest.main()
