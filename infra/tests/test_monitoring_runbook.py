import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
README = ROOT / "infra/monitoring/README.md"


class MonitoringRunbookTest(unittest.TestCase):
    def test_pinned_image_replacement_procedure_is_documented(self) -> None:
        section = self._section("### 고정 이미지 교체")
        for required in (
            "pull`만으로는",
            "com.docker.compose.project.config_files",
            "com.docker.compose.project.environment_file",
            "run --rm --no-deps ingest nginx -t",
            "up -d --no-deps ingest",
            "docker exec career-form-monitoring-ingest-1 nginx -v",
        ):
            self.assertIn(required, section)

    def test_replacement_reuses_the_running_compose_file_set(self) -> None:
        section = self._section("### 고정 이미지 교체")
        compose_commands = [line for line in section.splitlines()
                            if line.startswith("sudo docker compose ")]
        self.assertTrue(compose_commands)
        for command in compose_commands:
            self.assertIn("$compose_files", command)

    def _section(self, heading: str) -> str:
        text = README.read_text(encoding="utf-8")
        marker = f"\n{heading}\n"
        start = text.find(marker)
        self.assertNotEqual(-1, start, f"{heading} 절이 없습니다")
        body = text[start + len(marker):]
        next_heading = re.search(r"\n#{2,3} ", body)
        return body if next_heading is None else body[:next_heading.start()]


if __name__ == "__main__":
    unittest.main()
