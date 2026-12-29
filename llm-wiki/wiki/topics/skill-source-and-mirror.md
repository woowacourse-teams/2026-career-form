# 스킬 정본과 사본

> Topic: skill-source-and-mirror
> Status: Current
> Current: [CF-542 스킬 정본을 .claude/skills에 두고 .agents/skills는 동기화 사본으로 유지](../../raw/issues/CF-542/documents/adr/542-skill-source-and-mirror.md)
> History: [CF-542 스킬 정본을 .claude/skills에 두고 .agents/skills는 동기화 사본으로 유지](../../raw/issues/CF-542/documents/adr/542-skill-source-and-mirror.md)
> Updated: 2026-12-09

## 현재 상태

저장소 스킬의 정본은 `.claude/skills/`이고 Claude Code가 이 경로에서 스킬을 등록한다.
`.agents/skills/`는 Codex가 읽는 사본이며 정본과 상대 경로, 파일 바이트가 모두 같다.
Claude Code는 `.agents/skills/`를 읽지 않는다.

스킬은 정본에서만 추가하고 고친다. 고친 뒤 `harness/scripts/sync-skills.py`로 사본에
반영하고 두 폴더를 같은 커밋에 담는다. 동기화는 사본에 없거나 내용이 다른 파일만
복사한다. 사본에만 있는 파일과 심볼릭 링크는 건드리지 않고 보고한 뒤 실패하므로 사람이
정리한다.

`harness/scripts/validate-skill-mirror.py`가 두 폴더를 비교하고 `verify.py`가 함께
실행한다. 스킬 구조 검증과 라우팅 eval 검증은 정본을 검사한다. `.claude/` 아래 변경은
`harness-change` Issue와 PR 라벨이 필요한 공유 보호 영역이다.

스킬 폴더에 심볼릭 링크를 두지 않는 기존 규칙은 그대로다. 한쪽 도구 전용 스킬이나
도구별로 내용이 다른 스킬은 아직 정하지 않았다.

## 변경 이유

Claude Code와 Codex를 함께 쓰는데 스킬이 Codex 경로에만 있어 Claude Code에 등록되지
않았다. 내용이 같은 스킬을 두 곳에서 따로 고치면 덜 쓰는 쪽이 낡으므로, 정본 하나와
검증되는 사본으로 정했다.

## 관련 지식

- [저장소 스킬](repository-skills.md)
- [프로젝트 컨벤션](project-conventions.md)
