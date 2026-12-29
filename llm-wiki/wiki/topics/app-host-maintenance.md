# 앱 서버 접속과 OS 보안 업데이트

> Topic: app-host-maintenance
> Status: Current
> Current: [CF-558 새 AWS 계정의 서버 구성과 접속](../../raw/issues/CF-558/documents/servers.md)
> History: [CF-526 앱 서버 접속과 OS 보안 업데이트 운영](../../raw/issues/CF-526/documents/app-host-maintenance.md); [CF-527 백엔드 배포 컨테이너 재시작 정책](../../raw/issues/CF-527/documents/backend-restart-policy.md); [CF-558 새 AWS 계정의 서버 구성과 접속](../../raw/issues/CF-558/documents/servers.md)
> Updated: 2026-12-20

## 현재 상태

2026-12-19부터 서버는 새 AWS 계정의 4대(운영 앱, 개발 앱, DB, 모니터링)이고 모두 Ubuntu 24.04 arm64, t4g.small(메모리 2GB)이다. 스테이징 서버는 없다. 접속은 EC2 콘솔의 Session Manager로만 한다. SSH 포트, 키 페어, Cloudflare Tunnel은 쓰지 않는다. 서버를 다시 만드는 순서의 정본은 [서버를 다시 만드는 순서](../../../infra/REBUILD.md)다([CF-558 근거](../../raw/issues/CF-558/documents/servers.md)).

2026-12-19까지 쓰던 옛 서버는 Amazon Linux 2023이었다. 메모리 2GB에서 백엔드를 켠 채 `dnf upgrade`를 실행하자 메모리가 바닥나 서버 전체가 응답하지 않았고, 백엔드를 먼저 멈춘 서버는 짧게 끝났다. 새 서버는 `apt`를 쓰고 같은 일이 생기는지는 확인하지 않았다. 메모리가 같으므로 백엔드를 먼저 멈추고 업데이트와 재부팅을 한 뒤 켜는 순서를 따른다. DB 서버는 커널을 6.19 이상으로 올리면 MongoDB가 시작하지 않는다([MongoDB 백업과 복구](mongodb-backup-recovery.md)).

백엔드 배포 컨테이너의 재시작 정책은 CF-527부터 `unless-stopped`다. 정책은 환경마다 다음 배포에서 컨테이너가 다시 만들어질 때 적용되고, 적용 여부는 `docker inspect`의 `HostConfig.RestartPolicy.Name`으로 확인한다. 적용된 뒤에는 예기치 않은 재부팅에도 백엔드가 스스로 켜진다. 다만 위 순서처럼 `docker stop`으로 먼저 멈춘 백엔드는 재부팅 뒤에도 꺼져 있으므로 `docker start`로 켜고 헬스 체크와 외부 도메인 응답을 확인한다. Alloy 수집기도 `unless-stopped`다. 정책 결정과 근거는 [배포 Runbook](deployment-runbook.md)과 [CF-527 근거](../../raw/issues/CF-527/documents/backend-restart-policy.md)를 따른다.

## 변경 이유

2026-12-02 운영진 nginx 취약점 공지를 처리하며 접속 경로, 업데이트 순서와 재부팅 뒤 기동 방법이 어디에도 기록돼 있지 않아 CF-526에서 남긴다. dev-staging은 백엔드를 켠 채 dnf를 실행해 약 36분 중단됐고, 같은 순서를 바꾼 prod는 약 6분 중단으로 끝났다. 재시작 정책은 CF-527에서 배포 overlay에 `unless-stopped`로 추가해 재부팅 뒤 수동 기동 서술을 바꿨다. CF-558에서 2026-12-19에 옮긴 새 서버의 구성과 접속 방법으로 바꿨다.

## 관련 지식

- [공용 모니터링 시스템](monitoring-system.md)
- [서버 HTTPS 도메인과 인증서](https-domains.md)
- [CI/CD 설정](cicd-setup.md)
- [배포 Runbook](deployment-runbook.md)
