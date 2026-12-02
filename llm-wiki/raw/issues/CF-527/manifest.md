# CF-527 Knowledge Bundle

> Issue: CF-527
> Collected: 2026-12-02
> Approval-Digest: b5ded5a77ec695b549b13bbc64d5c7217d66e96c87181def07c1e09a69d5245c
> Source-Revision: b33deb8d

승인 digest는 worktree 체크포인트가 계산한 [후보 세 개 스냅샷](documents/approved-candidates.md)의 후보 digest이며 사람이 2026-12-02 "후보 승인"으로 확정했다. payload는 후보 세 개를 담은 문서 하나이고, 배포 runbook topic과 CF-526이 만든 앱 서버 운영 topic이 함께 가리킨다. 앱 서버 운영 topic에서는 CF-526의 재부팅 뒤 백엔드 수동 기동 서술만 대체한다. 호스트 주소, 계정, 시크릿, 대화 전문은 포함하지 않는다.

## deployment-runbook

> Payload: [백엔드 배포 컨테이너 재시작 정책](documents/backend-restart-policy.md)
> Supersedes: [CF-350 릴리스 점검표의 운영 알림 토글 결정](../CF-350/documents/release-checklist-notification-toggle.md)

## app-host-maintenance

> Payload: [백엔드 배포 컨테이너 재시작 정책](documents/backend-restart-policy.md)
> Supersedes: [CF-526 앱 서버 접속과 OS 보안 업데이트 운영](../CF-526/documents/app-host-maintenance.md)
