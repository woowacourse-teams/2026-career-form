import hashlib

from harness.lib.design_stages import design_scope_sections
from harness.lib.markdown_sections import extract_sections


DIGEST_SCOPES = ("design", "contract")


def contract_digest(title: str, body: str) -> str:
    """LLD 확정이 승인하는 제목과 본문 전체의 digest다."""
    return _sha256(f"{title}\n{body}")


def design_digest(body: str) -> str:
    """PRD·HLD 확정이 승인하는 작업 유형과 1~6단계 섹션의 digest다."""
    sections = extract_sections(body)
    blocks = [
        f"## {name}\n{sections[name]}"
        for name in design_scope_sections()
        if name in sections
    ]
    return _sha256("\n\n".join(blocks))


def _sha256(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()
