import json
import os
import re
import subprocess
import unittest
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
IMAGE = "registry.example/career-form@sha256:" + "a" * 64
SWITCH = "CAREER_FORM_ANALYSIS_FALLBACK_ENABLED"
# 코드를 고치지 않고 GitHub 변수로 되돌리거나 조정할 값. 값은 변수를 등록하지 않았을 때의 기본값이다.
TUNING = {
    "CAREER_FORM_JEV_TIMEOUT_MS": "2000",
    "CAREER_FORM_JEV_MAX_ATTEMPTS": "3",
    "CAREER_FORM_JEV_SLOW_CALL": "1500ms",
    "CAREER_FORM_CIRCUIT_MINIMUM_CALLS": "5",
    "CAREER_FORM_ANALYSIS_SECTION_DEADLINE": "7s",
    "CAREER_FORM_ANALYSIS_INTERACTION_DEADLINE": "7s",
    "CAREER_FORM_ANALYSIS_FIELDS_DEADLINE": "15s",
}


class AnalysisFallbackDeploymentTest(unittest.TestCase):
    def render(self, profile, settings):
        environment = {key: value for key, value in os.environ.items() if key != SWITCH and key not in TUNING}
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

    def test_missing_and_empty_tuning_values_keep_the_defaults(self):
        # 등록하지 않은 GitHub 변수는 빈 문자열로 넘어온다. 그대로 넣으면 숫자로 읽지 못해 서버가 뜨지 않는다.
        for profile in ("dev", "staging", "prod"):
            for settings in ({}, dict.fromkeys(TUNING, "")):
                with self.subTest(profile=profile, empty=bool(settings)):
                    runtime = self.render(profile, settings)
                    self.assertEqual(TUNING, {key: runtime.get(key) for key in TUNING})

    def test_tuning_values_reach_the_runtime(self):
        changed = {"CAREER_FORM_JEV_TIMEOUT_MS": "8000", "CAREER_FORM_JEV_MAX_ATTEMPTS": "2",
            "CAREER_FORM_JEV_SLOW_CALL": "3s", "CAREER_FORM_CIRCUIT_MINIMUM_CALLS": "10",
            "CAREER_FORM_ANALYSIS_SECTION_DEADLINE": "12s", "CAREER_FORM_ANALYSIS_INTERACTION_DEADLINE": "12s",
            "CAREER_FORM_ANALYSIS_FIELDS_DEADLINE": "30s"}
        runtime = self.render("prod", changed)
        self.assertEqual(changed, {key: runtime.get(key) for key in TUNING})

    def test_deployment_defaults_match_the_application_defaults(self):
        application = (ROOT / "backend/src/main/resources/application.yml").read_text()
        for key, default in TUNING.items():
            with self.subTest(key=key):
                self.assertEqual([default], re.findall(r"\$\{" + key + r":([^}]*)\}", application))

    def test_every_deploy_workflow_injects_the_tuning_values(self):
        for filename in ("deploy-development.yml", "deploy-staging.yml", "deploy-production.yml"):
            workflow = yaml.load((ROOT / ".github/workflows" / filename).read_text(), Loader=yaml.BaseLoader)
            for key in TUNING:
                with self.subTest(filename=filename, key=key):
                    self.assertEqual("${{ vars." + key + " }}", workflow["jobs"]["deploy"]["env"].get(key))


if __name__ == "__main__":
    unittest.main()
