import json
import os
import subprocess
import unittest
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
IMAGE = "registry.example/career-form@sha256:" + "a" * 64
SWITCH = "CAREER_FORM_ANALYSIS_FALLBACK_ENABLED"


class AnalysisFallbackDeploymentTest(unittest.TestCase):
    def render(self, profile, settings):
        environment = {key: value for key, value in os.environ.items() if key != SWITCH}
        environment.update({"BACKEND_IMAGE": IMAGE, "BACKEND_PORT": "18081",
            "SPRING_PROFILES_ACTIVE": profile, "SPRING_MONGODB_URI": "mongodb://synthetic.invalid/fallback",
            "OPENAI_API_KEY": "synthetic-openai-key", **settings})
        result = subprocess.run(("docker", "compose", "--project-name", "fallback-deployment-test", "--env-file", "/dev/null",
            "-f", str(ROOT / "compose.yaml"), "-f", str(ROOT / "infra/compose.deploy.yaml"), "config", "--format", "json"),
            cwd=ROOT, env=environment, text=True, capture_output=True, check=False)
        self.assertEqual(0, result.returncode, result.stderr)
        return json.loads(result.stdout)["services"]["backend"]["environment"]

    def test_missing_and_empty_switch_keep_the_fallback_disabled(self):
        for profile in ("dev", "staging", "prod"):
            for settings in ({}, {SWITCH: ""}):
                with self.subTest(profile=profile, empty=bool(settings)):
                    self.assertEqual("false", self.render(profile, settings).get(SWITCH))

    def test_switch_and_provider_key_reach_the_runtime(self):
        runtime = self.render("dev", {SWITCH: "true", "PERPLEXITY_API_KEY": "synthetic-perplexity-key"})
        self.assertEqual("true", runtime.get(SWITCH))
        self.assertEqual("synthetic-perplexity-key", runtime["PERPLEXITY_API_KEY"])

    def test_only_the_development_workflow_injects_the_switch(self):
        # 스테이징과 운영은 Perplexity 데이터 정책을 확인하기 전까지 폴백을 켤 길을 두지 않는다.
        workflow = yaml.load((ROOT / ".github/workflows/deploy-development.yml").read_text(), Loader=yaml.BaseLoader)
        self.assertEqual("${{ vars." + SWITCH + " }}", workflow["jobs"]["deploy"]["env"].get(SWITCH))
        for filename in ("deploy-staging.yml", "deploy-production.yml"):
            with self.subTest(filename=filename):
                self.assertNotIn(SWITCH, (ROOT / ".github/workflows" / filename).read_text())


if __name__ == "__main__":
    unittest.main()
