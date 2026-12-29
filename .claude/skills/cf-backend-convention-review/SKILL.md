---
name: cf-backend-convention-review
description: >-
  백엔드(`backend/`) Java 변경을 이 저장소의 코드 컨벤션으로 리뷰한다. 타입과 문법, 가독성,
  객체 책임, 계층과 패키지 배치, 이름, 리팩토링 안전 절차를 점검한다.
  "백엔드 컨벤션 리뷰해줘", "이 Java 코드 컨벤션에 맞아?", "리팩토링 리뷰해줘"처럼
  백엔드 코드의 규칙 준수를 확인할 때 사용한다. Issue 요구사항 충족 여부는 cf-code-review를 쓴다.
metadata:
  calls: []
  portable: true
  external_dependencies: []
---

# Backend Convention Review

`backend/`의 Java 변경이 아래 규칙을 지키는지 본다. 리뷰만 하고, 요청받지 않으면 고치지 않는다.

## 절차

1. 리뷰 범위를 정한다. 사용자가 기준점을 주면 `git diff <기준>...HEAD -- backend`, 파일을 주면 그 파일이다.
2. **이번에 새로 쓰거나 고친 코드**에만 규칙을 적용한다. 손대지 않은 기존 코드의 위반은 지적하지 않고,
   필요하면 "기존 문제"로 따로 적는다.
3. 아래 항목을 순서대로 확인한다. 도구가 이미 잡는 것(컴파일 오류 등)은 적지 않는다.
4. 지적마다 `파일:줄`, 어긴 규칙, 고친 모습의 짧은 예를 적는다. **필수**와 **권장**을 구분한다.
5. 심각한 순서로 보고한다: 동작·데이터 위험 → 의존 방향 → 책임 분리 → 가독성 → 이름·형식.

## 1. 타입과 문법 (필수)

- `var`를 쓰지 않고 명시 타입을 쓴다.
- 중첩 타입은 import해서 짧게 쓴다. 단순 이름이 겹칠 때만 `Outer.Inner`로 쓴다.
- 중첩 record는 `new Outer.Inner(...)` 대신 `of`(인자 여러 개)나 `from`(인자 하나)으로 만든다.
- Lombok은 `@RequiredArgsConstructor`만 쓴다. `@Data`는 금지하고, 다른 Lombok 애너테이션은 팀 합의 뒤에 쓴다.
- 인터페이스 안의 메서드와 중첩 타입에 `public`을 붙이지 않는다.
- 접근 범위는 필요한 만큼만 연다. 클래스 밖에서 쓰지 않는 상수와 메서드는 `private`이다.

## 2. 가독성 (필수)

- 성격이 다른 검사를 `||`, `&&`로 길게 잇지 않는다. 검증은 `require(조건)` 한 줄에 하나씩 쓴다.
- 중첩 `if`와 `else if` 대신 early return이나 메서드 분리를 쓴다.
- 중첩 삼항 연산자를 쓰지 않는다.
- `switch`는 어느 규칙인지만 고르고, 긴 조건은 이름 있는 메서드에 둔다.
- 한 메서드는 한 단계의 일을 한다. 검사, 경로 판단, 외부 호출, 변환이 한 메서드에 쌓이면 나눈다.
- 인자로 받은 객체를 몰래 바꾸고 다른 값을 반환하지 않는다. 결과는 반환값으로 돌려준다.
- 같은 생성 코드가 반복되면 `private` 메서드 하나로 모은다(예: 상태만 다른 차단 응답).
- 클래스 멤버는 상수, 필드, 생성자, 핵심 동작, 인터페이스 구현, 세부 `private` 메서드 순서다.
- 한 줄은 120자를 넘기지 않는다.

## 3. Tell, Don't Ask (권장, 상황에 맞게)

TDA를 선호한다. 객체의 값을 꺼내 밖에서 판단하거나 가공하지 말고, 값을 가진 객체에 일을 시킨다.
다만 모든 곳에 강제하지 않는다. 지적할 때는 왜 그 객체에 두는 편이 나은지 함께 적는다.

- 객체가 직접 할 수 있는 일은 결과를 돌려주는 메서드로 시킨다.
- 흐름을 가르려고 답이 필요하면, 필드를 여러 개 꺼내 조합하지 말고 객체에 판단을 묻는 메서드 하나를 둔다.
  `candidate.usable()`, `policy.matches(request)`, `response.needsExecutionPolicy()`
- 다음은 억지로 옮기지 않는다.
  - 여러 객체에 걸친 검사(중복 ID, 전체 개수): validator에 둔다.
  - 판단에 저장소, 외부 호출, 설정이 필요한 경우: 서비스나 정책 객체에 둔다.
  - 요청·응답 DTO를 다른 형식으로 바꾸는 일: mapper에 둔다.
  - 옮기면 `domain`이 바깥 계층을 보게 되거나 순환이 생기는 경우.
- JSON으로 나가거나 저장되는 타입의 판단 메서드에는 `is`, `get`을 붙이지 않는다(직렬화 항목이 된다). (필수)

## 4. 책임 분리 (필수)

- 컨트롤러는 받아서 넘기고 돌려주기만 한다. 업무 판단을 두지 않는다.
- 서비스는 흐름만 조립한다. 요청 검증, 답 검증, 응답 조립은 별도 클래스로 둔다.
- 상태가 없는 변환 객체는 요청마다 `new` 하지 않고 빈으로 주입한다.
- 생성자는 하나만 둔다. 테스트만 쓰는 생성자는 테스트 도우미로 옮긴다.
- main 코드에서 `@Autowired`를 쓰지 않는다(필드 주입 금지). 없을 수 있는 의존성은 생성자에서 `Optional`로 받고,
  설정값이나 시계처럼 조립이 필요한 객체는 설정 클래스의 `@Bean`에서 만든다.
- 요청·응답 record는 컨트롤러 안에 두지 않는다.
- 컨트롤러의 서비스 필드 이름은 타입 이름을 따른다(`service` 대신 `genericFieldsService`).

## 5. 패키지와 의존 방향 (필수)

- 일반 모듈은 `controller`, `service`, `domain`, `repository`, `client`, `config`, `dto`, `exception` 중
  필요한 것으로 나눈다. 의존은 controller → service → repository·client 한 방향이다.
- `formanalysis`는 기능별 패키지로 나누고, 기능 안에서 `api`, `application`, `domain`, `infrastructure`로 나눈다.
  - 기능: `adapter/{field,preparation}`(회사 정책 경로), `generic/{section,field,interaction}`(범용 경로),
    `policy`(회사 정책 조회·라우팅·저장), `ai`(모델 호출), `common`(여러 기능이 함께 쓰는 판정 어휘와 예외)
  - `api`: `controller`, `dto/request`, `dto/response`, `filter`
  - `application`: `service`, `validator`, `mapper`, `resolver`, `routing`, `port`
  - `domain`: 업무 규칙과 판정 어휘(`common/domain`의 `binding`, `decision`, `match`). 바깥 계층을 보지 않는다.
  - `infrastructure`: `config`, `dns`, `mongo`
  - `ai`: `analyzer`(형식별 분석기), `model`(모델 포트), `provider/<공급자>/client`, `config`(공급자 선택)
- `dto`는 `request`와 `response`로 나눈다. 서블릿 필터는 `filter` 패키지에 둔다.
- 새 순환 의존을 만들지 않는다. `domain`은 서비스, 저장소, 컨트롤러를 보지 않는다.
- AI 호출처럼 구현이 둘 이상이거나 테스트에서 바꿔 끼우는 외부 연결은 인터페이스를 둔다.

## 6. 이름 (권장)

- 이름만 보고 하는 일이 드러나야 한다. 비슷한 이름의 두 메서드(`analyze`, `analyzeFields`)를 두지 않는다.
- 같은 단순 이름의 클래스를 두 개 만들지 않는다.
- `service`, `data`, `info`처럼 뜻이 없는 이름을 피한다.

## 7. 리팩토링 안전 (필수, 데이터와 동작)

- 구조 변경과 동작 변경을 한 커밋에 섞지 않는다. 응답이 바뀌면 PR에 적는다.
- 판정 로직이나 AI 요청을 만드는 코드를 옮기면, 이전 코드와 새 코드에 같은 입력을 넣어 비교한다.
- AI 지시문과 선택지 문구는 리팩토링에서 바꾸지 않는다(평가의 프롬프트 버전이 달라진다).
- **저장 데이터에 클래스 전체 이름(`_class`)이 남는 타입은 저장된 이름을 바꾸지 않는다.**
  - 정책 저장소 타입은 옮길 수 있다. 대신 `policy/infrastructure/config/MongoPolicyMappingConfiguration`의
    `STORED_TYPE_ALIASES`에 옛 `_class` 이름을 별칭으로 등록해, 기존 문서를 읽고 같은 이름으로 쓰게 한다.
    - 대상: `common/domain/binding`의 `DirectBinding`, `DerivedBinding`, `LookupBinding`, `ButtonOptionBinding`과
      `policy/infrastructure/mongo`의 `FormAnalysisCompanyDocument`, `FormAnalysisPolicyDocument`
    - 별칭 값은 데이터에 이미 저장된 이름이므로 패키지를 옮겨도 바꾸지 않는다. 일괄 치환 도구가 문자열 안의
      옛 이름까지 바꾸지 않았는지 확인한다.
    - 새로 옮긴 저장 타입은 별칭을 추가하고 `MongoPolicyMappingConfigurationTest`에 옛 이름으로 읽고 쓰는 경우를 넣는다.
  - `quality`의 `QualityRecord.payload`에 담기는 타입(`QualityCollectionService`, `QualityDailyAggregate`,
    `QualityDailyBatch`, `QualityRegistry`의 중첩 타입)은 별칭이 없으므로 이름과 패키지를 바꾸지 않는다.
- 클래스나 패키지를 옮기면 문자열로 가리키는 곳을 함께 확인한다.
  - `backend/otel/agent.properties`, `META-INF/spring.factories`, `infra/tests/test_tracing.py`
  - `src/main/resources/policies/*.json`, `backend/scripts/*.mjs`, `backend/README.md`의 패키지 구조

## 알려진 예외 (새 지적으로 올리지 않는다)

- `domain`과 `application`이 `api.dto`의 요청 타입을 받는다.
- `generic/interaction`의 `InteractionDecisionService`가 `ai.config.AnalysisProviderSelection`을 본다.
- 테스트 코드의 기존 `var`.
- 로그 수집 설정을 지키려고 다른 클래스의 로거 이름을 쓰는 곳.

예외를 늘리는 새 코드는 지적한다.

## 보고 형식

```
## 필수
- 파일:줄 — 규칙 — 문제 — 고친 예

## 권장
- ...

## 확인한 범위
- 본 파일과 커밋, 실행하지 않은 검증
```

지적이 없으면 없다고 적고, 확인한 범위를 남긴다.
