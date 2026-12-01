# 요청 묶음과 로그·메트릭·트레이스 연결

> Topic: request-trace-correlation
> Status: Current
> Current: [현재 근거](../../raw/issues/CF-521/documents/request-trace-correlation.md)
> History: [근거 1](../../raw/issues/CF-521/documents/request-trace-correlation.md)
> Updated: 2026-12-02

## 현재 상태

자동기입 한 번의 분석 요청은 확장 프로그램이 만드는 `fillId`로 묶고, 로그에는 `fillId`와 trace ID를 함께 남긴다.
트레이스는 전량 수집하며 Grafana에서 로그 → 트레이스, 메트릭 견본 → 트레이스로 이동한다.
메트릭은 Micrometer, 로그는 Docker 로그 경로를 유지하고 OpenTelemetry는 트레이스에만 쓴다.
내부 구간은 agent.properties의 메서드 목록으로 계측하고 테스트가 목록과 소스의 일치를 검사한다.

## 변경 이유

요청마다 새 `requestId`만 있어 자동기입 한 번을 한꺼번에 조회할 수 없었고, 로그와 메트릭에서 해당 요청의
트레이스로 갈 방법이 없었다. 서비스 구간은 칸 분석 API에만, 모델 호출 구간은 어디에도 계측이 없었다.
