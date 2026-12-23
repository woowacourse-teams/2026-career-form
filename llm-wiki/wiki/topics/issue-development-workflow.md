# Issue 개발 흐름

> Topic: issue-development-workflow
> Status: Current
> Current: [CF-573 자동 기입 변경의 화면 증거](../../raw/issues/CF-573/documents/autofill-visual-evidence.md)
> History: [근거 1](../../raw/technical/harness-lifecycle.md); [근거 2](../../raw/issues/CF-41/documents/docs/agents/issue-tracker.md); [근거 3](../../raw/issues/CF-88/documents/adr/88-code-understanding-checkpoint.md); [근거 4](../../raw/issues/CF-544/documents/result-check-workflow.md); [CF-547 사람 요청에 따른 AI의 Project draft 생성](../../raw/issues/CF-547/documents/ai-created-project-draft.md); [CF-573 자동 기입 변경의 화면 증거](../../raw/issues/CF-573/documents/autofill-visual-evidence.md)
> Updated: 2026-12-23

## 현재 상태

CF-547부터 사람이 대화에서 요청하면 AI가 Project draft 하나를 만들고 기획을 이어간다. 요청이 없으면 사람에게 요청하고 멈춘다. 근거는 [CF-547 사람 요청에 따른 AI의 Project draft 생성](../../raw/issues/CF-547/documents/ai-created-project-draft.md)를 따른다.

하나의 Issue, 브랜치, PR과 사람 승인 경계를 유지한다. 새 체크포인트(schema 4)는 `plan`,
`implementation`, `verification`, `draft_pr`, `result_check`, `knowledge` 순서로 진행한다.
검증과 코드 리뷰가 끝나면 사람을 기다리지 않고 Draft PR을 만들고, Draft PR이 열린 상태의
결과 확인에서 지식 후보 승인과 코드 이해 확인을 한 번에 받는다. 승인 뒤에만 raw와 topic
Wiki를 쓰고, 그 뒤 PR 계약 검증을 통과해야 `status:review`로 전환한다.

검증 근거에는 코드 리뷰와 백엔드 컨벤션 리뷰 결과를 남긴다. `backend/` 아래 Java 파일이
바뀌면 컨벤션 리뷰 근거가 있어야 한다. 결과 확인은 검증한 HEAD에서만 완료할 수 있고, 그
뒤 `llm-wiki/` 밖의 파일이 바뀌면 검증부터 다시 한다.

기준 번호보다 큰 Issue의 PR은 `검증 기록`에 인수 조건별 근거, LLD와 달라진 점, 배포 전
정할 것을 적는다. 기준 번호 이하이고 `작업 유형`이 없는 Issue와 진행 중이던 schema 3
체크포인트는 기존 규칙으로 끝낸다. schema 3은 구현 뒤 지식 판정, 검증, 코드 이해 확인을
마친 다음 Draft PR을 만든다.

자동 기입 결과가 화면에서 달라지는 변경은 공용 가짜 프로필로 찍은 전체 화면 사진과 화면에서 직접 읽은 빈 필수 칸 목록을
PR에 넣는다. 확장이 센 확인 필요 수는 완료 근거가 아니다. CI로 검사하지 않고 리뷰하는 사람이 본다. 규칙은
`harness/policies/autofill-visual-evidence.md`에 있고 근거는 [CF-573 자동 기입 변경의 화면 증거](../../raw/issues/CF-573/documents/autofill-visual-evidence.md)를 따른다.

## 변경 이유

확장이 센 수를 완료 근거로 삼아 빈 필수 칸을 놓친 일이 있어 화면 증거를 남기게 했다. 사진 유무를 CI로 검사하는 안은
관계없는 PR까지 막아 사람이 빼기로 정했다(CF-573).

사람이 대화에서 범위를 다 정한 뒤에도 draft를 따로 만들어야 하는 왕복을 줄였다(CF-547).

구현 중 지식 판정과 코드 이해 확인에서 멈추던 것을 Draft PR 뒤 결과 확인 한 번으로 모아
LLD 확정 뒤 실행이 끊기지 않게 했다. 사람 승인 뒤에만 지식을 반영한다는 규칙은 유지한다.
대신 결과 확인 뒤 지식 커밋과 재검증이 한 번 더 생긴다.

## 관련 지식

- [작업 유형별 설계 단계](design-stages-by-work-type.md)
- [설계 단계 계약](design-stage-contract.md)
