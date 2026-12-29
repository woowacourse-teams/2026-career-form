# CF-558 Knowledge Bundle

> Issue: CF-558
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

승인 digest는 worktree 체크포인트가 계산한 [후보 열 개 스냅샷](documents/approved-candidates.md)의 후보 digest이며 사람이 2026-12-20 "승인"으로 확정했다. 릴리스 결정의 전문은 [ADR 558](documents/adr/558-release-without-staging.md)에 있다. AWS 계정 번호, 서버의 공인 주소, 시크릿, 대화 전문은 포함하지 않는다.

## adapter-development

> Payload: [이름만 남은 staging과 개발 서버 기준 확인](documents/staging-name-only.md)
> Supersedes: [CF-509 테스트용 백엔드 응답 표본 규칙](../CF-509/documents/backend-response-fixture-rule.md)

## app-host-maintenance

> Payload: [새 AWS 계정의 서버 구성과 접속](documents/servers.md)
> Supersedes: [CF-527 백엔드 배포 컨테이너 재시작 정책](../CF-527/documents/backend-restart-policy.md)

## cicd-setup

> Payload: [배포 워크플로와 GitHub Environment 설정](documents/deployment-settings.md)
> Supersedes: [CF-435 직무 필터 전환 변수의 배포 경로 제거](../CF-435/documents/role-filter-variable-removal.md)

## deployment-runbook

> Payload: [스테이징 서버 없는 배포 흐름](documents/release-without-staging.md)
> Supersedes: [CF-537 AI 호출 모듈과 자동 구성 스타터](../CF-537/documents/ai-module-split.md)

## extension-fetch-context

> Payload: [이름만 남은 staging과 개발 서버 기준 확인](documents/staging-name-only.md)
> Supersedes: [CF-183 fetch 호출 문맥](../CF-183/documents/extension-fetch-context.md)

## extension-release

> Payload: [이름만 남은 staging과 개발 서버 기준 확인](documents/staging-name-only.md)
> Supersedes: [CF-327 확장 릴리스 절차 근거](../CF-327/documents/extension-release.md)

## https-domains

> Payload: [새 AWS 계정의 서버 구성과 접속](documents/servers.md)
> Supersedes: [CF-429 서버 HTTPS 도메인과 확장 HTTPS 전환 준비](../CF-429/documents/https-domains.md)

## mongodb-backup-recovery

> Payload: [새 계정의 MongoDB 백업과 커널 조건](documents/mongodb-backup-recovery.md)
> Supersedes: [CF-440 MongoDB 백업과 복구 운영 기준](../CF-440/documents/mongodb-backup-recovery.md)

## monitoring-system

> Payload: [운영과 개발만 보는 모니터링과 서버 설정 비교](documents/monitoring-system.md)
> Supersedes: [CF-526 공용 모니터링 Nginx 취약점 수정 이미지와 서버 실행 구성](../CF-526/documents/monitoring-system.md)

## push-dispatch-load-test

> Payload: [이름만 남은 staging과 개발 서버 기준 확인](documents/staging-name-only.md)
> Supersedes: [CF-448 발송 시험 스택의 고정 기록 확인과 시험 자원 정리 절차](../CF-448/documents/push-dispatch-load-test-pinning-and-cleanup.md)

## resume-profile-import

> Payload: [이름만 남은 staging과 개발 서버 기준 확인](documents/staging-name-only.md)
> Supersedes: [CF-469 이력서 글자 프로필 초안 API](../CF-469/documents/resume-profile-import.md)
