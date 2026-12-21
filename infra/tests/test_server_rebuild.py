import ipaddress
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
INFRA = ROOT / "infra"
GUIDE = INFRA / "REBUILD.md"
TEMPLATE = INFRA / "cloudformation/career-form-base.yaml"
NGINX = INFRA / "nginx"
NGINX_IMAGE = yaml.safe_load((INFRA / "monitoring/compose.yaml").read_text())["services"]["ingest"]["image"]
SERVERS = ("앱 서버", "DB 서버", "모니터링 서버")
ITEMS = ("사양", "디스크", "역할", "설치 스크립트", "비밀값 파일", "인증서", "러너", "확인 명령")
NOT_NEEDED = "필요 없다. 이유: "


def sections(text: str, level: int) -> dict[str, str]:
    marker = "#" * level
    parts = re.split(rf"(?m)^{marker} (.+)$", text)
    return {title.strip(): body for title, body in zip(parts[1::2], parts[2::2])}


class ServerRebuildGuideTest(unittest.TestCase):
    def setUp(self) -> None:
        self.guide = GUIDE.read_text(encoding="utf-8")

    def test_every_server_lists_the_eight_items_in_order(self) -> None:
        servers = sections(self.guide, 2)
        for server in SERVERS:
            with self.subTest(server=server):
                items = sections(servers[server], 3)
                self.assertEqual(
                    [f"{number}. {item}" for number, item in enumerate(ITEMS, start=1)],
                    list(items)[: len(ITEMS)],
                )
                self.assertTrue(all(body.strip() for body in items.values()))

    def test_items_a_server_does_not_need_say_why(self) -> None:
        servers = sections(self.guide, 2)
        for server in ("DB 서버", "모니터링 서버"):
            for item in ("6. 인증서", "7. 러너"):
                with self.subTest(server=server, item=item):
                    body = sections(servers[server], 3)[item].strip()
                    self.assertTrue(body.startswith(NOT_NEEDED), body[:40])
                    self.assertGreater(len(body.removeprefix(NOT_NEEDED)), 10)

    def test_files_named_in_the_guide_exist(self) -> None:
        paths = set(re.findall(r"infra/[A-Za-z0-9_./-]+\.[a-z]+", self.guide))
        self.assertTrue(paths)
        for path in sorted(paths):
            with self.subTest(path=path):
                self.assertTrue((ROOT / path).is_file())

    def test_guide_and_collector_allowlist_use_the_same_addresses(self) -> None:
        allowed = re.findall(r"(?m)^allow ([0-9.]+);$", (INFRA / "monitoring/ingest-allow.conf").read_text())
        for address in allowed:
            self.assertIn(address, self.guide)

    def test_rebuild_files_hold_no_account_number_or_public_address(self) -> None:
        for path in (GUIDE, INFRA / "mongodb/BACKUP.md", TEMPLATE, *sorted(NGINX.rglob("*.conf"))):
            text = path.read_text(encoding="utf-8")
            with self.subTest(path=path.relative_to(ROOT)):
                self.assertNotRegex(text, r"(?<!\d)\d{12}(?!\d)")
                addresses = re.findall(r"(?<![\d.])\d{1,3}(?:\.\d{1,3}){3}(?![\d.])", text)
                self.assertEqual([], [a for a in addresses if ipaddress.ip_address(a).is_global])


class NginxConfigurationTest(unittest.TestCase):
    def test_servers_start_before_the_certificate_exists(self) -> None:
        for role in ("production", "development"):
            with self.subTest(role=role), tempfile.TemporaryDirectory(prefix="cf-558-nginx-") as directory:
                for source in sorted((NGINX / role).glob("*.conf")):
                    kept = [line for line in source.read_text(encoding="utf-8").splitlines(keepends=True)
                            if "# managed by Certbot" not in line]
                    (Path(directory) / source.name).write_text("".join(kept), encoding="utf-8")
                checked = subprocess.run(
                    ("docker", "run", "--rm", "-v", f"{directory}:/etc/nginx/conf.d:ro",
                     "--entrypoint", "nginx", NGINX_IMAGE, "-t"),
                    capture_output=True, text=True, check=False, timeout=60,
                )
                self.assertEqual(0, checked.returncode, checked.stderr)

    def test_production_serves_only_the_backend_paths_the_team_uses(self) -> None:
        text = (NGINX / "production/career-form-default.conf").read_text(encoding="utf-8")
        self.assertEqual({"/api/", "/quality/", "/notifications/", "/"},
                         set(re.findall(r"location (\S+) \{", text)))
        self.assertEqual({"http://127.0.0.1:18080"}, set(re.findall(r"proxy_pass (\S+);", text)))

    def test_certificates_are_issued_for_the_two_public_names(self) -> None:
        names = {
            name
            for path in NGINX.rglob("*.conf")
            for name in re.findall(r"/etc/letsencrypt/live/([^/]+)/", path.read_text(encoding="utf-8"))
        }
        self.assertEqual({"career-form.duckdns.org", "career-form-dev.duckdns.org"}, names)


if __name__ == "__main__":
    unittest.main()
