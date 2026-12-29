# CF-559 승인 후보 스냅샷

> Issue: [CF-559](https://github.com/woowacourse-teams/2026-career-form/issues/559)
> Collected: 2026-12-20
> Approval-Digest: 9de99a2f9bc8dc2f9cc5616bae32a7782e5d19066d32a16090424a274b16d186

worktree 체크포인트에 기록한 후보 세 개의 원문이다. 사람의 상시 지시("llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해")에 따라 에이전트가 승인했다.

1. ADR: 같은 출처 frame 안 지원서는 최상위가 담당 frame 하나를 골라 위임하고, 엔진은 그 frame의 realm에서 실행한다(raw ADR 559-frame-scoped-autofill).
2. 기술: content script가 다른 frame 문서를 직접 다루면 instanceof 검사가 realm 차이로 false가 되어 수집·쓰기 안전 가드가 열린다. 새 frame 판정 코드는 localName·속성·레이아웃만 쓴다.
3. 기술: frameset 최상위 문서에 그린 확장 UI는 화면에 보이지 않는다. 런처와 패널은 지원서 frame 안에 둔다.
