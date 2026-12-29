# 결과 확인으로 모은 구현 흐름과 기존 작업 보호

## 체크포인트 순서

- 새 체크포인트는 schema 4이고 단계 순서는 `plan`, `implementation`, `verification`,
  `draft_pr`, `result_check`, `knowledge`다.
- 지식 후보 승인과 코드 이해 확인은 Draft PR이 열린 뒤의 `result_check` 한 번으로 받는다.
  승인 전에는 raw와 topic Wiki를 쓰지 않는 규칙은 그대로다.
- Draft PR 생성 가드는 현재 HEAD의 `verification` 완료와 깨끗한 worktree만 요구한다.
- Issue는 결과 확인과 지식 반영이 끝나고 PR 계약 검증을 통과한 뒤에만 `status:review`로
  전환한다.

## 검증과 결과 확인의 근거

- `verification` 완료 근거에 `code_review`(`passed`, `reported`)와
  `backend_convention`(`passed`, `reported`, `not_applicable`)을 남긴다.
- 기준 브랜치 이후 `backend/` 아래 Java 파일이 바뀌었는데 `backend_convention`이
  `not_applicable`이면 delivery planner가 검증으로 되돌린다. 기준 브랜치는 전체 검증과 같은
  방식으로 해석한다.
- `result_check`는 검증한 HEAD에서만 완료할 수 있고 승인한 지식 후보의 digest를 근거로
  남긴다. `knowledge`는 그 digest로만 완료할 수 있다.
- 결과 확인 뒤 `llm-wiki/` 밖의 파일이 바뀌면 planner가 검증으로 되돌린다. 지식 커밋 뒤에는
  전체 검증을 다시 실행한 근거가 있어야 `knowledge`를 완료한다.
- 생명주기 planner는 `result_check` 단계 기록이 생긴 뒤에만 사람을 기다린다. 그 전에는
  AI가 미완료 단계를 이어간다.

## PR 본문의 결과 기록

- 기준 번호보다 큰 Issue의 PR은 `검증 기록`에 `인수 조건별 근거`, `LLD와 달라진 점`,
  `배포 전 정할 것`을 적는다.
- `배포 전 정할 것`에는 Issue에서 계획한 값 옆에 실제 값을 적는다.
- 구현이 LLD와 달라져도 인수 조건, HLD, API, 작업 유형이 그대로면 멈추지 않고 달라진 점을
  `LLD와 달라진 점`에 적는다.

## 기존 작업 보호

- `harness/lib/design_stages.py`의 `LEGACY_CONTRACT_MAX_ISSUE_NUMBER`(545) 이하이고
  `작업 유형` 섹션이 없는 Issue는 기존 여덟 섹션 계약으로 검사한다. 그 Issue의 PR은 결과
  기록 세 항목을 요구받지 않고, 렌더러가 해당 없음으로 채운다.
- 이미 진행 중이던 schema 3 체크포인트는 기존 순서 `plan`, `implementation`, `knowledge`,
  `verification`, `understanding`, `draft_pr`와 기존 가드로 끝낸다.
- 기준 번호는 구현 시점의 가장 큰 Issue 번호다. 머지 직전에 가장 큰 Issue 번호와 다시
  대조하고, 그 사이 기존 양식으로 만든 Issue가 있으면 번호를 올린다.
