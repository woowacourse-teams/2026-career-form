# 운영과 개발만 보는 모니터링과 서버 설정 비교

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

[승인 후보 스냅샷](approved-candidates.md)의 후보 7~9다. 운영 방법의 정본은 `infra/monitoring/README.md`다. 보존 기간, 디스크와 DB 알림 기준, 백업 누락 알림, 수집 인증은 이전 근거에서 바뀌지 않았다.

## 대상과 실행 구성 (후보 8)

- 환경은 운영(`prod`)과 개발(`dev`) 두 개다. Grafana 알림 규칙은 79개에서 스테이징 19개를 뺀 60개다.
- 개발 서버의 지표 이름은 `career-dev-staging`이다. 바꾸면 지난 지표와 이어지지 않아 그대로 쓴다.
- 중앙 서버는 `compose.yaml` 하나를 `--profile tracing`으로 실행한다. 예전에 더해 쓰던 `compose.tracing.yaml`, `loadtest-scp/compose.loadtest.yaml`은 필요 없다.
- 부하 시험 지표(`deployment="loadtest"`)는 알림과 평소 대시보드에서 뺀다. 부하 시험 대시보드는 따로 있다.
- 수집을 받는 주소는 앱 서버 2대와 DB 서버의 사설 주소 3개다(`ingest-allow.conf`).
- 트레이스는 `/actuator` 요청과 MongoDB `hello` 명령을 저장하지 않는다. DB 수집기는 DB 장애 알림이 쓰는 `up` 지표를 보낸다.

## 서버 설정 비교 (후보 7)

- 원본은 저장소다. 사람이 커밋을 정해 서버에 반영하고, 병합만으로 서버가 바뀌지는 않는다.
- 반영한 뒤와 release PR을 병합하기 전에 서버 4대에서 `sudo python3 compare-server-config.py --role <production|development|db|monitoring> --commit <커밋>`을 실행한다. 파일 내용은 출력하지 않고 서버의 파일을 바꾸지 않는다.
- 종료 코드 0은 같음, 1은 다름, 2는 비교하지 못함이다.
- 짝지을 파일과 허용하는 차이는 `infra/server-config.toml`에 있다. 허용 목록은 비어 있고, 이유가 없는 항목은 받지 않는다.
- 설정을 바꾸기 전에 남기는 사본은 비교하는 폴더 밖에 둔다.
- 2026-12-20에 모니터링 서버의 설정 파일 43개 중 30개가 저장소와 달랐다. 서버가 맞는 것과 저장소가 맞는 것이 섞여 있어 원인마다 맞는 쪽을 정해 저장소를 고쳤다.

## Grafana에서 규칙과 연결 지우기 (후보 9)

Grafana 13.2.3은 provisioning 파일을 지워도 이미 만든 알림 규칙과 데이터 소스를 지우지 않는다. 지울 UID를 적은 `deleteRules` 파일과 이름을 적은 `deleteDatasources` 파일을 두고 다시 시작한 뒤 그 파일을 뺀다.

| 로컬 Grafana에서 한 일 | 규칙 수 |
|---|---|
| 서버 설정으로 시작 | 79 |
| 스테이징 파일만 지우고 다시 시작 | 79 |
| 지울 목록을 넣고 다시 시작 | 60 |
| 지울 목록을 빼고 다시 시작 | 60 |
| 예전 파일로 다시 시작 | 79 |

## 남은 확인

2026-12-20 기준으로 서버에는 아직 반영하지 않았다. 반영 순서는 PR #560의 `수동 검증`에 있고 사람이 한다. 반영됐는지는 비교 명령으로 확인한다.
