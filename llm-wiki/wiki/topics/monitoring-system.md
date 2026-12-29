# 공용 모니터링 시스템

> Topic: monitoring-system
> Status: Current
> Current: [CF-558 운영과 개발만 보는 모니터링과 서버 설정 비교](../../raw/issues/CF-558/documents/monitoring-system.md)
> History: [CF-526 공용 모니터링 Nginx 취약점 수정 이미지와 서버 실행 구성](../../raw/issues/CF-526/documents/monitoring-system.md); [CF-440 MongoDB 백업 누락 알림](../../raw/issues/CF-440/documents/monitoring-system.md); [CF-207 공용 MongoDB 관측과 수집 신뢰성](../../raw/issues/CF-207/documents/monitoring-system.md); [CF-158 장애 분석 로그와 외부 호출 P95](../../raw/issues/CF-158/documents/monitoring-system.md); [CF-131 공용 모니터링 구성과 관측 경계](../../raw/issues/CF-131/documents/monitoring-system.md); [CF-144 공용 모니터링과 호스트 디스크 알림](../../raw/issues/CF-144/documents/monitoring-system.md); [CF-151 dev 호스트 루트 디스크 임계값 95%](../../raw/issues/CF-151/documents/monitoring-system.md); [CF-154 Grafana HTTP 접속과 수동 반영](../../raw/issues/CF-154/documents/monitoring-system.md); [CF-558 운영과 개발만 보는 모니터링과 서버 설정 비교](../../raw/issues/CF-558/documents/monitoring-system.md)
> Updated: 2026-12-20

## 현재 상태

호스트별 Alloy가 운영과 개발의 로그와 메트릭을 중앙 Loki/Prometheus로
전송하고 Grafana가 환경별 조회와 Discord 알림을 담당한다. 공용 호스트 자원은
환경별로 중복 집계하지 않는다. Grafana UI는 Nginx HTTP 80에서 내부 grafana:3000으로 전달한다. 필수
MONITORING_PUBLIC_URL이 외부 링크와 Live Origin의 기준이며 Grafana 로그인과
Viewer 계정으로 조회한다. 수집용 3100/9090에는 별도의 IP 제한과 Basic 인증을
유지하고 Docker socket 접근은 높은 권한으로 취급한다. HTTP는 암호화되지 않는다.

develop/main 머지만으로 중앙 모니터링 설정이 자동 배포되지는 않는다. 원본은 저장소이고
운영자가 커밋을 정해 반영한다. 반영한 뒤와 release PR을 병합하기 전에 서버 4대에서
`infra/scripts/compare-server-config.py`로 저장소와 같은지 본다. 종료 코드 0은 같음, 1은 다름,
2는 비교하지 못함이다. 짝지을 파일과 허용하는 차이는 `infra/server-config.toml`에 있고, 설정 사본은
비교하는 폴더 밖에 둔다([CF-558 근거](../../raw/issues/CF-558/documents/monitoring-system.md)).

Grafana 알림 규칙은 60개다. provisioning 파일을 지워도 이미 만든 규칙과 데이터 소스는
Grafana에 남는다. 지울 UID를 적은 `deleteRules`와 이름을 적은 `deleteDatasources` 파일을
한 번 읽힌 뒤 뺀다. 부하 시험 지표(`deployment="loadtest"`)는 알림과 평소 대시보드에서 뺀다.

중앙 보존 정책은 Loki 7일, Prometheus 14일, Tempo 1일이다. 중앙 서버는 t4g.small,
gp3 루트 EBS 20GB이고 이 데이터는 백업하지 않는다.
공용 서버 중단은 중앙 조회와 Grafana 알림도 중단시킨다. S3, cron, HA와 외부
감시는 범위에서 제외한다. 상세 결정과 근거는 Current 문서를 따른다.

루트 디스크 사용률은 호스트당 한 규칙으로 `career-dev-staging` 95% 이상,
`career-prod` 90% 이상이 5분 지속되면 장애로 평가한다. 실측 사용률이 각 임계값
미만이면 복구한다. `career-dev-staging`은 개발 서버의 이름이며, 지난 지표와
이어지도록 옛 이름을 그대로 쓴다. host 지표와 규칙은 앱 env와 분리하며
`career-monitor`의 기존 80% 규칙은 유지한다. 기존 Discord receiver와 10분 반복
정책을 사용하고 `instance`별로 통지를 분리한다.

호스트 디스크 규칙은 No Data와 쿼리 오류에 KeepLast를 적용한다. 직전 상태와
Pending 시작 시각을 유지하며 측정 실패를 디스크 초과나 복구로 취급하지 않는다.
미측정 메시지는 `측정 불가`로 표시한다. Pending 누락 구간도 경과 시간에 포함되고
수집 실패 자체의 별도 통지는 없으므로 alert instance 상태 사유와 시계열 최신
시각을 확인한다. 로컬 합성 장애, 복구 검증과 실제 서버 반영 및 Discord 수신은
구분한다.

CF-158에서 기존 일반 로그를 유지하며 상태 코드별 3xx/4xx/5xx 추이, 서버 오류,
API별 지연 기준 초과와 외부 실패 로그를 추가했다. 지연 기준은 분석 20초,
interaction 5초, 기타 API 2초 초과이며 Actuator를 제외한다.
외부 성공 P95는 provider, operation별 15분 이동 구간으로 계산하고 결과별 건수와
표본 상태를 함께 표시한다. 성공 0건은 데이터 없음, 20건 미만은 표본 부족이다.
100ms~60초 히스토그램과 기존 5초, 20초 SLO 버킷을 사용한다.
상태 코드와 requestId 연결은 환경과 시간을 보존한다. 관련 로그는 다른 필터를
해제하고 시간순으로 조회한다. 빈 선택은 조회하지 않으며 신규 로그는 최대 500줄이다.
최근 30초 scrape 상태는 Loki 전송 정상의 근거가 아니다. 빈 결과, 쿼리 오류와
API_RESULT 파싱 실패를 구분하고 기존 알림과 timeout은 유지한다.

CF-207에서 공용 MongoDB 자원을 한 번 수집하고 앱 풀은 환경, 인스턴스,
풀별로, 호출은 환경, 인스턴스, 작업별로 구분한다. 명령 왕복, 전체 호출,
서버 로그의 내부 시간은 다른 관측 범위다. DB 로그는 허용 필드만 전송하며
HTTP requestId와 드라이버 ID를 구분한다. 명령 시작 시 저장한 요청 문맥을
비동기 완료 로그에 사용한다. 서버 로그와 앱 요청의 일대일 연결을 보장하지 않는다.

DB 관측에서 수집 누락과 낮은 표본은 복구 근거가 아니다. 격리 시험에서 짧은
중앙 단절의 로그는 재전송됐지만 단절 중 수집기를 재시작하면 일부 로그가
로컬 파일에만 남는 경계를 관찰했다. 영속 WAL이 무유실을 보장하지 않는다.
실제 배포와 Discord 수신, 운영 부하 및 보존 검증은 사람 담당이다.
중앙 모니터링 중단에 대비한 독립 외부 감시는 이번 변경에 포함하지 않는다.

CF-440에서 DB 호스트의 MongoDB 백업 결과 `career_mongo_backup_*`를 host-state textfile 폴더로 내보낸다. 마지막 성공 8시간 초과는 warning, 14시간 초과는 critical, 마지막 시도 실패는 warning으로 `career-db-discord`에 알린다. 경과는 24시간 안의 마지막 보고값으로 계산하고, 메트릭이 한 번도 없으면 기대 시작 시각부터 누락으로 세므로 첫 백업 뒤 규칙을 반영한다. 백업과 복구 자체는 [MongoDB 백업과 복구](mongodb-backup-recovery.md)를 따른다.

CF-526에서 2026-12-02 운영진 nginx 취약점 공지에 따라 수집 진입 `ingest`를 `nginx:1.30.8-alpine` digest로 바꿨다. 서버는 같은 날 `ingest`만 다시 만들었고 포트와 수집, 알림이 정상인 것을 확인했다. 계약 테스트는 명시적 패치 버전과 1.30.8 이상을 요구한다. CF-558부터 모니터링 서버는 `compose.yaml` 하나를 `--profile tracing`으로 실행한다. 그 전에는 `compose.tracing.yaml`과 `loadtest-scp/compose.loadtest.yaml`을 더한 조합이었다. 서비스를 다시 만들기 전에 컨테이너 라벨로 실제 조합을 확인한다. digest 고정 이미지는 `pull`만으로 바뀌지 않으며 교체 순서는 모니터링 README의 고정 이미지 교체 절을 따른다. 서버 접속과 OS 업데이트는 [앱 서버 접속과 OS 보안 업데이트](app-host-maintenance.md)를 따른다.

## 변경 이유

기존 health와 Docker 로그 회전만으로 제공되지 않았던 중앙 관측 경로를 추가했다.
난수 요청 ID와 비식별 로그 경계, 초기 scrape의 계수 한계, 컨테이너 교체 뒤
DNS 재조회 복구를 승인된 근거로 기록했다. 기존 배포 Runbook은 대체하지 않는다.
CF-144에서 앱 호스트의 디스크 고갈을 독립적으로 감시하도록 범위를 추가하고,
측정 실패만으로 잘못된 장애나 복구 통지를 만들지 않는 정책을 기록했다.
CF-151에서 개발과 스테이징이 함께 쓰던 서버의 기존 규칙 UID를 유지하며 임계값을 95%로 조정했다.
prod 90%와 monitor 80%, 기존 지속 시간과 통지 정책은 유지한다. 95%는 남은
공간이 적어 이미지 다운로드와 로그 증가에 대응할 여유가 줄어든다.

CF-154에서 조회 사용자의 SSH 없는 조회를 위해 HTTP 진입점을 추가하고, 수집 인증과 UI
인증 적용 범위를 분리했다. 수동 반영, 복구 절차와 로컬 검증 경계를 함께 기록했다.

CF-158에서 개별 로그 확인을 줄이기 위해 조건이 적용된 패널과 요청 연결을 추가했다.
P95 표본과 수집 상태의 해석 한계를 함께 기록했다.

CF-207에서 공용 DB와 환경별 앱의 관측 범위를 분리하고, 로그 정제와 요청
문맥 전파 및 수집 단절의 유실 경계를 기록했다. 기존 알림과 보존 정책은 유지한다.

CF-440에서 백업이 주기를 넘겨 없거나 마지막 시도가 실패한 상태를 사람이 보지 않아도 알 수 있도록 백업 알림을 기존 DB 알림 경로에 더했다. 주기 6시간에 2시간 여유를 둔 기준과 첫 반영 순서를 함께 기록했다.

CF-526에서 취약 버전 nginx가 다음 반영 때 되살아나지 않도록 저장소 이미지를 서버와 맞추고 부동 태그를 금지했다. 공지의 `pull` 절차가 digest 고정 구성에서는 효과가 없고, 서버가 저장소와 다른 compose 조합으로 떠 있어 다시 만들 때 트레이스 포트가 빠질 수 있다는 점을 함께 기록했다.

CF-558에서 없어진 스테이징 서버를 감시하던 규칙 19개와 대시보드 선택, 수집 설정을 뺐다. 모니터링 서버의 설정 파일 43개 중 30개가 저장소와 달라져 있어, 원인마다 맞는 쪽으로 저장소를 고치고 비교 명령을 더했다.
