import os
from collections.abc import Iterator
from dataclasses import dataclass
from pathlib import Path

from harness.lib.result import ValidationResult


SKILL_SOURCE = Path(".claude") / "skills"
SKILL_MIRROR = Path(".agents") / "skills"
IGNORED_NAMES = frozenset((".DS_Store",))
SOURCE_LABEL = "정본"
MIRROR_LABEL = "사본"


@dataclass(frozen=True)
class TreeScan:
    files: tuple[str, ...] = ()
    symlinks: tuple[str, ...] = ()


@dataclass(frozen=True)
class MirrorDifference:
    missing: tuple[str, ...] = ()
    changed: tuple[str, ...] = ()
    extra: tuple[str, ...] = ()
    symlinks: tuple[str, ...] = ()

    @property
    def is_synced(self) -> bool:
        return not (self.missing or self.changed or self.extra or self.symlinks)


def compare_skill_trees(source: Path, mirror: Path) -> MirrorDifference:
    source_scan = _scan(source)
    mirror_scan = _scan(mirror)
    source_files = frozenset(source_scan.files)
    mirror_files = frozenset(mirror_scan.files)
    return MirrorDifference(
        missing=tuple(sorted(source_files - mirror_files)),
        changed=tuple(
            path
            for path in sorted(source_files & mirror_files)
            if (source / path).read_bytes() != (mirror / path).read_bytes()
        ),
        extra=tuple(sorted(mirror_files - source_files)),
        symlinks=(
            *(f"{SOURCE_LABEL}: {path}" for path in source_scan.symlinks),
            *(f"{MIRROR_LABEL}: {path}" for path in mirror_scan.symlinks),
        ),
    )


def validate_skill_mirror(source: Path, mirror: Path) -> ValidationResult:
    if not source.is_dir():
        return ValidationResult((f"스킬 정본 폴더가 없습니다: {source}",))
    return ValidationResult(_difference_errors(compare_skill_trees(source, mirror)))


def _difference_errors(difference: MirrorDifference) -> tuple[str, ...]:
    return (
        *(f"사본에 없는 파일입니다: {path}" for path in difference.missing),
        *(f"정본과 내용이 다른 파일입니다: {path}" for path in difference.changed),
        *(f"사본에만 있는 파일입니다: {path}" for path in difference.extra),
        *(
            f"스킬 폴더에 심볼릭 링크를 둘 수 없습니다: {path}"
            for path in difference.symlinks
        ),
    )


def _scan(root: Path) -> TreeScan:
    if not root.is_dir():
        return TreeScan()
    entries = tuple(sorted(_entries(root)))
    return TreeScan(
        files=tuple(path for path, is_symlink in entries if not is_symlink),
        symlinks=tuple(path for path, is_symlink in entries if is_symlink),
    )


def _entries(root: Path) -> Iterator[tuple[str, bool]]:
    # os.walk는 링크된 폴더를 따라가지 않으므로 폴더 링크는 여기서만 드러난다.
    for directory, folder_names, file_names in os.walk(root):
        base = Path(directory)
        for name in folder_names:
            if (base / name).is_symlink():
                yield (base / name).relative_to(root).as_posix(), True
        for name in file_names:
            if name not in IGNORED_NAMES:
                path = base / name
                yield path.relative_to(root).as_posix(), path.is_symlink()
