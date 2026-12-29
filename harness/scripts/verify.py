#!/usr/bin/env python3
import argparse
import subprocess
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))

from harness.lib.python_runtime import select_python
from harness.lib.verification_base import VerificationBaseError, resolve_verification_base


PYTHON = str(select_python(ROOT))


def run(command: tuple[str, ...]) -> int:
    completed = subprocess.run(command, cwd=ROOT, check=False)
    return completed.returncode


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-ref")
    arguments = parser.parse_args()
    try:
        base_ref = resolve_verification_base(ROOT, explicit=arguments.base_ref)
    except VerificationBaseError as error:
        print(error, file=sys.stderr)
        return 2
    print(f"Wiki raw 검증 기준: {base_ref}", flush=True)
    commands = (
        (PYTHON, "-m", "compileall", "-q", "harness"),
        (
            PYTHON,
            "-m",
            "coverage",
            "run",
            "--branch",
            "--source=harness/lib",
            "-m",
            "unittest",
            "discover",
            "-s",
            "harness/tests",
            "-v",
        ),
        (PYTHON, "-m", "coverage", "report", "--fail-under=80"),
        (
            PYTHON,
            "-m",
            "unittest",
            "discover",
            "-s",
            "infra/tests",
            "-p",
            "test_*.py",
            "-v",
        ),
        (PYTHON, str(ROOT / "harness" / "scripts" / "validate-shell-syntax.py")),
        (PYTHON, str(ROOT / "harness" / "scripts" / "validate-skills.py")),
        (PYTHON, str(ROOT / "harness" / "scripts" / "validate-skill-mirror.py")),
        (
            PYTHON,
            str(ROOT / "harness" / "scripts" / "validate-llm-wiki.py"),
            "--base-ref",
            base_ref,
        ),
        (
            PYTHON,
            str(ROOT / "harness" / "scripts" / "validate-skill-routing-evals.py"),
        ),
        (PYTHON, str(ROOT / "harness" / "scripts" / "validate-execpolicy.py")),
        ("git", "diff", "--check"),
    )
    for command in commands:
        if run(command) != 0:
            return 1
    print("하네스 검증을 통과했습니다")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
