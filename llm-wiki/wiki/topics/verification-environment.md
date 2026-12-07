# 로컬 검증 환경 주의점

> Topic: verification-environment
> Status: Current
> Current: [CF-537 AI 호출 모듈과 자동 구성 스타터](../../raw/issues/CF-537/documents/ai-module-split.md)
> History: [CF-424 한글 worktree 경로의 compose 계약 테스트 실패](../../raw/issues/CF-424/documents/verification-environment.md); [CF-458 verify.py infra 테스트의 Docker 의존](../../raw/issues/CF-458/documents/verify-docker-dependency.md); [CF-537 AI 호출 모듈과 자동 구성 스타터](../../raw/issues/CF-537/documents/ai-module-split.md)
> Updated: 2026-12-07

## 현재 상태

worktree 경로에 한글이 있으면 `verify.py`의 infra compose 계약 테스트가 `project name must not be empty`로 실패한다. 코드 결함이 아니며 `COMPOSE_PROJECT_NAME`을 영문 값으로 지정해 다시 실행하면 통과한다. 이렇게 실행했다면 검증 기록에 함께 적는다.

`verify.py`의 infra 테스트 중 MongoDB 모니터링·백업 알림 규칙 테스트는 `docker run`으로 promtool을 실행하고 건너뛰기 조건이 없어, Docker가 꺼져 있으면 코드와 무관하게 실패한다. 2026-11-16 develop 기준 복제본에서 18개가 docker API 연결 실패로 떨어졌다. Docker를 켠 뒤 실행하고, 켤 수 없으면 통과로 쓰지 않고 환경 실패로 그대로 기록한다([CF-458 근거](../../raw/issues/CF-458/documents/verify-docker-dependency.md)).

compose 계약 테스트(`test_local_compose_does_not_set_restart_policy`)는 `docker compose config --no-env-resolution`을
쓰므로 이 옵션을 모르는 Docker Compose v2.31에서는 Docker가 켜져 있어도 실패한다. Docker Desktop을 올린 뒤
통과했다([CF-537 근거](../../raw/issues/CF-537/documents/ai-module-split.md)).

## 변경 이유

CF-424 검증 중 한글 이름 worktree에서 변경과 무관한 실패를 관찰해 원인과 우회 방법을 기록했다. CF-458 계약 점검 중 Docker가 꺼진 환경에서 같은 종류의 무관한 실패를 관찰해 원인과 기록 방법을 더했다. CF-537 검증 중 오래된 Docker Compose에서 compose 계약 테스트가 실패해 필요 조건을 더했다.
