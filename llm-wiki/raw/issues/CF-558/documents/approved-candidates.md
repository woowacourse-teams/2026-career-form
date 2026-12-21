# CF-558 승인 후보 스냅샷

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

작업 중 모은 후보 열 개의 원문이다. 사람이 2026-12-20 "승인"으로 확정했다.

1. 스테이징 서버 없이 release 브랜치로 운영에 내보낸다. release/*에 push하면 `릴리스 이미지 준비`(release-image.yml)가 백엔드를 검증하고 이미지를 Docker Hub에 release 커밋 태그로 올리는 데서 끝나며, main 병합 뒤 운영 배포가 그 digest를 쓴다. 내보내기 전 확인은 release를 만들기 전에 개발 서버에서 하고, 고칠 것은 release 브랜치가 아니라 develop에서 고쳐 release를 다시 만든다. 이 결정의 ADR 전문은 Issue #558 본문의 `ADR 전문`이며 documents/adr/558-release-without-staging.md로 남긴다. CF-41의 스테이징 확인을 대신하고 CF-155의 release 브랜치 유지는 그대로다.
2. `개발 환경 배포`와 `운영 환경 배포`는 손으로 실행할 수 있고 각각 지금 develop과 main을 배포한다. GitHub의 지난 실행을 다시 돌리는 것은 30일까지만 되기 때문이다. 운영을 손으로 실행하면 되돌리는 PR, 버전 태그, release 정리, 동기화 PR job을 건너뛴다. 건너뛰지 않으면 손 실행이 실패했을 때 main의 마지막 병합을 되돌리는 PR이 생긴다. 서버만 직전 버전으로 되돌린 뒤에는 손으로 실행하지 않는다. 되돌린 버전이 다시 나간다.
3. hotfix 뒤의 동기화 PR은 대상 브랜치에 없는 커밋이 있을 때만 만든다. 2026-12-19에 배포를 다시 실행했을 때 합칠 커밋이 없는데 PR을 만들려다 실패했다. GitHub 비교 API(compare/<대상 브랜치>...main)의 ahead_by로 판단한다.
4. 2026-12-19부터 서버는 새 AWS 계정의 4대(운영 앱, 개발 앱, DB, 모니터링)이고 모두 Ubuntu 24.04 arm64, t4g.small이다. 접속은 EC2 콘솔의 Session Manager로만 하고 SSH 포트, 키 페어, Cloudflare Tunnel은 쓰지 않는다. 스테이징 서버와 스테이징 도메인은 없고, 도메인은 운영 career-form.duckdns.org와 개발 career-form-dev.duckdns.org 두 개다. 다시 만드는 순서의 정본은 infra/REBUILD.md이고 Nginx 설정은 infra/nginx/, 네트워크와 역할과 백업 버킷은 infra/cloudformation/career-form-base.yaml에 있다.
5. 고정한 MongoDB 8.0.26은 Linux 커널 6.19 이상에서 시작을 거부한다(SERVER-121912). 2026-12의 Ubuntu 24.04 이미지는 커널이 7.0이어서 DB 서버는 linux-aws-lts-24.04(6.8)로 바꿨다. 같은 이유로 커널이 7.0인 Docker Desktop에서는 MongoDB 모니터링 실기동 시험이 준비 단계에서 실패하며, MONGODB_RUNTIME_IMAGE=mongo:8.0-noble을 주면 통과한다(2026-12-20, 8.0.32로 확인).
6. MongoDB 백업은 팀 버킷 career-form-backups-<AWS 계정 번호>의 career-form/mongodb-backups/에 올리고 30일 뒤 지워진다. 공개 차단, 만료, 역할 권한은 CloudFormation 템플릿 한 곳에 있다. 옛 공용 버킷에 붙이던 정책과 수명 주기 JSON은 지웠다. 새 DB 서버에 복구한 뒤에는 모니터링과 백업 계정뿐 아니라 앱 계정도 다시 만들어야 하고, 비밀번호는 SPRING_MONGODB_URI의 값과 같아야 한다.
7. 서버 설정의 원본은 저장소이고 사람이 커밋을 정해 반영한다. 반영한 뒤와 release PR을 병합하기 전에 서버 4대에서 infra/scripts/compare-server-config.py를 실행한다. 종료 코드 0은 같음, 1은 다름, 2는 비교하지 못함이다. 짝지을 파일과 허용하는 차이는 infra/server-config.toml에 있고, 설정 사본은 비교하는 폴더 밖에 둔다. 2026-12-20에 모니터링 서버의 설정 파일 43개 중 30개가 저장소와 달랐던 것이 이 명령을 만든 이유다.
8. 모니터링은 운영과 개발만 본다. Grafana 알림 규칙은 60개이고, 모니터링 서버는 compose.yaml 하나를 --profile tracing으로 실행한다. 부하 시험 지표(deployment=loadtest)는 알림과 대시보드에서 뺀다. 개발 서버의 지표 이름은 지난 지표와 이어지도록 career-dev-staging을 그대로 쓴다.
9. Grafana 13.2.3은 provisioning 파일을 지워도 이미 만든 알림 규칙과 데이터 소스를 지우지 않는다. 지울 UID를 적은 deleteRules 파일과 이름을 적은 deleteDatasources 파일을 한 번 읽힌 뒤 뺀다. 로컬에서 스테이징 규칙 19개로 확인했다(파일만 지우면 79개 유지, 목록을 읽히면 60개, 예전 파일로 되돌리면 79개).
10. 백엔드의 staging 프로필은 쓰는 서버가 없고 코드에만 남아 있다. 어댑터 시드, 이력서 값 트레이스, 확장의 품질 보고와 릴리스, 발송 시험을 설명하는 topic에서 스테이징 서버로 확인한다는 내용은 개발 서버 기준으로 바꾼다.
