import json
import re
import unittest
from pathlib import Path

import yaml


MONITORING = Path(__file__).resolve().parents[1] / "monitoring"
GRAFANA = MONITORING / "grafana"
ALERTING = GRAFANA / "provisioning/alerting"
# 지난 지표와 이어지도록 개발 호스트의 논리 이름은 그대로 둔다.
HOST_NAMES = ("career-dev-staging", "cf-host-dev-staging-disk-full")


class MonitoringEnvironmentsTest(unittest.TestCase):
    def test_alert_rules_cover_only_the_existing_servers(self) -> None:
        rules = [
            rule
            for path in ALERTING.glob("rules*.json")
            for group in json.loads(path.read_text(encoding="utf-8"))["groups"]
            for rule in group["rules"]
        ]

        self.assertEqual(60, len(rules))
        self.assertLessEqual(
            {rule["labels"].get("env") for rule in rules}, {"dev", "prod", "monitoring", None}
        )

    def test_dashboards_offer_only_the_environments_they_can_show(self) -> None:
        for path in (
            GRAFANA / "dashboards/backend.json",
            GRAFANA / "dashboards/mongodb.json",
            GRAFANA / "loadtest-dashboards/backend.json",
            GRAFANA / "loadtest-dashboards/mongodb.json",
        ):
            with self.subTest(path=path.relative_to(GRAFANA)):
                variables = json.loads(path.read_text(encoding="utf-8"))["templating"]["list"]
                env = next(entry for entry in variables if entry["name"] == "env")
                # Load test data is labelled prod, so its dashboards need no other choice.
                expected = ["prod"] if path.parent.name == "loadtest-dashboards" else ["dev", "prod"]
                self.assertEqual(",".join(expected), env["query"])
                self.assertEqual(expected, [option["value"] for option in env["options"]])
                self.assertEqual(
                    [env["current"]["value"]],
                    [option["value"] for option in env["options"] if option["selected"]],
                )

    def test_quality_dashboard_reads_dev_and_prod_datasources(self) -> None:
        sources = json.loads(
            (GRAFANA / "provisioning/datasources/quality.yaml").read_text(encoding="utf-8")
        )["datasources"]
        variables = json.loads(
            (GRAFANA / "dashboards/autofill-quality.json").read_text(encoding="utf-8")
        )["templating"]["list"]
        environment = next(entry for entry in variables if entry["name"] == "environment")
        pattern = re.compile(environment["regex"].strip("/"))

        self.assertEqual(["quality-dev", "quality-prod"], [source["uid"] for source in sources])
        self.assertTrue(all(pattern.search(source["name"]) for source in sources))

    def test_database_collector_requires_the_two_environment_databases(self) -> None:
        compose = yaml.safe_load((MONITORING / "mongodb/compose.yaml").read_text(encoding="utf-8"))
        names = {
            key for key in compose["services"]["alloy-db"]["environment"]
            if key.endswith("_DATABASE")
        }
        used = set(re.findall(
            r'sys\.env\("(MONGODB_[A-Z]+_DATABASE)"\)',
            (MONITORING / "mongodb/config.alloy").read_text(encoding="utf-8"),
        ))

        self.assertEqual({"MONGODB_DEV_DATABASE", "MONGODB_PROD_DATABASE"}, names)
        self.assertEqual(names, used)

    def test_monitoring_settings_do_not_mention_the_removed_environment(self) -> None:
        for path in sorted(MONITORING.rglob("*")):
            if path.suffix not in {".json", ".yaml", ".alloy", ".conf"}:
                continue
            text = path.read_text(encoding="utf-8")
            for name in HOST_NAMES:
                text = text.replace(name, "")
            with self.subTest(path=path.relative_to(MONITORING)):
                self.assertNotRegex(text, r"(?i)staging|스테이징|-stg-")


if __name__ == "__main__":
    unittest.main()
