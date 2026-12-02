# 앱 서버 접속과 OS 보안 업데이트

> Topic: app-host-maintenance
> Status: Current
> Current: [CF-526 앱 서버 접속과 OS 보안 업데이트 운영](../../raw/issues/CF-526/documents/app-host-maintenance.md)
> History: [CF-526 앱 서버 접속과 OS 보안 업데이트 운영](../../raw/issues/CF-526/documents/app-host-maintenance.md)
> Updated: 2026-12-02

## 현재 상태

앱 서버(dev-staging 공용, prod)와 모니터링 서버는 Amazon Linux 2023, t4g.small(메모리 약 1.8GiB)이다. 2026-12-02 기준 접속은 AWS 콘솔 EC2의 Session Manager(`ssm-user`)로 한다. 예전 로컬 ssh 별칭이 쓰던 Cloudflare 터널은 사라졌고 팀 IAM 권한으로는 EC2 Instance Connect와 Run Command를 쓸 수 없다. 부하 시험 runner는 Session Manager 세션 플러그인 오류로 접속되지 않았다.

호스트 nginx 같은 OS 패키지는 `dnf upgrade --releasever=latest`로 올린다. 메모리 2GB 서버에서 백엔드를 켠 채 실행하면 저장소 메타데이터 처리 중 메모리가 바닥나 서버 전체가 응답하지 않는다. 백엔드를 먼저 멈추고 업그레이드와 재부팅을 한 뒤 백엔드를 켠다. 2026-12-02 조치로 두 앱 서버의 호스트 nginx는 1.30.7, 커널은 6.1.190이다.

백엔드 컨테이너는 재시작 정책이 `no`라 재부팅 뒤 자동으로 켜지지 않는다. `docker start`로 직접 켜고 헬스 체크와 외부 도메인 응답을 확인한다. Alloy 수집기는 `unless-stopped`라 스스로 켜진다.

## 변경 이유

2026-12-02 운영진 nginx 취약점 공지를 처리하며 접속 경로, 업데이트 순서와 재부팅 뒤 기동 방법이 어디에도 기록돼 있지 않아 CF-526에서 남긴다. dev-staging은 백엔드를 켠 채 dnf를 실행해 약 36분 중단됐고, 같은 순서를 바꾼 prod는 약 6분 중단으로 끝났다. 재시작 정책 추가는 별도 Issue에서 다룬다.

## 관련 지식

- [공용 모니터링 시스템](monitoring-system.md)
- [서버 HTTPS 도메인과 인증서](https-domains.md)
- [CI/CD 설정](cicd-setup.md)
