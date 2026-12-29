# AI 호출 계층과 공급자 요청 본문 비교

> Topic: ai-provider-call-layer
> Status: Current
> Current: [CF-551 명시적 폴백과 서킷 브레이커](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)
> History: [근거 1](../../raw/issues/CF-530/documents/form-analysis-structure.md); [CF-537 AI 호출 모듈과 자동 구성 스타터](../../raw/issues/CF-537/documents/ai-module-split.md); [CF-552 답 캐시의 소유 위치](../../raw/issues/CF-552/documents/answer-cache-ownership.md); [CF-551 명시적 폴백과 서킷 브레이커](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)
> Updated: 2026-12-16

## 현재 상태

서비스는 형식별 분석기(`Choice*Analyzer`, `StructuredInteractionAnalyzer`)를 거치고, 분석기는 모델 포트
(`ChoiceModel`, `StructuredOutputModel`)만 안다. 공급자는 `AnalysisProvider` 묶음으로 `AnalysisProviderRegistry`에서
설정 이름으로 고른다.

모델 포트, 공급자 클라이언트(JEV, OpenAI, Decider), 호출 정책(토큰 초과 시 반분, 재시도 규칙)은 앱의 `com.careerform.ai`
패키지에 있다. 이 패키지는 앱의 다른 패키지를 import하지 않고 지표·추적은 훅(`ModelCallObserver`, `JevCallTracing`,
`OpenAiCallTracing`)으로 받는다. 컴파일로 강제되지 않으므로 리뷰로 지킨다. 답 캐시(`ChoiceAnswerCache`)는 찾기와 넣기를
분석기가 직접 하므로 `formanalysis.ai.analyzer.choice`에 있다([CF-552 근거](../../raw/issues/CF-552/documents/answer-cache-ownership.md)).
자동 구성 스위치(`career-form.ai.jev.enabled`, `career-form.ai.openai.enabled`)는 `AnalysisProviderEnvironment`가
공급자 선택으로 채운다.

공급자 클라이언트는 한 번만 보내고, 실패를 공통 분류(`FailureKind`)와 대기 힌트를 담은 `ModelCallFailedException`으로
올린다. 재시도·폴백·서킷은 상태 코드를 다시 해석하지 않고 이 분류만 본다. 입력 토큰 초과는 `TokenLimitExceededException`으로
따로 알린다.

| 분류 | 예 | 재시도 | 폴백 | 서킷 집계 |
|---|---|---|---|---|
| `PROVIDER_REJECTED` | 529, 5xx | 한다 | 한다 | 센다 |
| `PROVIDER_UNREACHABLE` | 시간 초과, 연결 실패 | 안 한다 | 한다 | 센다 |
| `RATE_LIMITED` | 429 | 한다 | 한다 | 안 센다 |
| `ACCOUNT` | 401, OpenAI 결제 429 | 안 한다 | 한다 | 센다 |
| `BAD_REQUEST` | 그 밖의 4xx(413 포함), 응답 해석 실패 | 안 한다 | 안 한다 | 안 센다 |

범용 분석은 `JevCircuitModel`을 거쳐 JEV를 부르고, 폴백을 켠 환경에서는 `DeciderFallbackModel`이 이어받는다. 둘 다
`@Retry`가 바깥, `@CircuitBreaker`가 안쪽이라 서킷은 공급자에 보낸 시도를 하나씩 센다. 스프링 프록시로 동작하므로 주입받은
빈으로 불러야 걸린다. 평가 실행은 빈을 거치지 않아 같은 재시도 규칙을 코드(`RetryingChoiceModel`)로 씌우고 서킷은 없다.
폴백 모델이 답한 섹션은 답 캐시에 저장하지 않는다. 폴백 조건, 서킷 값과 근거는 [CF-551 근거](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)를 따른다.

요청 전체 시한은 분석기의 `TimeBudget`이 건다(섹션 분류 7초, 버튼·선택 결정 7초, 칸 매핑 15초). 응답 제한은 JEV 2초,
Decider 3초다. 전체 시한이 응답 제한(폴백을 켜면 둘의 합)보다 짧으면 기동하지 않는다. 폴백 모델이나 응답 제한을 바꾸면 느린 호출 기준과
전체 시한을 함께 다시 본다.

호출 하나의 기록은 `ModelCall`이 HTTP 시도 → 지표 → 추적 순서로 한 번만 닫는다. 추적 훅은 실패해도 한 번 닫혀야 하고
예외를 던지면 안 된다. 클라이언트 상수는 공식 문서에 있는 한도(JEV 선택지 255개·요청 본문 32 MiB, OpenAI enum
1,000개)만 두고 응답 크기·대기 시간은 설정으로 받는다. 재시도 횟수와 서킷 값은 `application.yml`의 `resilience4j.*`에
있다. 공급자가 알려 준 대기 시간이 1초 이하면 그만큼 쉬고, 1초를 넘으면 다시 보내지 않으며, 없으면 0.5초부터 두 배씩
위아래 25%로 흔들어 쉰다. 폴백 호출은 LangSmith 추적에 남지 않고 호출 지표와 `MODEL_FALLBACK` 로그로 본다.

Spring AI는 OpenAI 상호작용 판정 한 곳에서만 쓰고, 실제로 덜어낸 일은 출력 record에서 OpenAI strict 응답 스키마를
만드는 일이다. JEV와 선택지 형식의 OpenAI 호출은 Java `HttpClient`로 직접 부른다. 병렬 요청 전체 시한은 Spring AI가
제공하지 않아 우리 코드가 맡는다. Spring AI 버전은 `backend/build.gradle`이 정한다.

공급자 요청 본문은 develop에서 뽑은 정답과 비교해 고정한다. JEV 선택지 맵은 JVM마다 키 순서가 달라질 수 있어
객체 키 순서만 무시하고 배열 순서는 그대로 본다.

## 변경 이유

CF-530에서 구조를 옮기는 동안 공급자 요청이 바뀌지 않았음을 보이려고 비교 테스트를 만들었고, Spring AI를 계속
쓸지 판단하려고 실제 사용 범위를 정리했다. CF-537에서 AI 호출 코드를 다른 서비스도 쓸 수 있게 모듈과 스타터로
꺼냈고, 공식 근거가 없는 한도 상수를 설정으로 옮기고 흩어진 호출 기록을 `ModelCall`로 모았다. CF-552에서 CF-537 때
호출 정책과 함께 모듈로 넘어갔던 답 캐시를 앱으로 되돌렸다. 앱이 직접 조종하는 저장소라 모듈이 덜어 주는 일이 없었고
모듈이 Caffeine을 밖으로 내보내야 했기 때문이다. CF-551에서 JEV 장애에 대비해 공통 실패 분류, 재시도, 서킷, 폴백을
넣으면서 모듈과 스타터를 앱으로 합쳤다. 쓰는 곳이 앱 하나뿐이라 부품마다 어느 쪽에 둘지 정하는 비용만 남았기 때문이다.
