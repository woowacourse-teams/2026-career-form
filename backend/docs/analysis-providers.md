# CF-98 분석 공급자와 실행 인계

2026-09-22 구현 인계 당시에는 빌드와 실행 검증을 수행하지 않았다.
2026-09-23 후속 작업에서 로컬 OpenAI 구성의 실제 설치 확장으로 세 검색 표면의 입력과
동일값 재실행을 확인했다. 결과와 미검증 범위는
[실제 확장 실행 확인](analysis-provider-verification.md)에 기록했다.
Jev 및 실제 채용 사이트의 최신 빌드 검증은 남아 있으며, Issue 전체 인수 완료 기록은 아니다.

## 공급자 선택

`FieldMappingResolver`와 `PreparationResolver`에는 AI 구현을 두지 않는다. 정책이 없는 화면의
준비·필드 분석은 `LLM_UNAVAILABLE`로 답하고, 그 화면은 범용 분석 API가 맡는다.
범용 분석 세 가지는 서비스가 인터페이스 하나씩만 안다.

| 분석 | 인터페이스 | 고르는 설정 |
| --- | --- | --- |
| 섹션 분류 | `SectionAnalyzer` | `career-form.analysis.section-provider` (기본 `jev`) |
| 범용 칸 분석 | `FieldAnalyzer` | `career-form.analysis.field-provider` (기본 `jev`) |
| 버튼·선택지 결정 | `InteractionAnalyzer` | `provider`, 역할별로 나누면 `search-provider`·`calendar-provider` |

모델마다 `AnalysisProvider` 구현 빈 하나(`JevAnalysisProvider`, `OpenAiAnalysisProvider`)가 자기가 제공하는 분석을 내놓고,
`AnalysisProviderRegistry`가 모델 이름으로 모은다. 설정의 이름으로 등록부에서 구현을 꺼낸다. 버튼·선택지 결정에서
검색과 달력 공급자가 다르면 `RoleRoutedInteractionAnalyzer`가 역할별로 나눠 맡긴다.
분석 구현은 묻는 형식으로 나누고, 공급자는 그 형식의 모델 포트 구현으로 갈아 끼운다.

| 층 | 객관식 형식 | 구조화 출력 형식 |
| --- | --- | --- |
| 무엇을 물을지 | `Choice*Analyzer` | `StructuredInteractionAnalyzer` |
| 어떤 형식으로 | `ChoiceModel` | `StructuredOutputModel` |
| 누구에게 | `JevChoiceModel`, `OpenAiChoiceModel`(평가 전용) | `OpenAiClient` |

분석 구현과 모델 포트는 형식 이름, 포트 구현과 모델 묶음은 공급자 이름을 쓴다.
모델 포트, 포트 구현(클라이언트), 호출 정책(토큰 초과 반분, 재시도 규칙)은 `com.careerform.ai` 패키지에 있다.
모델의 답을 저장해 다시 쓰는 캐시는 없다. 범용 칸 매칭은 사람이 확인한 사이트 정책이 정한 칸을 모델에 묻지 않으며,
그 흐름은 [범용 칸 매칭 결과의 사람 검토와 사이트 정책](field-review-policy.md)에 있다. 클라이언트 빈은
`com.careerform.ai.autoconfigure`의 자동 구성(`JevAutoConfiguration`, `OpenAiAutoConfiguration`)이 만든다. 자동 구성은 `career-form.ai.jev.enabled`·
`career-form.ai.openai.enabled` 스위치로만 켜지고, 앱의 `AnalysisProviderEnvironment`가 공급자 선택으로 이 스위치를
채운다. 앱은 호출 기록(`ModelCallMetricsObserver`)과 폼 분석 추적(`JevCallTracer`·`OpenAiCallTracer`,
`ModelCallTracingConfiguration`)을 빈으로 내고, 자동 구성은 빈이 있으면 붙이고 없으면 기록·추적 없이 만든다.
Spring AI 버전은 `backend/build.gradle`에서 정한다.
새 모델은 `AnalysisProvider` 구현 하나와 설정값으로 추가한다. 버튼·선택지 결정에 쓸 모델이 등록부에 없으면
시작하지 않고, 섹션 분류·범용 칸 분석에 쓸 모델이 없으면 그 분석만 사용 불가로 답한다.
정적 회사 정책 라우팅은 기존 계약을 따른다. 공급자를 바꾸는 경우는 폴백 하나다. `CAREER_FORM_ANALYSIS_FALLBACK_ENABLED`를
켠 환경에서 JEV가 거절, 무응답, 한도 초과, 계정 문제로 실패했거나 서킷이 열려 있을 때만 Perplexity Decider에 넘기고
`MODEL_FALLBACK` 로그를 남긴다. 요청 오류, 입력 토큰 초과, JEV의 판단 보류는 넘기지 않는다.

| 설정 | 기본값 | 의미 |
| --- | --- | --- |
| `CAREER_FORM_ANALYSIS_ENABLED` | 미지정 | 새 공통 enable 설정 |
| `CAREER_FORM_ANALYSIS_PROVIDER` | `jev` | 상호작용 fallback 공급자 |
| `CAREER_FORM_SEARCH_PROVIDER` | 미지정 | 검색 역할 공급자, 미지정 시 기본 분석 공급자 상속 |
| `CAREER_FORM_CALENDAR_PROVIDER` | `jev` | 달력 역할 공급자 |
| `CAREER_FORM_LLM_ENABLED` | 미지정 | 기존 enable 설정 호환 |
| `OPENAI_API_KEY` | 없음 | OpenAI 선택 시 사람이 준비 |
| `CAREER_FORM_LLM_MODEL` | 기존 `gpt-5.6-luna` | OpenAI 모델 |
| `CAREER_FORM_LLM_TIMEOUT` | `30s` | OpenAI 기본 요청 timeout, `0 < timeout < 60s` |
| `CAREER_FORM_LLM_MAX_OUTPUT_TOKENS` | runtime `8192`, 예시 `2048` | OpenAI completion token 상한, 예시는 한도 상향이 아님 |
| `TYPESAFE_API_KEY` | 없음 | Jev 선택 시 사람이 준비 |
| `CAREER_FORM_JEV_MODEL` | `jev-latest` | Jev 모델 |
| `CAREER_FORM_JEV_TIMEOUT_MS` | `2000` | 호출 하나의 응답 대기 시간(ms), 1 이상 |
| `CAREER_FORM_ANALYSIS_SECTION_DEADLINE` | `7s` | 섹션 분류 요청의 전체 시한. 재시도와 폴백까지 합친 시간 |
| `CAREER_FORM_ANALYSIS_INTERACTION_DEADLINE` | `7s` | 버튼·선택 결정 요청의 전체 시한 |
| `CAREER_FORM_ANALYSIS_FIELDS_DEADLINE` | `15s` | 칸 매핑 요청의 전체 시한. 넘기면 끝난 섹션만 돌려준다 |
| `career-form.analysis.jev.connect-timeout-ms` (속성) | 미지정 | 연결 대기 시간(ms). 미지정이면 따로 두지 않음 |
| `CAREER_FORM_JEV_MAX_ATTEMPTS` | `3` | JEV에 보내는 최대 횟수(첫 시도 포함). 바로 돌아온 거절(429, 529, 5xx)에만 다시 보낸다. 폴백을 켜면 2 |
| `CAREER_FORM_JEV_SLOW_CALL` | `1500ms` | 서킷이 느린 호출로 세는 JEV 응답 시간. 폴백 모델의 속도를 기준으로 정함 |
| `CAREER_FORM_CIRCUIT_MINIMUM_CALLS` | `5` | 서킷이 판단을 시작하는 최소 호출 수. JEV와 Decider에 함께 적용 |
| `CAREER_FORM_ANALYSIS_FALLBACK_ENABLED` | `false` | JEV가 답하지 못할 때 Perplexity Decider에 같은 질문을 넘김. 개발 배포만 값을 전달한다. 켜면 `PERPLEXITY_API_KEY`가 있어야 기동한다 |
| `CAREER_FORM_DECIDER_MAX_ATTEMPTS` | `2` | 폴백 모델(Decider)에 보내는 최대 횟수 |
| `CAREER_FORM_EVALUATION_MAX_ATTEMPTS` | `3` | 평가 실행이 부르는 모델에 보내는 최대 횟수 |
| `career-form.analysis.jev.max-response-chars` (속성) | 미지정 | 응답 본문 문자 수 상한. 미지정이면 두지 않음 |
| `CAREER_FORM_JEV_MIN_CONFIDENCE` | `0.8` | 보류 기준, 정확도 보장 수치 아님 |
| `CAREER_FORM_JEV_DATA_POLICY_REVIEWED` | `false` | 실제 전송 자료·보관 정책을 사람이 확인한 뒤 설정 |

새 enable이 없으면 기존 enable을 사용한다. 둘 다 없으면 비활성이다.
둘 다 명시했는데 값이 다르면 시작에 실패한다. 알 수 없는 공급자, 누락·중복·혼합 포트도
시작에 실패한다. Jev 선택 또는 분석 비활성 상태에는 OpenAI 모델 자동 구성을 끄므로
OpenAI 키를 준비할 필요가 없다.

Jev 시작에는 키가 필요하지만 정책 확인 설정이 false이면 외부 호출은 보류한다.
기존 OpenAI 저장 옵션을 Jev의 보관 정책으로 간주하지 않는다.
실제 키나 요청 원문을 문서·Issue·로그에 기록하지 않는다.

OpenAI 기본 요청 timeout은 `CAREER_FORM_LLM_TIMEOUT`으로 제어하며 기본값은 30초다.
Spring 표준 `spring.ai.openai.timeout` 명시값이 있으면 그 값이 우선하고, 둘 중 실제
runtime 값이 `0 < timeout < 60s`를 벗어나면 값을 기록하지 않고 시작을 실패시킨다.
SDK 재시도는 실행 설정과 무관하게 0회로 유지한다. 검색 상호작용 결정은 별도 요청 예산
(`career-form.ai.openai.interaction.timeout` 기본 8s, `career-form.ai.openai.interaction.max-retries` 기본 0)을 사용한다. Jev는 redirect를 따르지 않는다.

### 배포한 서버에서 값 조정

응답 제한, 시도 횟수, 느린 호출 기준, 서킷 최소 건수, 전체 시한 세 개는 GitHub Environment 변수로 바꾼다. 두 배포
워크플로(개발, 운영)가 같은 이름으로 전달하고, 등록하지 않으면 위 기본값이 쓰인다. 변수를 바꾼 뒤 배포 워크플로를 다시 실행해야 적용된다.

전체 시한은 JEV 응답 제한(폴백을 켜면 Decider 3초를 더한 값)보다 짧을 수 없고, 짧으면 서버가 뜨지 않는다. JEV 응답 제한을
이전 값 8초로 되돌릴 때는 전체 시한 세 개를 함께 올린다. 폴백을 끈 환경은 8초 이상, 켠 환경은 11초 이상이어야 한다. 확장
프로그램은 버튼·선택 결정 요청을 8초에 끊으므로 그보다 긴 시한은 사용자에게 도움이 되지 않는다.

Jev [공식 API](https://docs.typesafe.ai/api)의 Choice 요청/응답에 맞춰
후보별 질문을 만들고, 응답 집합·선택지·확률 분포·confidence를 확인한 뒤 공통 결과로 변환한다.
Jev 클라이언트가 상수로 거는 한도는 공식 문서에 있는 질문당 선택지 255개와 요청 본문 32 MiB뿐이다.
질문 수 상한은 없다. 클라이언트는 한 번만 보내고, 다시 보내는 일은 resilience4j 재시도가 맡는다
(`resilience4j.retry.instances.jev`). 공급자가 알려 준 대기 시간이 1초 이하면 그만큼, 없으면 0.5초부터 두 배씩
위아래 25%로 흔들어 쉰다. 서비스 경로는 어노테이션으로, 평가 경로는 같은 설정을 코드로 씌운다.
OpenAI 선택 클라이언트도 상수는 공식 구조화 출력 한도인 스키마 전체 enum 값 1,000개만 둔다. 요청 본문 상한은
없고, 응답 본문 상한은 `OpenAiChoiceSettings`로 받는다. 동적 상호작용 API의 달력
요청은 별도로 wire body 16 KiB, decision당 후보 8개, 요청당 달력 후보 32개로 제한한다.
실행당 호출 4회 상한은 서버 요청 사이의 실행 identity를 전달하지 않으므로 프론트엔드가
소유한다. 자유 문장을 실행 명령으로 사용하지 않는다.

## 브라우저 실행 경계

달력 분류는 `CALENDAR_OPENER`, `CALENDAR_YEAR_TRIGGER`, `CALENDAR_YEAR_CONTROL`,
`CALENDAR_MONTH_CONTROL`, `CALENDAR_DAY_CONTROL`, `CALENDAR_NAVIGATION`,
`CALENDAR_APPLY` 역할과 유한한 `calendarStructure`만 사용한다. 구조에는 tag, activation,
ownership, unit, unitEvidence, valueShape만 포함하며 raw label, 프로필·날짜 값과 handler
source는 포함하지 않는다.

검색 표면은 동일 문서 dialog/popover, 동일 출처 iframe, 명시적으로 연결된 inline listbox다.
표면과 검색 방식(existing-options / query-only / query-and-submit)을 별도로 판정한다.

- 원래 readonly 필드와 반복 행 identity를 유지하고, 이미 같은 값이면 클릭 없이 별도 집계한다.
- 역할 후보는 로컬 안전 조건을 통과한 경우에만 분류한다. snapshot 사이 결정 캐시는 사용하지 않는다.
- 검색 결과 선택은 로컬 정확 일치로만 한다. 이전 검색 결과·중복·pagination·가상화·불명확한 전체 개수는 중단한다.
- 결과 완료는 현재 query 표시와 완료 marker, busy 전이와 내용 변경, 검증된 iframe 검색 문서 등을 사용한다.
  전체 목록은 명시적인 완료 marker 또는 전체 개수/aria-setsize로 확인해야 한다.
- native submit은 별도 동일 출처 iframe의 검색 전용 GET form에서만 허용한다.
  hidden/외부 전송 control, 다른 목적지, top/parent 이동은 허용하지 않는다.
- opener 이후 실패하면 뒤의 일반 입력까지 중단한다. 자동 닫기·되돌리기·다른 방식 재클릭은 하지 않는다.
- 회사 callback, JavaScript URL, MAIN 재실행, hidden code 직접 쓰기는 범용 경로에서 사용하지 않는다.
  기존 MAIN content-script 진입점을 제거했다.
- 현재 collector의 전체 관계를 보장하지 못하는 ShadowRoot 대상과 접근 불가 iframe은 미지원이다.
- 실제 값 반영과 검색 화면 종료를 함께 관찰한 뒤 500ms 유지 구간을 둔다.
  이는 지원서 저장·제출 성공 확인이 아니다.

run당 검색 4개/역할 provider 호출 4회, transaction당 30초/호출 2회/역할 3개,
역할당 후보 8개/transaction 후보 24개가 상한이다. DOM 관찰과 역할 호출은 단계당
최대 8초 및 남은 transaction 시간 안에서 종료한다. 준비와 쓰기는 문서별 실행 lease를 공유한다.
취소 후 늦은 응답으로 DOM 조작을 재개하지 않는다. 확장 runtime 메시지는 직접 취소할 수 없어
진행 중 백그라운드 HTTP 요청은 자체 8초 timeout으로 종료하고 응답 실행권은 폐기한다.

## Aside로 넘길 자료

- 설계: worktree Git 메타데이터 `cf-workflow/generic-autofill-design.md`.
- 합성 화면: `frontend/fixtures/generic-search/` 및 `surfaces.html`.
- 합성 프로필: 두 행 양식은 `profile-export.generic-search.two-university.json`, 한 행 `surfaces.html`은 `profile-export.generic-search.single-university.json`.
- 프론트 실행 환경에는 `VITE_API_BASE_URL=http://localhost:8080`을 설정한다.
- 로컬 OpenAI 구성의 세 표면 정상 입력·동일값 재실행과 일부 안전 보류를 실제 확장으로 확인했다.
  Jev 실제 호출, 실제 미등록 지원서 및 모든 중단·회귀 조합은 미검증이다. 상세 검사 상태는 위 결과 문서를 따른다.

이번 인계에서 커밋·PR 게시·Wiki 정본 갱신도 수행하지 않았다.


## 비활성 분석의 안전 경계

분석 비활성 상태에서는 generic 경로가 주입된 custom provider를 호출하지 않고
`LLM_UNAVAILABLE`로 끝나야 한다. 정적 회사 정책의 adapter 경로는 이 조건과 별개로
기존처럼 유지한다. 따라서 조건부 provider bean이 없는 기본 구성뿐 아니라 테스트나 배포
구성의 custom resolver/provider 주입도 외부 공급자 호출을 허용해서는 안 된다.
