# 요청 묶음 식별자와 로그·메트릭·트레이스 연결

메트릭은 Micrometer, 로그는 Docker 로그 경로를 유지하고 OpenTelemetry는 트레이스에만 쓴다.
세 신호는 식별자와 Grafana 링크로 연결한다.

## 자동기입 한 번의 요청 묶음 (`fillId`)

- 확장 프로그램이 자동기입 실행마다 UUID인 `fillId`를 만들고 그 실행의 모든 분석 요청에
  `X-Career-Form-Fill-Id` 헤더로 보낸다.
- 품질 수집의 실행 키와 분리된 값이다. 로그와 span 속성에만 쓰고 메트릭 라벨에는 넣지 않는다.
- 백엔드는 소문자 UUID 형식만 로그에 남기고, 틀리거나 없으면 `none`으로 기록한 채 요청을 처리한다.

## span 속성과 Alloy 허용 목록

- OTel Java agent의 요청 헤더 캡처 속성(`http.request.header.<이름>`)은 문자열 배열이다.
- 중앙 Alloy는 `IsList`와 `Len`으로 확인한 뒤 첫 값을 꺼내 UUID 형식을 검증하고,
  `keep_keys` 허용 목록에 넣은 이름(`fillId`)만 Tempo에 남긴다.
- 허용 목록에 없는 새 span 속성은 지워진다.

## 로그의 trace ID

- agent는 로그 이벤트에 `trace_id`를 주입한다. 로그 패턴의 `%X{trace_id}`로 남기며 agent가 꺼져 있으면 `none`이다.
- 이 값은 로그를 찍는 순간에만 주입되므로 코드에서 `MDC.get`으로는 읽을 수 없다.
- Grafana Loki 데이터소스의 derived field가 로그 문자열에서 `traceId`와 `fillId`를 정규식으로 뽑아 Tempo로 연결한다.

## 표본과 `/actuator` 제외

- 요청량이 적어 `always_on`으로 전량 수집한다.
- 호스트 환경 파일의 `OTEL_TRACES_SAMPLER`와 `OTEL_TRACES_SAMPLER_ARG`는 이미지의 agent.properties보다 우선한다.
  표본 설정을 바꿀 때는 운영자가 환경 파일에서 두 값을 지우고 백엔드를 recreate한다.
- agent 2.32.0의 속성 설정에는 HTTP 서버 경로 제외 옵션이 없다. 선언형 YAML의 `rule_based_routing` 샘플러만 가능하다.
- `/actuator` 요청은 Alloy filter에서 `url.path`로 HTTP span만 버린다. 그 요청의 DB 자식 span은 부모 없이 남는다.

## 메트릭 견본(exemplar)

- 메트릭에서 트레이스로 이동은 OTel 전면 전환 없이 견본으로 구현한다.
- 백엔드는 `opentelemetry-api`의 현재 span을 Prometheus `SpanContext` 빈으로 Micrometer에 넘긴다.
  agent가 꺼져 있으면 견본 없이 동작한다.
- Alloy는 OpenMetrics 형식으로 수집하고, Prometheus는 `exemplar-storage` 기능과 `max_exemplars` 10000으로 저장하며,
  Grafana Prometheus 데이터소스가 `trace_id`를 Tempo로 연결한다.
- 요청 처리 중 기록되는 응답 시간과 MongoDB 메트릭에 견본이 붙는다.
- 견본은 구간마다 하나만 유지되고 같은 구간에서는 7초 뒤에야 바뀐다. Grafana는 가까운 점을 줄여 그리고
  세로축 밖의 견본은 표시하지 않으므로 그래프의 점은 저장된 견본의 일부다.

## 내부 구간 계측

- 트레이스 내부 구간은 agent.properties의 `otel.instrumentation.methods.include`에 클래스와 메서드 이름으로 적는다.
- private과 static 메서드도 계측되고 가상 스레드 실행기로 넘어간 작업도 같은 trace로 이어진다.
- 이름 문자열이라 리팩터링으로 이름이 바뀌면 span이 사라진다. `infra/tests/test_tracing.py`가 목록의 모든 메서드가
  소스에 있는지 검사한다.
- 자동기입 분석 API 다섯 개의 서비스 진입, `FormAnalysisRouter`의 `route`와 `routeGeneric`,
  범용 칸 분석의 `ChoiceFieldResolver`(`resolve`, `resolveSection`, `call`), 공급자 호출 `JevClient`(`choose`, `answer`)를 계측한다.
- 모든 모델 호출은 `JevClient`를 지나며 429 재시도와 대기가 그 span 안에 들어간다.
- `resolveSection`이 자식 없이 끝나면 섹션 답 캐시 적중이고, `call`과 `JevClient`의 차이가 동시 호출 허가 대기다.
- 모델 경로 span은 모델이 켜진 환경에서만 생겨 로컬 통합 검증으로 확인할 수 없다.
