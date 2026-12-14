#!/usr/bin/env python3
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))

from harness.lib.cli import read_json
from harness.lib.contract_digest import DIGEST_SCOPES, contract_digest, design_digest


USAGE = "사용법: digest-issue-contract --scope design|contract <Issue JSON>"


def main() -> int:
    if len(sys.argv) != 4 or sys.argv[1] != "--scope" or sys.argv[2] not in DIGEST_SCOPES:
        print(USAGE, file=sys.stderr)
        return 2
    try:
        payload = read_json(sys.argv[3])
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    title = payload.get("title")
    body = payload.get("body")
    if not isinstance(title, str) or not isinstance(body, str):
        print("Issue JSON에는 문자열 title과 body가 필요합니다", file=sys.stderr)
        return 2
    if sys.argv[2] == "design":
        print(design_digest(body))
    else:
        print(contract_digest(title, body))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
