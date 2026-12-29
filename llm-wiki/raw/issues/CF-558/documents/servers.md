# 새 AWS 계정의 서버 구성과 접속

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

[승인 후보 스냅샷](approved-candidates.md)의 후보 4다. 다시 만드는 순서의 정본은 `infra/REBUILD.md`이고, 네트워크와 보안 그룹, 역할, 백업 버킷은 `infra/cloudformation/career-form-base.yaml`에 있다. AWS 계정 번호와 공인 주소는 적지 않는다.

## 서버

2026-12-19에 부트캠프의 공용 AWS 계정에서 새 AWS 계정으로 옮겼다.

| 서버 | 하는 일 |
|---|---|
| 운영 앱 | 운영 백엔드, Nginx, 지표 수집기, GitHub Actions 러너 |
| 개발 앱 | 개발 백엔드, Nginx, 지표 수집기, GitHub Actions 러너 |
| DB | 운영과 개발이 함께 쓰는 MongoDB, 백업, 지표 수집기 |
| 모니터링 | Grafana, Prometheus, Loki, Tempo, 수집 Nginx |

- 모두 Ubuntu 24.04 arm64, t4g.small(메모리 2GB)이다. 스테이징 서버는 만들지 않았다.
- 접속은 EC2 콘솔 → 연결 → Session Manager로만 한다. SSH 포트와 키 페어가 없고 Cloudflare Tunnel도 쓰지 않는다.
- 여러 대를 잃으면 DB → 모니터링 → 앱 순서로 만든다. 사설 IP는 다른 서버의 설정과 수집 허용 목록이 쓰므로 같은 값을 직접 적는다.

## 도메인과 Nginx

- 운영은 `https://career-form.duckdns.org`, 개발은 `https://career-form-dev.duckdns.org`다. 스테이징 도메인은 없다.
- 호스트 Nginx 설정은 `infra/nginx/production/`과 `infra/nginx/development/`에 있다. 인증서는 서버마다 Certbot으로 받는다. 도메인이 그 서버의 탄력적 IP를 가리켜야 받을 수 있다.
- HTTP 접속은 HTTPS로 넘기지 않고 둘 다 연다. HTTP 주소로 관리 화면을 쓰는 사람이 있다.

## 이전 기록과의 관계

Amazon Linux 2023, `dnf` 업데이트 순서, 개발과 스테이징이 한 서버를 나눠 쓰던 구성은 2026-12-19까지 쓰던 옛 서버의 기록이다. 백엔드 컨테이너의 재시작 정책(`unless-stopped`)은 배포 설정이라 새 서버에서도 같다.
