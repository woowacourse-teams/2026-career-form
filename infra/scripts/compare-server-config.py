#!/usr/bin/env python3
"""서버의 설정 파일이 저장소의 지정한 커밋과 같은지 본다.

    sudo python3 compare-server-config.py --role <production|development|db|monitoring> --commit <커밋 40자리>

읽기만 한다. 파일 내용은 출력하지 않고 이름과 상태만 출력한다.
짝지을 파일과 허용하는 차이는 같은 커밋의 infra/server-config.toml에 있다.

종료 코드
    0  같다. 또는 남은 차이가 모두 허용 목록에 있다
    1  허용 목록에 없는 차이가 있다
    2  입력이나 설정이 잘못됐거나, 파일을 받거나 읽지 못해 비교하지 못했다
"""

import argparse
import fnmatch
import http.client
import os
import re
import sys
import tarfile
import tomllib
import urllib.error
import urllib.request
from collections.abc import Callable, Iterable, Sequence
from pathlib import Path
from typing import BinaryIO


ARCHIVE = "https://github.com/woowacourse-teams/2026-career-form/archive/{commit}.tar.gz"
CONFIG = "infra/server-config.toml"
ROLES = ("production", "development", "db", "monitoring")
COMMIT = re.compile(r"[0-9a-f]{40}")
TIMEOUT_SECONDS = 60


class CannotCompare(Exception):
    """비교를 끝내지 못한 이유."""


def fetch_archive(commit: str) -> BinaryIO:
    return urllib.request.urlopen(ARCHIVE.format(commit=commit), timeout=TIMEOUT_SECONDS)


def read_repository(stream: BinaryIO) -> dict[str, bytes]:
    """압축 파일에서 infra/ 아래 파일만 읽는다. 서버에 풀어 놓지 않는다."""
    files = {}
    with tarfile.open(fileobj=stream, mode="r|gz") as bundle:
        for member in bundle:
            name = member.name.partition("/")[2]
            if member.isfile() and name.startswith("infra/"):
                files[name] = bundle.extractfile(member).read()
    return files


def read_config(repository: dict[str, bytes], role: str) -> tuple[list[dict], dict[str, str]]:
    if CONFIG not in repository:
        raise CannotCompare(f"이 커밋에는 {CONFIG}이 없다")
    try:
        section = tomllib.loads(repository[CONFIG].decode())[role]
        allowed = {item["path"]: item.get("reason", "").strip() for item in section.get("allow", [])}
        pairs = section["pairs"]
    except (ValueError, KeyError, TypeError, AttributeError) as error:
        raise CannotCompare(f"{CONFIG}을 읽지 못했다: {error}") from error
    for path, reason in allowed.items():
        if not reason:
            raise CannotCompare(f"허용 목록에 이유가 없다: {path}")
    return pairs, allowed


def expected_files(pairs: Iterable[dict], repository: dict[str, bytes]) -> dict[str, bytes]:
    """서버에 있어야 하는 파일의 경로와 내용."""
    expected = {}
    for pair in pairs:
        found = dict(pair_files(pair, repository))
        if not found:
            raise CannotCompare(f"저장소에 없는 경로다: {pair.get('repo') or pair['files']}")
        expected.update(found)
    return expected


def pair_files(pair: dict, repository: dict[str, bytes]) -> Iterable[tuple[str, bytes]]:
    server = pair["server"]
    if "files" in pair:
        for name, source in pair["files"].items():
            if source not in repository:
                raise CannotCompare(f"저장소에 없는 경로다: {source}")
            yield f"{server}/{name}", repository[source]
        return
    source = pair["repo"]
    if source in repository:
        yield server, repository[source]
        return
    for path, data in repository.items():
        name = path.removeprefix(f"{source}/")
        if name != path and not any(fnmatch.fnmatch(name, rule) for rule in pair.get("leave_out", [])):
            yield f"{server}/{name}", data


def server_files(pairs: Iterable[dict], root: Path) -> dict[str, bytes]:
    """짝에 적힌 폴더의 모든 파일과, 하나씩 적힌 파일의 내용."""

    def stop(error: OSError) -> None:
        raise error

    files = {}
    for pair in pairs:
        location = root / pair["server"].lstrip("/")
        if location.is_dir():
            paths = [Path(folder) / name
                     for folder, _, names in os.walk(location, onerror=stop) for name in names]
        else:
            paths = [location] if location.exists() else []
        for path in paths:
            files[f"/{path.relative_to(root)}"] = path.read_bytes()
    return files


def differences(expected: dict[str, bytes], actual: dict[str, bytes]) -> dict[str, str]:
    found = {}
    for path in sorted(expected.keys() | actual.keys()):
        if path not in actual:
            found[path] = "저장소에만 있음"
        elif path not in expected:
            found[path] = "서버에만 있음"
        elif expected[path] != actual[path]:
            found[path] = "다름"
    return found


def report(found: dict[str, str], allowed: dict[str, str]) -> int:
    unexplained = {path: kind for path, kind in found.items() if path not in allowed}
    for path, kind in unexplained.items():
        print(f"{kind}: {path}")
    for path, reason in allowed.items():
        if path in found:
            print(f"허용: {found[path]}: {path} ({reason})")
        else:
            print(f"허용 목록에서 지울 수 있음: {path}")
    print(f"차이 {len(unexplained)}개, 허용한 차이 {len(found) - len(unexplained)}개")
    return 1 if unexplained else 0


def compare(role: str, commit: str, fetch: Callable[[str], BinaryIO], root: Path) -> int:
    if not COMMIT.fullmatch(commit):
        raise CannotCompare("커밋은 40자리로 적는다")
    try:
        with fetch(commit) as stream:
            repository = read_repository(stream)
    except urllib.error.HTTPError as error:
        raise CannotCompare(f"이 커밋의 파일을 받지 못했다(HTTP {error.code})") from error
    except (OSError, EOFError, http.client.HTTPException, tarfile.TarError) as error:
        raise CannotCompare(f"저장소 파일을 받지 못했다: {error}") from error
    pairs, allowed = read_config(repository, role)
    expected = expected_files(pairs, repository)
    try:
        actual = server_files(pairs, root)
    except PermissionError as error:
        raise CannotCompare(f"읽을 권한이 없다. sudo로 실행한다: {error.filename}") from error
    except OSError as error:
        raise CannotCompare(f"서버의 파일을 읽지 못했다: {error.filename}") from error
    return report(differences(expected, actual), allowed)


def main(
    arguments: Sequence[str] | None = None,
    fetch: Callable[[str], BinaryIO] = fetch_archive,
    root: Path = Path("/"),
) -> int:
    parser = argparse.ArgumentParser(description="서버의 설정 파일이 저장소의 지정한 커밋과 같은지 본다.")
    parser.add_argument("--role", required=True, choices=ROLES)
    parser.add_argument("--commit", required=True, help="비교할 커밋 40자리")
    try:
        options = parser.parse_args(arguments)
        return compare(options.role, options.commit, fetch, root)
    except CannotCompare as error:
        print(f"비교하지 못함: {error}", file=sys.stderr)
        return 2
    except SystemExit as error:
        return error.code if isinstance(error.code, int) else 2


if __name__ == "__main__":
    raise SystemExit(main())
