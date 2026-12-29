# CF-537 AI 호출 모듈과 자동 구성 스타터

> Issue: [CF-537](https://github.com/woowacourse-teams/2026-career-form/issues/537)
> Collected: 2026-12-07
> Source-Revision: e129bcbc

승인 후보 원문은 [승인 후보 스냅샷](approved-candidates.md)에 있다. 이 문서는 후보를 주제별로 묶어 정리한다.

## 모듈 경계

AI 호출 코드는 두 Gradle 모듈로 나뉘었다.

- `backend/careerform-ai` (`com.careerform.ai`): 모델 포트(`ChoiceModel`, `StructuredOutputModel`), JEV·OpenAI 클라이언트, 호출 정책(`ConcurrencyLimitedChoiceModel`, `TokenLimitSplitter`, `ChoiceAnswerCache`, `RetryPolicy`), 호출 기록(`ModelCall`, `ModelCallRecording`).
- `backend/careerform-ai-spring-boot-starter` (`com.careerform.ai.autoconfigure`): `JevAutoConfiguration`, `OpenAiAutoConfiguration`.

모듈은 `formanalysis`, `evaluation`, `profileimport`, `monitoring`을 import하지 않는다. 지표와 추적은 앱이 구현하는 훅으로 받는다: `ModelCallObserver`(지표·로컬 진단), `JevCallTracing`, `OpenAiCallTracing`(LangSmith 추적). 훅이 없으면 `NONE`을 쓴다.

자동 구성은 `career-form.ai.jev.enabled`, `career-form.ai.openai.enabled`로 켠다. 앱의 `AnalysisProviderEnvironment`가 공급자 선택 설정으로 이 값을 채우므로 빈이 생기는 조건은 분리 전과 같다.

## 빌드

백엔드 Gradle 스크립트는 Groovy DSL로 통일했다. Spring AI BOM은 `careerform-ai`만 정하고 `api(platform)`으로 내보낸다. Spring Boot BOM은 모듈 빌드에만 쓰고 내보내지 않는다.

## 공급자 한도

클라이언트 상수는 공식 문서에 있는 값만 둔다.

- JEV: 질문당 선택지 255개, 요청 본문 32 MiB.
- OpenAI: 구조화 출력 스키마 전체 enum 값 1,000개.

응답 크기, 대기 시간, 재시도처럼 공식이 아닌 값은 설정으로 받는다. JEV `error_type`과 OpenAI `context_length_exceeded`는 공식 문서에 없고 실제 응답 모양에 기댄다.

## 호출 기록

호출 하나의 기록은 `ModelCall`이 맡는다. 클라이언트는 보내고 받은 사실만 알리고, 닫을 때 `ModelCall`이 HTTP 시도 → 지표 → 추적 순서로 한 번만 남긴다. JEV와 OpenAI 두 클라이언트가 같이 쓴다. 추적 훅은 실패해도 한 번 닫혀야 하고 예외를 던지면 안 된다. 이 규칙이 깨져 JEV 답 추적이 LangSmith 추적 자리를 새게 한 적이 있다.

## 429 재시도

429 재시도는 `RetryPolicy`로 받는다. JEV는 스타터 설정 `rate-limit-strategy`(`fixed`, `linear`, `exponential`, `exponential-jitter`)와 `honor-retry-after`로 고르고, 앱이 `jevRateLimitRetry` 빈을 내면 그것을 쓴다. 기본은 2회, 500ms부터의 지수 백오프이고 `Retry-After`는 무시한다.

아직 없는 것: OpenAI 결제 계열 429 구분, JEV 529 재시도, OpenAI 객관식 클라이언트의 `Retry-After` 읽기.

## 배포 지문

개발 배포의 `CAREER_FORM_ADAPTER_DIGEST`는 #530 이후 빈 값이었다. 이제 `backend/careerform-ai` 트리 해시로 채우고, 비면 배포가 실패한다.

## 로컬 검증

`verify.py`의 compose 계약 테스트는 Docker Compose가 `--no-env-resolution`을 지원해야 통과하고 v2.31에서는 실패한다. 인프라 테스트 대부분은 Docker 데몬이 켜져 있어야 돌아간다.
