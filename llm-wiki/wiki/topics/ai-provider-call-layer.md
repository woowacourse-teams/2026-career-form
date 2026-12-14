# AI 호출 계층과 공급자 요청 본문 비교

> Topic: ai-provider-call-layer
> Status: Current
> Current: [CF-552 답 캐시의 소유 위치](../../raw/issues/CF-552/documents/answer-cache-ownership.md)
> History: [근거 1](../../raw/issues/CF-530/documents/form-analysis-structure.md); [CF-537 AI 호출 모듈과 자동 구성 스타터](../../raw/issues/CF-537/documents/ai-module-split.md); [CF-552 답 캐시의 소유 위치](../../raw/issues/CF-552/documents/answer-cache-ownership.md)
> Updated: 2026-12-14

## 현재 상태

서비스는 형식별 분석기(`Choice*Analyzer`, `StructuredInteractionAnalyzer`)를 거치고, 분석기는 모델 포트
(`ChoiceModel`, `StructuredOutputModel`)만 안다. 공급자는 `AnalysisProvider` 묶음으로 `AnalysisProviderRegistry`에서
설정 이름으로 고른다.

모델 포트, JEV·OpenAI 클라이언트, 호출 정책(동시 호출 제한, 토큰 초과 시 반분, 429 재시도)은
`backend/careerform-ai` 모듈에, 자동 구성은 `backend/careerform-ai-spring-boot-starter`에 있다. 모듈의 호출 정책에는
앱이 존재를 몰라도 되는 호출의 뒷일만 둔다. 답 캐시(`ChoiceAnswerCache`)는 캐시 단위가 섹션이고 찾기와 넣기를
분석기가 직접 하므로 앱의 `formanalysis.ai.analyzer.choice`에 있고, 모듈은 Caffeine에 기대지 않는다
([CF-552 근거](../../raw/issues/CF-552/documents/answer-cache-ownership.md)). 모듈은 앱 패키지를
import하지 않고 지표·추적은 앱이 구현하는 훅(`ModelCallObserver`, `JevCallTracing`, `OpenAiCallTracing`)으로 받는다.
자동 구성 스위치(`career-form.ai.jev.enabled`, `career-form.ai.openai.enabled`)는 앱의 `AnalysisProviderEnvironment`가
공급자 선택으로 채운다([CF-537 근거](../../raw/issues/CF-537/documents/ai-module-split.md)).

호출 하나의 기록은 `ModelCall`이 HTTP 시도 → 지표 → 추적 순서로 한 번만 닫는다. 추적 훅은 실패해도 한 번 닫혀야 하고
예외를 던지면 안 된다. 클라이언트 상수는 공식 문서에 있는 한도(JEV 선택지 255개·요청 본문 32 MiB, OpenAI enum
1,000개)만 두고 응답 크기·대기 시간·재시도는 설정으로 받는다. 429 재시도는 `RetryPolicy`로 받고, JEV는 스타터 설정
`rate-limit-strategy`, `honor-retry-after`로 고른다. OpenAI 결제 계열 429 구분, JEV 529 재시도, OpenAI 객관식
`Retry-After`는 아직 없다.

Spring AI는 OpenAI 상호작용 판정 한 곳에서만 쓰고, 실제로 덜어낸 일은 출력 record에서 OpenAI strict 응답 스키마를
만드는 일이다. JEV와 선택지 형식의 OpenAI 호출은 Java `HttpClient`로 직접 부른다. 병렬 요청 전체 시한은 Spring AI가
제공하지 않아 우리 코드가 맡아야 한다. Spring AI 버전은 `careerform-ai`가 정해 앱에 내보낸다.

공급자 요청 본문은 develop에서 뽑은 정답과 비교해 고정한다. JEV 선택지 맵은 JVM마다 키 순서가 달라질 수 있어
객체 키 순서만 무시하고 배열 순서는 그대로 본다.

## 변경 이유

CF-530에서 구조를 옮기는 동안 공급자 요청이 바뀌지 않았음을 보이려고 비교 테스트를 만들었고, Spring AI를 계속
쓸지 판단하려고 실제 사용 범위를 정리했다. CF-537에서 AI 호출 코드를 다른 서비스도 쓸 수 있게 모듈과 스타터로
꺼냈고, 공식 근거가 없는 한도 상수를 설정으로 옮기고 흩어진 호출 기록을 `ModelCall`로 모았다. CF-552에서 CF-537 때
호출 정책과 함께 모듈로 넘어갔던 답 캐시를 앱으로 되돌렸다. 앱이 직접 조종하는 저장소라 모듈이 덜어 주는 일이 없었고
모듈이 Caffeine을 밖으로 내보내야 했기 때문이다.
