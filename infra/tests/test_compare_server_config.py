import contextlib
import http.client
import importlib.util
import io
import re
import shutil
import tarfile
import tempfile
import tomllib
import unittest
import urllib.error
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "infra/scripts/compare-server-config.py"
CONFIG = ROOT / "infra/server-config.toml"
GUIDE = ROOT / "infra/REBUILD.md"
COMMIT = "0123456789abcdef0123456789abcdef01234567"
ROLES = ("production", "development", "db", "monitoring")


def load_script():
    spec = importlib.util.spec_from_file_location("compare_server_config", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def archive(files: dict[str, str]) -> io.BytesIO:
    """GitHub처럼 맨 앞에 폴더 하나가 더 있는 압축 파일을 만든다."""
    buffer = io.BytesIO()
    with tarfile.open(fileobj=buffer, mode="w:gz") as bundle:
        for name, text in files.items():
            data = text.encode()
            member = tarfile.TarInfo(f"2026-career-form-{COMMIT}/{name}")
            member.size = len(data)
            bundle.addfile(member, io.BytesIO(data))
    buffer.seek(0)
    return buffer


class CompareTest(unittest.TestCase):
    CONFIG_TEXT = """
[[db.pairs]]
server = "/opt/app"
repo = "infra/app"
leave_out = ["*.md", "other/*"]

[[db.pairs]]
server = "/opt/tools"
files = { "run.py" = "infra/scripts/run.py" }

[[db.pairs]]
server = "/etc/systemd/system/run.timer"
repo = "infra/run.timer"
"""

    def setUp(self) -> None:
        self.script = load_script()
        self.root = Path(self.enterContext(tempfile.TemporaryDirectory(prefix="cf-558-compare-")))
        self.repo = {
            "infra/server-config.toml": self.CONFIG_TEXT,
            "infra/app/compose.yaml": "repo-compose",
            "infra/app/nested/rule.json": "rule",
            "infra/app/README.md": "guide",
            "infra/app/other/config": "not deployed here",
            "infra/scripts/run.py": "run",
            "infra/scripts/unrelated.py": "unrelated",
            "infra/run.timer": "timer",
            "backend/large.bin": "ignored",
        }
        for path, text in {
            "/opt/app/compose.yaml": "repo-compose",
            "/opt/app/nested/rule.json": "rule",
            "/opt/tools/run.py": "run",
            "/etc/systemd/system/run.timer": "timer",
            "/etc/systemd/system/unrelated.service": "unrelated",
        }.items():
            self.write(path, text)

    def write(self, path: str, text: str) -> None:
        target = self.root / path.lstrip("/")
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text)

    def run_script(self, *arguments: str, fetch=None) -> tuple[int, str]:
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            code = self.script.main(
                arguments or ("--role", "db", "--commit", COMMIT),
                fetch=fetch or (lambda commit: archive(self.repo)),
                root=self.root,
            )
        return code, output.getvalue()

    def test_same_files_return_zero(self) -> None:
        code, output = self.run_script()
        self.assertEqual(0, code, output)
        self.assertIn("차이 0개", output)

    def test_each_kind_of_difference_returns_one_with_the_file_name(self) -> None:
        cases = (
            ("다름", "/opt/app/compose.yaml", lambda: self.write("/opt/app/compose.yaml", "server-only-secret")),
            ("서버에만 있음", "/opt/app/compose.yaml.bak-1", lambda: self.write("/opt/app/compose.yaml.bak-1", "old")),
            ("서버에만 있음", "/opt/tools/extra.py", lambda: self.write("/opt/tools/extra.py", "extra")),
            ("서버에만 있음", "/opt/app/README.md", lambda: self.write("/opt/app/README.md", "guide")),
            ("저장소에만 있음", "/opt/app/nested/rule.json", lambda: (self.root / "opt/app/nested/rule.json").unlink()),
            ("저장소에만 있음", "/etc/systemd/system/run.timer",
             lambda: (self.root / "etc/systemd/system/run.timer").unlink()),
        )
        for kind, path, change in cases:
            with self.subTest(kind=kind, path=path):
                self.setUp()
                change()
                code, output = self.run_script()
                self.assertEqual(1, code, output)
                self.assertIn(f"{kind}: {path}\n", output)
                self.assertIn("차이 1개", output)

    def test_missing_server_folder_is_a_difference(self) -> None:
        shutil.rmtree(self.root / "opt/app")
        code, output = self.run_script()
        self.assertEqual(1, code)
        self.assertIn("저장소에만 있음: /opt/app/compose.yaml\n", output)

    def test_output_never_shows_file_contents(self) -> None:
        self.write("/opt/app/compose.yaml", "server-only-secret")
        _, output = self.run_script()
        self.assertNotIn("server-only-secret", output)
        self.assertNotIn("repo-compose", output)

    def test_allowed_difference_returns_zero_and_shows_the_reason(self) -> None:
        self.write("/opt/app/compose.yaml", "changed")
        self.repo["infra/server-config.toml"] += (
            '\n[[db.allow]]\npath = "/opt/app/compose.yaml"\nreason = "급히 늘린 메모리. Issue 999에서 옮긴다"\n'
        )
        code, output = self.run_script()
        self.assertEqual(0, code, output)
        self.assertIn("허용: 다름: /opt/app/compose.yaml (급히 늘린 메모리. Issue 999에서 옮긴다)", output)

    def test_allowing_one_file_does_not_hide_another(self) -> None:
        self.write("/opt/app/compose.yaml", "changed")
        self.write("/opt/app/extra", "extra")
        self.repo["infra/server-config.toml"] += (
            '\n[[db.allow]]\npath = "/opt/app/compose.yaml"\nreason = "이유"\n'
        )
        code, output = self.run_script()
        self.assertEqual(1, code)
        self.assertIn("서버에만 있음: /opt/app/extra\n", output)

    def test_allowance_without_a_difference_is_reported(self) -> None:
        self.repo["infra/server-config.toml"] += (
            '\n[[db.allow]]\npath = "/opt/app/compose.yaml"\nreason = "이유"\n'
        )
        code, output = self.run_script()
        self.assertEqual(0, code)
        self.assertIn("허용 목록에서 지울 수 있음: /opt/app/compose.yaml", output)

    def test_invalid_input_returns_two(self) -> None:
        def missing(commit):
            raise urllib.error.HTTPError("https://example.com", 404, "Not Found", {}, None)

        def offline(commit):
            raise urllib.error.URLError("no route")

        def interrupted(commit):
            raise http.client.IncompleteRead(b"")

        def truncated(commit):
            data = archive(self.repo).getvalue()
            return io.BytesIO(data[: len(data) // 2])

        valid = ("--role", "db", "--commit", COMMIT)
        cases = {
            "unknown role": (("--role", "staging", "--commit", COMMIT), None),
            "short commit": (("--role", "db", "--commit", "0123456"), None),
            "branch instead of commit": (("--role", "db", "--commit", "develop"), None),
            "missing commit option": (("--role", "db"), None),
            "missing commit": (valid, missing),
            "no network": (valid, offline),
            "connection lost while downloading": (valid, interrupted),
            "truncated archive": (valid, truncated),
        }
        for name, (arguments, fetch) in cases.items():
            with self.subTest(name=name):
                code, output = self.run_script(*arguments, fetch=fetch)
                self.assertEqual(2, code, output)

    def test_invalid_configuration_returns_two(self) -> None:
        cases = {
            "blank reason": '\n[[db.allow]]\npath = "/opt/app/compose.yaml"\nreason = "  "\n',
            "missing reason": '\n[[db.allow]]\npath = "/opt/app/compose.yaml"\n',
            "reason is not text": '\n[[db.allow]]\npath = "/opt/app/compose.yaml"\nreason = 1\n',
            "allow is not a list": '\n[db]\nallow = "all"\npairs = []\n',
            "repository path does not exist": '\n[[db.pairs]]\nserver = "/opt/none"\nrepo = "infra/none"\n',
        }
        for name, extra in cases.items():
            with self.subTest(name=name):
                self.repo["infra/server-config.toml"] = self.CONFIG_TEXT + extra
                code, output = self.run_script()
                self.assertEqual(2, code, output)

    def test_unreadable_server_folder_is_not_reported_as_missing(self) -> None:
        folder = self.root / "opt/app/nested"
        folder.chmod(0)
        self.addCleanup(folder.chmod, 0o700)
        code, output = self.run_script()
        self.assertEqual(2, code, output)
        self.assertIn("sudo", output)

    def test_broken_link_on_the_server_returns_two(self) -> None:
        (self.root / "opt/app/link").symlink_to(self.root / "missing")
        code, output = self.run_script()
        self.assertEqual(2, code, output)
        self.assertIn("/opt/app/link", output)

    def test_comparison_changes_nothing_on_the_server(self) -> None:
        before = {path: path.stat().st_mtime_ns for path in self.root.rglob("*")}
        self.run_script()
        self.assertEqual(before, {path: path.stat().st_mtime_ns for path in self.root.rglob("*")})


class ServerConfigTest(unittest.TestCase):
    def setUp(self) -> None:
        self.config = tomllib.loads(CONFIG.read_text(encoding="utf-8"))

    def repository_archive(self) -> io.BytesIO:
        return archive({
            str(path.relative_to(ROOT)): path.read_text(encoding="utf-8")
            for path in (ROOT / "infra").rglob("*")
            if path.is_file() and path.suffix != ".pyc"
        })

    def test_every_server_compares_the_agreed_locations(self) -> None:
        expected = {
            "production": {"/etc/nginx/conf.d", "/opt/career-form/monitoring-alloy"},
            "development": {"/etc/nginx/conf.d", "/opt/career-form/monitoring-alloy"},
            "db": {
                "/opt/career-form/mongodb", "/opt/career-form/mongodb-backup",
                "/opt/career-form/mongodb-observation", "/opt/career-form/monitoring-db",
                "/etc/systemd/system/host-state.service", "/etc/systemd/system/host-state.timer",
                "/etc/systemd/system/mongodb-backup.service", "/etc/systemd/system/mongodb-backup.timer",
            },
            "monitoring": {"/opt/career-form/monitoring"},
        }
        self.assertEqual(set(ROLES), set(self.config))
        for role, servers in expected.items():
            self.assertEqual(servers, {pair["server"] for pair in self.config[role]["pairs"]})

    def test_secret_certificate_and_environment_files_are_never_compared(self) -> None:
        self.assertNotRegex(CONFIG.read_text(encoding="utf-8"), r"secrets|letsencrypt|\.env\b|/etc/career-form")

    def test_a_server_built_from_the_repository_has_no_difference(self) -> None:
        script = load_script()
        for role in ROLES:
            with self.subTest(role=role), tempfile.TemporaryDirectory(prefix="cf-558-server-") as directory:
                repository = script.read_repository(self.repository_archive())
                expected = script.expected_files(self.config[role]["pairs"], repository)
                self.assertTrue(expected)
                for path, data in expected.items():
                    target = Path(directory) / path.lstrip("/")
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(data)
                output = io.StringIO()
                with contextlib.redirect_stdout(output):
                    code = script.main(("--role", role, "--commit", COMMIT),
                                       fetch=lambda commit: self.repository_archive(), root=Path(directory))
                self.assertEqual(0, code, output.getvalue())

    def test_monitoring_server_keeps_only_files_it_reads(self) -> None:
        script = load_script()
        repository = script.read_repository(self.repository_archive())
        names = set(script.expected_files(self.config["monitoring"]["pairs"], repository))
        self.assertIn("/opt/career-form/monitoring/compose.yaml", names)
        self.assertIn("/opt/career-form/monitoring/alloy/monitoring.alloy", names)
        self.assertEqual([], [name for name in names if name.endswith(".md") or "/mongodb/" in name])

    def test_rebuild_guide_ends_every_server_with_the_comparison(self) -> None:
        guide = GUIDE.read_text(encoding="utf-8")
        for role in ROLES:
            self.assertIn(f"--role {role}", guide)

    def test_rebuild_guide_copies_the_same_files_the_comparison_expects(self) -> None:
        guide = GUIDE.read_text(encoding="utf-8")
        for pair in self.config["monitoring"]["pairs"]:
            command = next(line for line in guide.splitlines() if "-C infra/monitoring" in line)
            excluded = {item.removeprefix("./") for item in re.findall(r"--exclude='([^']+)'", command)}
            self.assertEqual({item.removesuffix("/*") for item in pair["leave_out"]}, excluded)


if __name__ == "__main__":
    unittest.main()
