#!/usr/bin/env python3
import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))

from harness.lib.cli import print_result
from harness.lib.result import ValidationResult
from harness.lib.skill_mirror import (
    SKILL_MIRROR,
    SKILL_SOURCE,
    difference_errors,
    sync_skill_mirror,
)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path, default=ROOT)
    root = parser.parse_args().root
    try:
        report = sync_skill_mirror(root / SKILL_SOURCE, root / SKILL_MIRROR)
    except (OSError, ValueError) as error:
        return print_result(ValidationResult((str(error),)))
    for path in report.copied:
        print(f"복사: {path}")
    return print_result(ValidationResult(difference_errors(report.remaining)))


if __name__ == "__main__":
    raise SystemExit(main())
