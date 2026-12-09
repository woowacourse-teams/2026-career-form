#!/usr/bin/env python3
import argparse
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))

from harness.lib.cli import print_result
from harness.lib.skill_mirror import SKILL_MIRROR, SKILL_SOURCE, validate_skill_mirror


FIX_HINT = (
    f"{SKILL_SOURCE.as_posix()}/에서 고친 뒤 harness/scripts/sync-skills.py로 "
    f"{SKILL_MIRROR.as_posix()}/에 반영합니다. 사본에만 있는 파일은 사람이 정리합니다."
)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", type=Path, default=ROOT)
    root = parser.parse_args().root
    code = print_result(
        validate_skill_mirror(root / SKILL_SOURCE, root / SKILL_MIRROR)
    )
    if code != 0:
        print(FIX_HINT, file=sys.stderr)
    return code


if __name__ == "__main__":
    raise SystemExit(main())
