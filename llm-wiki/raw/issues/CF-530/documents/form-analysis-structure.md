# formanalysis 기능별 구조와 AI 호출 계층

> Issue: [CF-530](https://github.com/woowacourse-teams/2026-career-form/issues/530)
> Collected: 2026-12-05

## 패키지 구조 (후보 2)

`formanalysis`는 기능별 패키지로 나누고, 기능 안에서 `api`·`application`·`domain`·`infrastructure`로 나눈다.
CF-452의 계층별 한 벌 구조(`formanalysis/{api,application,domain,infrastructure,config,exception}`)를 대체한다.

| 패키지 | 맡는 일 |
|---|---|
| `adapter/{field,preparation}` | 회사 정책 경로의 정적 분석 API(`/fields/analyze`, `/preparation/analyze`) |
| `generic/{section,field,interaction}` | 범용 경로 API(섹션 분류, 칸 매칭, 버튼·선택지 결정) |
| `policy` | 회사 정책 조회, 라우팅, Mongo 저장, 시드 |
| `ai` | 형식별 분석기(`analyzer`), 모델 포트(`model`), 공급자 구현(`provider/<공급자>`), 공급자 선택(`config`) |
| `common` | 여러 기능이 함께 쓰는 판정 어휘(`domain/{binding,decision,match}`), 예외, 마스킹 |

- `domain`은 `application`을 보지 않는다. 요청 DTO를 읽는 것만 알려진 예외로 둔다.
- 매칭 결과, 바인딩, 판정 어휘는 `domain`에 두고, 판단은 `instanceof`로 밖에서 하지 않고 그 타입의 메서드에 묻는다.
- 응답 JSON 모양(`WritePlan` 등)은 응답 DTO에 두고, `domain`은 판정 값(`WriteCommand`)만 가진다.
- `profileimport`도 `api/application/domain/infrastructure`로 나눴다.

## 저장 타입 이동 (후보 1)

Spring Data Mongo는 문서에 클래스 전체 이름(`_class`)을 저장한다. 저장된 타입을 옮기면 기존 문서를 못 읽는다.
`policy/infrastructure/config/MongoPolicyMappingConfiguration`이 `DefaultMongoTypeMapper`에
`ConfigurableTypeInformationMapper(STORED_TYPE_ALIASES)`를 먼저 두고 `SimpleTypeInformationMapper`를 뒤에 둔다.
옛 이름으로 읽고, 쓸 때도 같은 옛 이름을 남겨 데이터 마이그레이션 없이 패키지를 옮겼다.

- 대상: 바인딩 4종(`DirectBinding`, `DerivedBinding`, `LookupBinding`, `ButtonOptionBinding`)과 회사·정책 문서 2종
- 별칭 값은 이미 저장된 이름이라 패키지를 옮겨도 바꾸지 않는다. 일괄 치환 도구가 문자열 안의 옛 이름까지 바꾸지 않았는지 확인한다.
- `MongoPolicyMappingConfigurationTest`가 시드 정책을 옛 이름으로 읽고, 같은 이름으로 쓰는지 고정한다.
- `quality`의 `QualityRecord.payload`에 담기는 타입은 별칭이 없어 옮기지 않는다.

## 정적 경로의 AI 제거 (후보 3)

정적 API(`/preparation/analyze`, `/fields/analyze`)의 AI 구현은 정책 없는 화면(`GENERIC`)에서만 동작했는데,
확장은 그런 화면에서 범용 API만 부르므로 쓰이지 않았다. 공급자별 정적 resolver 4개를 지웠고, AI 분석이 켜져 있어도
정책 없는 화면의 정적 분석은 모델을 부르지 않고 `200 + GENERIC + PARTIAL + [LLM_UNAVAILABLE]`로 답한다.
회사 정책이 있는 화면의 결과는 바뀌지 않는다.

## AI 호출 계층과 Spring AI (후보 4)

서비스는 형식별 분석기(`Choice*Analyzer`, `StructuredInteractionAnalyzer`)를 거치고, 분석기는 모델 포트
(`ChoiceModel`, `StructuredOutputModel`)만 안다. 공급자는 `AnalysisProvider` 묶음(`JevAnalysisProvider`,
`OpenAiAnalysisProvider`)으로 `AnalysisProviderRegistry`에서 설정 이름으로 고른다.

Spring AI는 OpenAI 상호작용 판정(`OpenAiClient`, `StructuredOutputModel` 구현) 한 곳에서만 쓴다. 쓰는 기능은
`ChatClient`, 자동 설정(`spring.ai.openai.*`), `BeanOutputConverter`의 JSON 스키마 생성, 관측 연결이다.
실제로 덜어낸 일은 출력 record에서 OpenAI strict 응답 스키마를 만드는 일 하나다. 응답은 자체 엄격 파서로 다시 읽고,
지표와 LangSmith 기록도 따로 남긴다. JEV와 선택지 형식의 OpenAI 호출(`OpenAiChoiceModel`)은 Java `HttpClient`로
직접 부른다. Spring AI는 호출 하나의 시간 제한과 재시도만 지원하고, 병렬 요청 전체 시한은 우리 코드가 맡아야 한다.

## 공급자 요청 본문 비교 (후보 5)

JEV 요청의 선택지 맵은 JVM마다 키 순서가 달라질 수 있다. develop에서 뽑은 정답과 비교할 때는 객체 키 순서만 무시하고
배열 순서는 그대로 본다. `JevProviderRequestGoldenTest`, `OpenAiProviderRequestGoldenTest`가 이 방식으로
범용 경로와 버튼·선택지 결정의 요청 본문을 고정한다. 정답은 환경변수 `GOLDEN_WRITE=true`로만 다시 뽑는다.
