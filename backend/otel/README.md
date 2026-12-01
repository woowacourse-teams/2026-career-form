# OpenTelemetry Java agent

2.32.0 release의 JAR을 이미지 빌드 단계에서 받아 SHA256 검증 후 runtime에 복사한다.
다운로드 또는 체크섬 검증 실패 시 이미지 빌드도 실패한다. JAR 자체는 Git에 저장하지 않는다.

- 배포와 검증: [트레이스 운영](../../infra/monitoring/tempo/README.md)
- 원본: https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/tag/v2.32.0
- 설정: https://opentelemetry.io/docs/zero-code/java/agent/configuration/
- 선택 계측: https://opentelemetry.io/docs/zero-code/java/agent/instrumentation/
- 수집 정제: https://grafana.com/docs/alloy/latest/reference/components/otelcol/otelcol.processor.transform/

버전 변경 시 checksum, 실제 MongoDB/HTTP/메서드 span 생성, 정제 후 속성과
오류/지연 탐색을 함께 재검증한다. 기본 disabled, 활성화하면 모든 요청을 수집한다(`always_on`).

요청 헤더는 `X-Career-Form-Fill-Id` 하나만 캡처한다. 자동기입 한 번의 요청을 묶는
무작위 식별자이며 중앙 Alloy가 UUID 형식만 `fillId` 속성으로 남긴다. 다른 헤더를 추가하지 않는다.
로그 패턴의 `traceId`는 agent가 로그 이벤트에 넣는 `trace_id`다. agent가 꺼져 있으면 `none`이다.
이 값은 로그를 찍는 순간에만 주입되므로 코드에서 `MDC.get("trace_id")`로 읽을 수 없다.
메트릭 견본은 `opentelemetry-api`의 현재 span에서 trace ID를 읽는다(`ExemplarSpanContextConfiguration`).
agent가 이 API를 자신의 tracer에 연결하며, API 버전은 Spring Boot가 관리하는 버전을 따른다.
