# Career Form Backend

Career Form의 독립 실행형 Spring MVC 백엔드 프로젝트다. 비식별 필드 메타데이터를
매핑하는 선택적 LLM API와 MongoDB 연결 기반을 제공한다. MongoDB Repository, 컬렉션
모델과 실제 프로필, 지원서 정보 저장은 포함하지 않는다.

## 기술 기준

- Java 21 LTS
- Spring Boot 4.1.0
- Gradle Wrapper 9.6.1
- Spring MVC와 내장 Tomcat 11
- Spring Data MongoDB
- Spring AI 2.0.0의 공급자 중립 chat client와 OpenAI provider
- springdoc-openapi 3.1.0
- OpenAPI 3.0.1 문서 규격
- JaCoCo 0.8.15
- SonarQube Gradle Plugin 7.4.0.8496 버전 선언
- Eclipse Temurin 21 Noble 컨테이너 이미지
- MongoDB 8.0 Noble 컨테이너 이미지

시스템 Gradle 설치는 필요하지 않다. 모든 명령은 저장소에 포함된 Gradle Wrapper로 실행한다. Java Toolchain이 21로 고정되어 있으므로 JDK 21이 설치되어 있어야 한다.

macOS에서 현재 셸이 JDK 21을 사용하도록 설정하는 예시는 다음과 같다.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
```

## 지원서 분석 API

schema v2 지원서 분석은 항상 노출되는 두 전용 endpoint로 나뉜다.

- `POST /api/v1/preparation/analyze`: 모든 action candidate를 `ACTION | NO_ACTION`으로
  분석하고 검증된 준비 plan만 반환한다. Backend는 클릭하지 않으며 실행 횟수 산정,
  사용자 승인, 실행, 기대 효과 확인과 새 DOM 수집은 browser가 담당한다.
- `POST /api/v1/fields/analyze`: 준비가 끝난 모든 field candidate를 canonical 77개
  프로필 필드 키의 `MATCH | NO_MATCH`로 분석한다. 상호작용 상태와 제한된 write command는
  Backend의 결정론적 정책이 만들고 실제 값 연결과 입력은 browser가 담당한다.

`formanalysis`는 기능별로 패키지를 나누고, 기능 안은 `api`(controller, dto), `application`(service, 검증, 변환, 포트), `domain`, 필요하면 `infrastructure`로 나눈다.

```text
com.careerform.formanalysis
├── adapter/             회사 정책으로 답하는 분석 (응답 mode ADAPTER)
│   ├── preparation/     준비 분석
│   └── field/           필드 분석
├── generic/
│   ├── section/         섹션 분류
│   ├── field/           범용 칸 분석 (domain/rule = 답 교정 규칙)
│   └── interaction/     버튼·선택지 결정
├── policy/              회사 정책 (application/routing = 정책 찾기·경로, infrastructure = Mongo·DNS)
├── ai/
│   ├── analyzer/        무엇을 물을지 (choice · structured · 역할 분할)
│   ├── provider/        공급자 묶음과 조립 (등록부 · jev · openai, 호출 기록 · 추적 구현)
│   └── config/          설정으로 고르기
├── common/              예외, 공용 도메인, 마스킹
├── application/port/FieldMappingResolver           Mongo에 클래스 이름이 저장되어 옮기지 않음
└── infrastructure/persistence/mongo/*Document      Mongo에 클래스 이름이 저장되어 옮기지 않음
```

모델 포트, JEV·OpenAI·Perplexity 클라이언트, 호출 정책은 `com.careerform.ai` 패키지에 있다. 별도 Gradle 모듈이었다가
CF-551에서 앱으로 합쳤다. 이 패키지의 범위는 "AI 모델을 부르는 일"(포트, 공급자 클라이언트, 호출 정책, 호출 기록 포트)이다.
무엇을 물을지(질문 구성, 프롬프트)와 답을 어떻게 쓸지(답 해석, 마스킹 규칙)는 넣지 않고 쓰는 패키지에 둔다.
이 패키지는 다른 앱 패키지(`formanalysis`, `evaluation`, `profileimport`, `monitoring`)를 import하지 않고,
무엇을 추적에 남길지와 지표를 어디에 쓸지는 쓰는 쪽이 `ModelCallObserver`·`JevCallTracing`·`OpenAiCallTracing`을 구현해 넘긴다.

```text
com.careerform.ai
├── model/           어떤 형식으로 (ChoiceModel · StructuredOutputModel · 실패 예외)
├── jev/             JEV 클라이언트와 선택 모델 포트 구현
├── openai/          OpenAI 구조화 출력 클라이언트와 선택 모델 포트 구현
├── perplexity/      Perplexity Decider 클라이언트와 선택 모델 포트 구현
├── policy/          호출 정책 (토큰 초과 반분 · 재시도 규칙)
├── observation/     호출 기록 포트와 평가 실행 범위 기록
└── autoconfigure/   클라이언트 조립
    ├── JevAutoConfiguration     career-form.ai.jev.enabled=true일 때 JEV 클라이언트 조립
    └── OpenAiAutoConfiguration  career-form.ai.openai.enabled=true일 때 OpenAI 클라이언트 조립
```

조립 클래스 둘은 앱 안에 있지만 자동 구성으로 등록한다(`META-INF/spring/...AutoConfiguration.imports`).
Spring AI 자동 구성 뒤에 돌아야 하고, 쓰는 쪽이 같은 이름의 빈을 내면 물러나야 하기 때문이다.
Spring AI 버전은 `backend/build.gradle`에서 정한다. 조립을 켜는 스위치는 `AnalysisProviderEnvironment`가 공급자 선택으로 채운다.

준비·필드 분석은 AI 모델을 호출하지 않는다. 회사 정책이 있는 화면만 정책으로 답하고,
정책이 없는 화면은 범용 분석 API(`/api/v1/generic/...`)가 맡는다.

범용 칸 매칭은 품질 관측이 켜진 환경에서 사이트별로 AI의 답을 모으고, 사람이 검토 페이지에서 확인한 답을
사이트 정책으로 다시 쓴다. 정책이 정한 칸은 AI에 묻지 않는다. 흐름과 설정은
[docs/field-review-policy.md](docs/field-review-policy.md)에 있다.

두 HTTP endpoint는 정책이 없는 화면(`GENERIC` 경로)이면 `200 + GENERIC + PARTIAL +
[LLM_UNAVAILABLE]`와 빈 결과를 반환한다. 유효한 all-`NO_ACTION`과 all-`NO_MATCH`는
`COMPLETE`다. 잘못된 필수 요청은 400, 예상하지 않은 로컬 오류는 500이며 413과 502를
애플리케이션 계약으로 사용하지 않는다.

선택 속성의 명시적 `null`은 생략과 같게 취급하지만 필수 속성의 `null`과 빈 문자열은
허용하지 않는다. ID는 최대 128자, displayName/domId/domName/placeholder는 최대 120자,
site host는 253자, path pattern은 512자다. Backend는 candidate ID와 preparation
section ID의 중복, action target처럼 분석에 꼭 필요한 무결성만 검사한다. section parent
graph와 item/option ID의 정합성은 snapshot을 만드는 Frontend가 책임진다. Resolver 결과는
candidate exact set, snapshot/schema header와 field key를 검증한 뒤 원자적으로 채택하고,
실행 command와 상호작용 상태는 Backend의 결정론적 정책이 만든다.

LLM Resolver를 활성화할 때는 다음 값을 프로세스 실행 환경에 주입한다. 실제 값이 담긴
`.env`와 `.env.local`은 Git에 추가하지 않는다.

| 환경 변수 | 기본값 | 설명 |
|---|---:|---|
| `CAREER_FORM_LLM_ENABLED` | `false` | `true`일 때 범용 분석 공급자를 활성화한다. |
| `CAREER_FORM_LLM_MODEL` | `gpt-5.6-luna` | Spring AI OpenAI chat model 이름이다. |
| `OPENAI_API_KEY` | 빈 값 | 활성화 시 공백이 아닌 실행 환경 시크릿이어야 한다. |
| `CAREER_FORM_LLM_TIMEOUT` | `30s` | OpenAI 기본 요청 timeout이다. 상호작용 결정은 `career-form.ai.openai.interaction.timeout`(기본 8s)을 쓴다. `0`보다 크고 `60s`보다 작아야 하며, 잘못된 값이면 시작이 실패한다. |
| `CAREER_FORM_LLM_MAX_RETRIES` | `0` | OpenAI client 최대 retry 횟수다. 분석 공급자는 실행 설정과 무관하게 0으로 강제한다. |
| `CAREER_FORM_LLM_MAX_OUTPUT_TOKENS` | runtime `8192`, 예시 `2048` | completion token 상한이다. 예시는 출력 한도 상향이 아니다. |

모델 호출은 Spring AI의 OpenAI structured output을 사용한다. runtime 기본 설정은
`gpt-5.6-luna`, reasoning effort `none`, completion 상한 8,192 tokens를 사용한다.
`.env.example`의 2,048은 로컬 실행 예시의 명시값이며 한도 상향을 제안하지 않는다.
로컬 Compose에서는 [`.env.example`](../.env.example)을 `.env.local`의 출발점으로
사용할 수 있다.

```dotenv
CAREER_FORM_LLM_ENABLED=true
CAREER_FORM_LLM_MODEL=gpt-5.6-luna
OPENAI_API_KEY=<실행 환경에서만 설정>
```

### 검색·달력 상호작용 공급자

준비 동작과 필드 매핑은 OpenAI로 유지하면서 검색과 달력 UI 역할을 독립적으로
판단할 수 있다. 공통 `application.yml`은 달력 공급자를 Jev로 설정한다.

```dotenv
CAREER_FORM_ANALYSIS_ENABLED=true
CAREER_FORM_LLM_ENABLED=true
CAREER_FORM_ANALYSIS_PROVIDER=openai
CAREER_FORM_SEARCH_PROVIDER=jev
CAREER_FORM_CALENDAR_PROVIDER=jev
CAREER_FORM_JEV_DATA_POLICY_REVIEWED=true
OPENAI_API_KEY=<실행 환경에서만 설정>
TYPESAFE_API_KEY=<실행 환경에서만 설정>
```

`CAREER_FORM_SEARCH_PROVIDER`는 검색 열기 버튼, 검색 입력칸, 검색 실행 버튼과
결과 컨테이너·항목·선택 동작의 구조 판단에만 적용된다. 설정 속성이 없거나 빈 값이면
`CAREER_FORM_ANALYSIS_PROVIDER`를 따른다. `CAREER_FORM_CALENDAR_PROVIDER`는 달력
역할 판단에만 적용되며 배포 기본값은 `jev`다. 준비 동작과 필드 매핑은 두 상호작용
설정과 관계없이 `CAREER_FORM_ANALYSIS_PROVIDER`를 따른다. 후보가 하나이거나 기존
어댑터로 처리 가능한 검색은 로컬 처리를 우선한다. 검색어 입력, 결과 문구 비교와 클릭은
프론트엔드가 수행한다. 상호작용 공급자 장애 시 다른 공급자로 우회하지 않는다.

Jev 키의 설정 이름은 `TYPESAFE_API_KEY`다. 데이터 정책을 확인한 실행 환경에서만
`CAREER_FORM_JEV_DATA_POLICY_REVIEWED=true`로 설정한다. 환경 파일 변경 후에는
WSL에서 `python3 scripts/local.py up`을 실행해 컨테이너를 재생성한다.

### Chat Completion 저장

공통 `application.yml`은 `spring.ai.openai.chat.store=true`를 설정한다. 따라서
`local`, `dev`, `prod` 프로필은 모두 같은 저장 기본값을
상속한다. `OpenAiClient`도 요청별 옵션에 `store=true`를 명시한다. Spring AI에서는
요청별 옵션이 공통 설정을 덮어쓸 수 있으므로 두 위치의 값이 함께 켜져 있어야 한다.

저장되는 completion에는 시스템 지시문, 비식별 candidate 구조와 구조화된 모델 출력이
포함될 수 있다. 실제 프로필 값, HTML, URL 상세, 계정·세션·인증 정보와 실행 정보는
계속 공급자 payload에서 제외한다. 저장된 completion의 OpenAI Platform 확인은 사람이
비식별 합성 snapshot으로 수행하며, 자동 테스트는 실제 OpenAI 호출을 하지 않는다.

자동 테스트는 fake Resolver 또는 fake `ChatModel`만 사용하며 실제 OpenAI 호출을 하지
않는다. 실제 API key를 넣은 연결 smoke test는 사람이 비식별 합성 snapshot으로 두
endpoint를 각각 한 번 호출해 수행한다. 성공 여부와 비식별 검증 결과만 기록하고 요청
본문, 공급자 원문 응답과 key는 로그·Issue·PR에 남기지 않는다. 실제 지원서 클릭과 입력도
smoke test 범위에 포함하지 않는다.

원격 `development`, `production` 배포는 `.env.local`을 사용하지 않는다.
GitHub 저장소의 Settings → Environments에서 각 환경의 Variables에
`CAREER_FORM_LLM_ENABLED`를 설정한다. 범용 기입을 사용할 환경에만 `true`를 지정한다.
두 workflow의 `deploy` job만 `vars.CAREER_FORM_LLM_ENABLED`를 실행 환경에 주입하며,
`infra/compose.deploy.yaml`은 값이 없거나 비어 있으면 `false`로 전달한다. 명시적인
`false`도 범용 기입을 비활성화한다. `true`, `false` 외의 값은 백엔드 시작 실패를
일으킬 수 있으므로 사용하지 않는다. 별도 모델 환경 변수가 없으면 위 기본 모델을 사용한다.

범용 기입을 꺼도 SK, 현대, Greeting의 정적 회사 정책 경로는 유지한다. 환경 변수 설정과
배포 후 범용 경로의 `LLM_UNAVAILABLE`, 정적 회사 정책 경로의 `ADAPTER` 응답 확인은
사람이 수행한다.

공용 GitHub Repository Secret `OPENAI_API_KEY`도 세 `deploy` job에서만 주입한다.
기존 배포 계약에 따라 범용 기입이 비활성화되어도 이 key는 필수다. key의 실제 값은
이미지, 저장소, 문서, Issue·PR, workflow 출력이나 Compose 설정 출력에 기록하지 않는다.

현재 모델 선택은 세로 단면 데모를 위한 잠정값이다. 후속 평가는 동일한 비식별 사례에서
Mistral Small 4, GPT-5.6 Luna, GPT-5.4 nano, Gemini 3.1 Flash-Lite의 비용, 오매핑,
매핑 범위와 응답 속도를 비교하고 모델 선택 ADR을 작성한다.

## 주소 검색 API

`POST /api/v1/address/search`는 확장이 표준 도로명주소를 찾을 때 쓰는 행정안전부 도로명주소 검색 API 프록시다. 결정 근거는 [ADR](../llm-wiki/raw/issues/CF-392/documents/adr/392-road-address-proxy.md)을 따른다. 검색어는 개인정보이므로 본문으로만 받고 로그, 지표, 트레이스와 오류 응답에 남기지 않으며 캐시하지 않는다.

요청 `{"query": "<1~80자>", "page": <1~100, 생략 시 1>}`에 대한 응답은 다음과 같다.

| 상태 | 본문 | 의미 |
|---|---|---|
| 200 | `{"addresses": [{"postalCode", "roadAddress", "jibunAddress", "buildingManagementNumber"}], "page", "pageSize", "totalCount"}` | 검색 결과. 페이지당 10건 |
| 400 | `{"error": "INVALID_INPUT"}` | 빈 검색어, 길이 또는 페이지 범위 위반, 깨진 본문 |
| 429 | `{"error": "RATE_LIMITED"}` | 클라이언트별 요청 한도 초과. `Retry-After` 포함 |
| 502 | `{"error": "ADDRESS_SEARCH_UNAVAILABLE"}` | 외부 API 오류, 시간 초과, 응답 형식 위반 |
| 503 | `{"error": "ADDRESS_SEARCH_NOT_CONFIGURED"}` | 승인키 미설정. 애플리케이션은 정상 시작한다 |

| 환경 변수 | 기본값 | 설명 |
|---|---|---|
| `JUSO_API_KEY` | 빈 값 | 승인키 시크릿. 저장소와 확장에 넣지 않는다. |
| `CAREER_FORM_JUSO_BASE_URL` | `https://business.juso.go.kr/addrlink/addrLinkApi.do` | 외부 API 주소 |
| `CAREER_FORM_JUSO_TIMEOUT_MS` | `5000` | 외부 API 시간 제한 |
| `CAREER_FORM_ADDRESS_RATE_LIMIT_MAX_REQUESTS` | `30` | 창당 클라이언트별 허용 요청 수 |
| `CAREER_FORM_ADDRESS_RATE_LIMIT_WINDOW` | `60s` | 고정 창 길이 |
| `CAREER_FORM_ADDRESS_RATE_LIMIT_MAX_CLIENTS` | `10000` | 창당 추적 클라이언트 상한 |

## 빌드와 검증

`backend/` 디렉터리에서 실행한다.

```bash
./gradlew --version
./gradlew clean check
./gradlew bootJar
```

`check`는 전체 테스트와 JaCoCo 검증을 수행한다. 프레임워크 부트스트랩인
`CareerFormApplication`은 커버리지 대상에서 제외한다. 그 밖의 측정 가능한 production
class가 없으면 `JaCoCo coverage: N/A`를 명시한다. 측정 가능한 class가 하나라도 생기면
테스트 실행 데이터가 없을 때 빌드가 실패하고, 실행 데이터가 있으면 XML, HTML 보고서와
전체 라인 커버리지 80%를 검증한다.

커버리지 검증 증거는 과거 보고서가 남지 않는 fresh `./gradlew clean check` 결과를 기준으로
판단한다.

- XML 보고서(측정 대상이 있을 때): `build/reports/jacoco/test/jacocoTestReport.xml`
- HTML 보고서(측정 대상이 있을 때): `build/reports/jacoco/test/html/index.html`

XML 보고서는 후속 CI에서 Codecov와 SonarCloud가 사용할 수 있다. 현재는 Codecov 업로드 설정과 토큰이 없으며, Codecov를 Java 런타임 의존성으로 추가하지 않는다. SonarQube Gradle Plugin도 `apply false`로 버전만 고정했기 때문에 `sonar` 태스크와 외부 분석은 활성화되지 않는다.

실행 가능한 JAR는 `build/libs/career-form-backend-0.0.1-SNAPSHOT.jar`에 생성된다.

## 실행 프로파일

명시적 실행 프로파일은 다음 네 개다.

| 프로파일 | 용도 | Swagger/OpenAPI | MongoDB |
|---|---|---|---|
| `local` | 로컬 개발 | 활성화 | Compose 내부 MongoDB |
| `dev` | 공용 개발 환경 | 활성화 | 외부 MongoDB |
| `staging` | 쓰는 서버가 없다. 2026-12에 스테이징 서버를 없앴고 코드에만 남아 있다 | 비활성화 | 외부 MongoDB |
| `prod` | 운영 | 비활성화 | 외부 MongoDB |

표준 로컬 실행은 다음 절의 Docker Compose를 사용한다. JVM을 직접 실행하려면 별도로 접근 가능한 MongoDB가 있어야 하며 `SPRING_MONGODB_URI`를 함께 전달한다.

```bash
SPRING_MONGODB_URI=mongodb://127.0.0.1:27017/career-form \
  ./gradlew bootRun --args='--spring.profiles.active=local'
```

다른 환경은 `local`을 `dev` 또는 `prod`로 바꾸고 해당 환경의 secret manager나 런타임 환경에서 외부 MongoDB URI를 주입한다. 프로파일을 지정하지 않으면 Swagger와 OpenAPI는 비활성화된다.

JAR로 실행할 수도 있다.

```bash
SPRING_MONGODB_URI=mongodb://127.0.0.1:27017/career-form \
  java -jar build/libs/career-form-backend-0.0.1-SNAPSHOT.jar \
    --spring.profiles.active=local
```

예시 URI에는 자격증명이 없다. 실제 외부 URI와 사용자명, 비밀번호는 저장소, 문서, Issue, PR과 로그에 기록하지 않는다.

## 로컬 컨테이너 실행

Dockerfile은 JDK 21 빌드 단계와 JRE 21 실행 단계를 분리한다. Spring Boot layered JAR를 사용하며 최종 컨테이너는 `careerform` non-root 사용자로 실행된다. Dockerfile에는 Spring 프로파일과 비밀값을 넣지 않는다.

팀 내부의 승인된 비공개 채널에서 공유받은 `.env.local`을 저장소 루트에 둔다. 이 파일은 Git ignore 대상이므로 Issue, PR, 커밋 또는 로그에 첨부하지 않는다. 로컬 실행에는 다음 환경 변수가 필요하다.

- `SPRING_PROFILES_ACTIVE`
- `SPRING_MONGODB_URI`

저장소 루트에서 운영체제에 맞는 Python 명령으로 로컬 Spring과 MongoDB를 함께 실행한다. 인자 없는 실행은 `up`과 같다.

```bash
# macOS
python3 scripts/local.py

# Windows PowerShell
py scripts/local.py
```

스크립트는 `.env.local` 존재 여부와 `docker compose config --quiet`을 먼저 확인하고, 값은 출력하지 않은 채 공통 Compose와 로컬 override를 조합한다. 검증이 성공하면 운영체제에 맞는 Gradle wrapper(`backend/gradlew` 또는 `backend/gradlew.bat`)로 `bootJar`를 실행해 최신 백엔드 JAR를 만든다. 이 단계에는 JDK 21이 필요하다. 이후 이미지를 빌드하고 backend와 MongoDB가 healthy가 될 때까지 기다린다. Gradle 빌드가 실패하면 Docker 이미지를 만들거나 컨테이너를 시작하지 않는다.

상태, 로그, 종료도 같은 진입점을 사용한다.

```bash
python3 scripts/local.py status
python3 scripts/local.py logs
python3 scripts/local.py down
```

Windows에서는 `python3` 대신 `py`를 사용한다. 이 스크립트는 로컬 개발 전용이며 CI/CD나 원격 배포를 수행하지 않는다.

Compose 문제를 직접 진단해야 할 때만 다음 원본 검증 명령을 사용한다. `config`는 해석된 환경값을 출력할 수 있으므로 `--quiet`을 생략하지 않는다.

```bash
docker compose \
  --env-file .env.local \
  --project-directory . \
  -f compose.yaml \
  -f compose.local.yaml \
  config --quiet
```

`compose.yaml`은 환경 중립 기반 파일이므로 단독 실행하지 않는다. `compose.local.yaml`과 팀에서 공유하는 `.env.local`이 다음 로컬 설정을 제공한다.

- 이미지 이름 `career-form-backend:local`
- `SPRING_PROFILES_ACTIVE=local`
- `SPRING_MONGODB_URI=mongodb://mongodb:27017/career-form`
- Dockerfile 빌드 설정
- 호스트 loopback 포트와 컨테이너 8080 포트 연결
- `mongo:8.0-noble` 기반 `mongodb` 서비스
- `mongosh` ping healthcheck 성공 뒤 backend 시작
- 호스트에 publish하지 않는 MongoDB 27017 포트
- `/data/db`를 보존하는 `mongodb-data` named volume

기본 호스트 포트는 8080이다. 다른 worktree나 프로세스와 충돌하면 다음처럼 변경한다.

```bash
# macOS
BACKEND_PORT=18080 python3 scripts/local.py up

# Windows PowerShell
$env:BACKEND_PORT=18080
py scripts/local.py up
```

변경된 소스는 컨테이너에 마운트하지 않는다. 코드를 변경한 뒤 `local.py up`을 실행하면 Gradle 증분 빌드로 최신 JAR를 만든 다음 이미지를 다시 만든다.

`local.py down`은 Compose의 일반 `down`만 실행하므로 `mongodb-data` named volume을 삭제하지 않고 다음 실행에서도 데이터를 보존한다. volume 삭제는 로컬 데이터를 제거하는 파괴적 작업이므로 초기화가 필요할 때 사용자가 별도로 판단한다.

`compose.yaml`은 공통 내부 포트와 Actuator healthcheck를 책임진다. `compose.local.yaml`만 MongoDB 컨테이너, 내부 연결 URI, healthcheck 의존성과 named volume을 책임진다. `dev`, `prod`는 `infra/compose.deploy.yaml`을 조합해 외부 MongoDB URI, 공용 OpenAI key, 환경별 loopback port와 registry digest를 주입하며 DB 컨테이너를 추가하지 않는다.

공개 Temurin 이미지 pull이 레이어 출력 전에 멈추고 `error getting credentials`를 반환하면 Dockerfile 문제가 아니라 Docker Desktop credential store 문제일 수 있다. Docker Desktop과 credential helper 상태를 복구한 뒤 다시 실행하며, 인증값이나 임시 우회 설정을 저장소에 기록하지 않는다.

## MongoDB 연결

Spring Boot 4.1의 연결 속성은 `spring.mongodb.uri`이며 `application.yml`은 이를 필수 환경 변수 `SPRING_MONGODB_URI`에서 읽는다. 과거 Boot 버전의 `spring.data.mongodb.uri`는 사용하지 않는다.

- `local`: Compose가 `.env.local`의 자격증명 없는 내부 URI를 주입하고 MongoDB 포트를 호스트에 공개하지 않는다.
- `dev`, `prod`: 관리형 또는 외부 MongoDB의 URI를 secret manager나 런타임 환경에서 주입한다.
- 원격 application 배포는 MongoDB를 함께 기동하지 않는다. DB host의 Docker bootstrap과
  Compose 계약은 `infra/mongodb/`와 [CI/CD 설정 Wiki](../llm-wiki/wiki/topics/cicd-setup.md)에 분리되어 있으며,
  실제 계정, 네트워크, backup, restore 작업은 관리자가 수행한다.
- 현재는 연결 기반만 제공하며 실제 프로필, 지원서 데이터를 MongoDB에 저장하거나 전송하지 않는다.

MongoDB URI가 없거나 connection string 형식이 잘못되면 설정 해석 또는 MongoDB client 생성 중 애플리케이션 기동이 실패하므로 health 엔드포인트가 생성되지 않는다. URI 형식은 유효하지만 DNS, 네트워크, 자격증명 문제로 연결할 수 없거나 MongoDB가 중단되면 애플리케이션 기동 후 전역 `/actuator/health`가 HTTP 503과 `DOWN`을 반환하고 backend 컨테이너도 unhealthy 상태가 된다.

## 상태 확인과 API 문서

애플리케이션 실행 후 다음 경로를 확인한다.

- 상태 확인: `http://localhost:8080/actuator/health`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`

Actuator의 HTTP 노출 범위는 모든 프로파일에서 `health`로 제한한다. OpenAPI JSON은 3.0.1 규격으로 생성된다. OpenAPI JSON과 Swagger UI는 `local`, `dev`에서만 노출되며 다른 프로파일과 프로파일 미지정 실행에서는 404를 반환한다.

## CI/CD와 원격 배포

PR 백엔드 검증, development와 production digest 배포, release, hotfix 승격과
readiness rollback은 저장소 루트의 `.github/workflows/`와 `infra/`가 담당한다.
애플리케이션 프로젝트는 환경 credential이나 원격 host 정보를 포함하지 않는다.

- 최초 GitHub Environment, runner, Docker Hub와 host 설정:
  [CI/CD 설정 Wiki](../llm-wiki/wiki/topics/cicd-setup.md)
- 배포, hotfix, 자동 rollback과 Draft revert 대응:
  [배포 Runbook Wiki](../llm-wiki/wiki/topics/deployment-runbook.md)
