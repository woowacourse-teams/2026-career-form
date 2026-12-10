# Issue 기반 작업 흐름

1. 사람이 GitHub Project draft를 기능 단위로 작성한다. FE, BE, Infra처럼 독립 구현이 필요할 때만 별도 draft로 나눈다.
2. AI가 draft 제목을 `[영역] 작업명`으로 검사하고 필요한 경우 보정한 뒤 Issue로 승격한다. 영역은 `FE`, `BE`, `AI`, `Infra`, `Harness`, `Plan`을 허용하며 `FE`, `BE`, `AI`만 전체를 대문자로 쓴다. Issue에는 `status:planning`, Project에는 In Progress를 적용하고 함께 확인한다.
3. AI가 작업 유형을 정한다. 사람이 지정했으면 그 값을 쓰고, 아니면 AI가 분류해 근거를 알린다. 유형은 서버·데이터, 제품 기능, 하네스·워크플로, 버그 수정, 문서·조사 중 하나다.
4. AI가 유형에 맞는 설계 단계(1 요구사항, 2 Core Entities, 3 API, 4 HLD, 5 Deep Dive, 6 설계 평가)를 작성하고 단계마다 단계 검토를 한다. 유형별 단계, 필수 정보, 검토 질문은 `harness/policies/design-stages.md`가 확정본이다.
5. 서버·데이터, 제품 기능, 하네스·워크플로는 1~6단계를 원격 Issue에 게시하고 **PRD·HLD 확정**을 기다린다. 사람이 승인한 설계 digest를 Issue 댓글로 남긴다. 버그 수정과 문서·조사는 이 확정을 건너뛴다.
6. AI가 LLD(커밋 단위 구현 계획)와 7 배포 전 정할 것을 작성해 원격 Issue에 게시한다. `status:planning`과 Project `In Progress`를 유지하고 **LLD 확정**을 기다린다.
7. 재개하면 AI가 사용자 변경을 덮어쓰지 않고 원격 Issue를 다시 읽어 검증한다. 실패하면 planning 상태를 유지하고, 통과하면 `status:ready`로 전환한다. 승인 뒤 설계 digest가 바뀌었으면 PRD·HLD 확정으로 돌아간다.
8. AI가 Issue를 다시 읽고 위험 작업과 누락 정보를 검사한다.
9. 일반, 릴리스 수정은 `CF-<Issue 번호>`, 운영 hotfix는 `hotfix/CF-<Issue 번호>` 워크트리에서 논리적 커밋 단위로 작업한다.
10. 실패하는 테스트, 최소 구현, 리팩터링 순서로 진행한다. 구현이 LLD와 달라져도 인수 조건, HLD, API, 작업 유형이 그대로면 멈추지 않고 달라진 점을 PR에 적는다.
11. 전체 검증과 코드 리뷰를 한다. `backend/` 아래 Java 변경이 있으면 서브 에이전트가 백엔드 컨벤션 리뷰를 더한다. 필수 지적은 고치고, 두 번 고친 뒤 남은 지적은 PR에 적고 진행한다.
12. 현재 HEAD의 검증이 끝나면 Issue 하나만 종료하는 Draft PR 하나를 만든다. 연결 Issue의 `type:*`, `frontend-change`, `backend-change`, `infra-change`, `harness-change`를 PR에 적용하고 `status:*`는 제외한 뒤 원격 PR 라벨을 검증한다. PR 본문 `검증 기록`에 인수 조건별 근거, LLD와 달라진 점, 배포 전 정할 것을 적는다.
13. AI가 Draft PR이 열린 상태에서 결과 보고, 지식 후보, 코드 이해 질문을 한 번에 제시하고 **결과 확인**을 기다린다. Issue `status:in-progress`와 Project `In Progress`를 유지한다.
14. 사람이 지식 후보를 승인하고 코드 이해 질문에 답하거나 skip하면 AI가 승인된 지식을 Issue raw와 topic Wiki에 반영하고 다시 검증해 같은 브랜치에 push한다.
15. AI가 기존 Draft PR을 다시 읽어 검증한다. 실패하면 in-progress 상태를 유지하고, 통과하면 Issue `status:review`와 Project `On Review`로 전환한다.
16. 사람이 Draft PR을 Ready for review로 전환한다.
17. 사람이 최종 승인하고 Squash Commit 제목을 확인한 뒤 머지한다.
18. AI가 PR의 `MERGED` 상태와 merge commit의 `origin/<대상 브랜치>` 포함 관계를 확인한 뒤 clean한 관리 worktree와 안전한 로컬 브랜치만 정리한다.

`cf-issue-lifecycle`은 2단계부터 18단계를 연결한다. 사람을 기다리는 곳은 PRD·HLD 확정, LLD 확정, 결과 확인, 머지 네 곳이다. 버그 수정과 문서·조사는 PRD·HLD 확정이 없어 세 곳이다. 재개 시 원격 상태를 읽어 완료된 쓰기를 반복하지 않는다. dirty 또는 외부 관리 worktree는 보존한다.

LLD 확정 뒤에는 결과 확인까지 사람을 기다리지 않는다. 인수 조건, HLD, API, 작업 유형을 바꿔야 하거나 사람 담당 위험 작업이 필요할 때만 멈춘다.

이미 진행 중이던 schema 3 체크포인트는 기존 순서(구현, 지식 판정, 검증, 이해 확인, Draft PR)로 끝낸다. `harness/lib/design_stages.py`의 기준 번호 이하이고 `작업 유형`이 없는 Issue는 기존 계약으로 검사한다.

범위가 커지거나 새로운 결정이 필요하면 현재 Issue를 수정하지 않고 독립 draft 후보를 제안한다. 사람이 별도 draft를 만들고 그 draft를 Issue로 승격해 확정하기 전에는 해당 범위를 구현하지 않는다.

## Issue label과 Project Status

| Issue label | Project Status |
|---|---|
| `status:planning` | `In Progress` |
| `status:ready` | `In Progress` |
| `status:in-progress` | `In Progress` |
| `status:blocked` | `In Progress` |
| `status:review` | `On Review` |

draft 승격 직후 Project Status는 `In Progress`로 바꾼다. planning과 ready 라벨을 적용해도 `In Progress`를 유지한다. PRD·HLD 확정은 `status:planning`을 유지하고, LLD 확정이 `status:ready`다. 구현 시작부터 결과 확인과 지식 반영이 끝날 때까지 Issue label과 Project Status는 `status:in-progress`와 `In Progress`다. 결과 확인 승인 뒤 PR 검증을 통과한 경우에만 `status:review`와 `On Review`로 함께 전환한다.

Draft PR에는 연결 Issue의 변경 분류 라벨만 복사한다. Issue 생명주기를 나타내는 `status:*`는 PR에 복사하지 않는다. 공유 보호 영역 변경은 기존 계약대로 연결 Issue와 PR 양쪽의 `harness-change`를 요구하며, PR 생성 뒤 원격 라벨 검증을 통과해야 Draft PR 완료로 기록한다.
