# 부하테스트 대시보드

기존 모니터링 서버의 Grafana에 `부하테스트` 폴더를 provisioning합니다.
추가 Grafana 서버나 exporter는 필요하지 않으며 기존 Prometheus 데이터를 사용합니다.

- 서버 상태: `/d/cf-loadtest-server`
- DB 상태: `/d/cf-loadtest-db`

환경은 prod 하나, 조회 범위는 최근 30분, 갱신은 30초입니다.
상단 링크는 환경 변수와 시간 범위를 유지합니다. 부하 실행 전후를 포함해 절대 시간 범위를 선택하면 비교하기 좋습니다.
서버는 부하 시험용 서버(`career-loadtest-*`)에서 고릅니다. 부하 시험 지표에는
`deployment="loadtest"`가 붙고, 평소 알림 규칙과 대시보드는 이 지표를 뺍니다.
DB 지연 분위수는 5분 구간을 사용하며 P50/P95/P99 모두 표본 20개 이상에서 표시합니다.
데이터 없음은 0이나 정상 상태가 아닙니다. 수집 문제는 기존 모니터링 대시보드에서 확인하세요.

배포 담당자는 compose.yaml, dashboards.yaml과 이 디렉터리를 함께 반영하고
모니터링 운영 문서의 "설정을 바꾸는 순서"로 Grafana 컨테이너를 재생성해야 새 bind mount가 적용됩니다.
JSON은 UI Import로도 사용할 수 있습니다. 데이터소스 UID는 prometheus입니다.
두 대시보드는 실제 서버에서 쓰던 파일을 그대로 옮긴 것입니다.
