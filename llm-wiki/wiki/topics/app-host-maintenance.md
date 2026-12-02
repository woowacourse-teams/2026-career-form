# 앱 서버 접속과 OS 보안 업데이트

> Topic: app-host-maintenance
> Status: Current
> Current: [CF-527 백엔드 배포 컨테이너 재시작 정책](../../raw/issues/CF-527/documents/backend-restart-policy.md)
> History: [CF-526 앱 서버 접속과 OS 보안 업데이트 운영](../../raw/issues/CF-526/documents/app-host-maintenance.md); [CF-527 백엔드 배포 컨테이너 재시작 정책](../../raw/issues/CF-527/documents/backend-restart-policy.md)
> Updated: 2026-12-02

## 현재 상태

앱 서버(dev-staging 공용, prod)와 모니터링 서버는 Amazon Linux 2023, t4g.small(메모리 약 1.8GiB)이다. 2026-12-02 기준 접속은 AWS 콘솔 EC2의 Session Manager(`ssm-user`)로 한다. 예전 로컬 ssh 별칭이 쓰던 Cloudflare 터널은 사라졌고 팀 IAM 권한으로는 EC2 Instance Connect와 Run Command를 쓸 수 없다. 부하 시험 runner는 Session Manager 세션 플러그인 오류로 접속되지 않았다.

호스트 nginx 같은 OS 패키지는 `dnf upgrade --releasever=latest`로 올린다. 메모리 2GB 서버에서 백엔드를 켠 채 실행하면 저장소 메타데이터 처리 중 메모리가 바닥나 서버 전체가 응답하지 않는다. 백엔드를 먼저 멈추고 업그레이드와 재부팅을 한 뒤 백엔드를 켠다. 2026-12-02 조치로 두 앱 서버의 호스트 nginx는 1.30.7, 커널은 6.1.190이다.

백엔드 배포 컨테이너의 재시작 정책은 CF-527부터 `unless-stopped`다. 정책은 환경마다 다음 배포에서 컨테이너가 다시 만들어질 때 적용되고, 적용 여부는 `docker inspect`의 `HostConfig.RestartPolicy.Name`으로 확인한다. 적용된 뒤에는 예기치 않은 재부팅에도 백엔드가 스스로 켜진다. 다만 위 dnf 순서처럼 `docker stop`으로 먼저 멈춘 백엔드는 재부팅 뒤에도 꺼져 있으므로 `docker start`로 켜고 헬스 체크와 외부 도메인 응답을 확인한다. Alloy 수집기도 `unless-stopped`다. 정책 결정과 근거는 [배포 Runbook](deployment-runbook.md)과 [CF-527 근거](../../raw/issues/CF-527/documents/backend-restart-policy.md)를 따른다.

## 변경 이유

2026-12-02 운영진 nginx 취약점 공지를 처리하며 접속 경로, 업데이트 순서와 재부팅 뒤 기동 방법이 어디에도 기록돼 있지 않아 CF-526에서 남긴다. dev-staging은 백엔드를 켠 채 dnf를 실행해 약 36분 중단됐고, 같은 순서를 바꾼 prod는 약 6분 중단으로 끝났다. 재시작 정책은 CF-527에서 배포 overlay에 `unless-stopped`로 추가해 재부팅 뒤 수동 기동 서술을 바꿨다.

## 관련 지식

- [공용 모니터링 시스템](monitoring-system.md)
- [서버 HTTPS 도메인과 인증서](https-domains.md)
- [CI/CD 설정](cicd-setup.md)
- [배포 Runbook](deployment-runbook.md)
