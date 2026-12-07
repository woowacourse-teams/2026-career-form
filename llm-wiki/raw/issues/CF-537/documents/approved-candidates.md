# CF-537 승인 후보 스냅샷

> Issue: [CF-537](https://github.com/woowacourse-teams/2026-career-form/issues/537)
> Collected: 2026-12-07
> Approval-Digest: fc178691040e0de1b59801008aa0c0be6cc650b76984b56e06c80a5cc8d9aa2a

작업 중 모은 후보 여덟 개의 원문이다. 사람이 2026-12-07 "전부 승인"으로 확정했다.

1. AI 호출 코드는 backend/careerform-ai(모델 포트, JEV·OpenAI 클라이언트, 호출 정책)와 backend/careerform-ai-spring-boot-starter(자동 구성)로 나뉘었다. 모듈은 formanalysis·evaluation·profileimport·monitoring을 import하지 않고, 지표·추적은 앱이 구현하는 훅(ModelCallObserver, JevCallTracing, OpenAiCallTracing)으로 받는다.
2. 자동 구성은 career-form.ai.jev.enabled와 career-form.ai.openai.enabled로 켜고, 앱의 AnalysisProviderEnvironment가 공급자 선택 설정으로 이 값을 채워 빈이 생기는 조건은 분리 전과 같다.
3. 백엔드 Gradle 스크립트는 Groovy DSL로 통일했다. Spring AI BOM은 careerform-ai만 정하고 api(platform)으로 내보내며, Spring Boot BOM은 모듈 빌드에만 쓰고 내보내지 않는다.
4. 공급자 클라이언트 상수는 공식 문서에 있는 값만 둔다(JEV 질문당 선택지 255개·요청 본문 32 MiB, OpenAI 구조화 출력 enum 1,000개). 응답 크기·대기 시간·재시도처럼 공식이 아닌 값은 설정으로 받는다. JEV error_type과 OpenAI context_length_exceeded는 공식 문서에 없고 실제 응답 모양에 기댄다.
5. 호출 하나의 기록은 ModelCall이 HTTP 시도 → 지표 → 추적 순서로 한 번만 닫고 JEV·OpenAI 클라이언트가 같이 쓴다. 추적 훅은 실패해도 한 번 닫혀야 하고 예외를 던지면 안 된다. 이 규칙이 깨져 JEV 답 추적이 LangSmith 추적 자리를 새게 한 적이 있다.
6. 429 재시도는 RetryPolicy로 받는다. JEV는 스타터 설정 rate-limit-strategy(fixed, linear, exponential, exponential-jitter)와 honor-retry-after로 고르고, 앱이 jevRateLimitRetry 빈을 내면 그것을 쓴다. OpenAI 결제 계열 429 구분, JEV 529 재시도, OpenAI 객관식 Retry-After는 아직 없다.
7. 개발 배포의 CAREER_FORM_ADAPTER_DIGEST는 #530 이후 빈 값이었고, 이제 backend/careerform-ai 트리 해시로 채우며 비면 배포가 실패한다.
8. verify.py의 compose 계약 테스트는 Docker Compose가 --no-env-resolution을 지원해야 통과하고 v2.31에서는 실패한다. 인프라 테스트 대부분은 Docker 데몬이 켜져 있어야 돌아간다.
