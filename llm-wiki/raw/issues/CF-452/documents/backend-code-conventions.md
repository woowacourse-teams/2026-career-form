# 백엔드 Java 형식 규칙과 record 판정 메서드

## 형식 규칙 (`backend/src/main/java`)

- import는 와일드카드 없이 `java`·`jakarta`, 외부 라이브러리, `com.careerform` 순서로 묶고 묶음 사이에 빈 줄 하나를 둔다.
- 한 줄은 140자를 넘지 않고 문장 하나만 둔다.
- 의존성은 생성자 주입만 사용한다.
- 필드 묶음, 생성자, 메서드, 중첩 타입 사이에 빈 줄 하나를 둔다.
- 요청 record는 `dto/request`, 응답 record는 `dto/response`에 둔다.

## record 판정 메서드의 이름

record에 public `isX()` 메서드를 두면 Jackson이 `x` 속성의 getter로 읽는다. `null`인 `Boolean`이 `false`로
직렬화되어 AI 요청 본문과 그 본문으로 만드는 캐시 키가 바뀐다. 컴파일과 실행은 되므로 알아채기 어렵다.
요청 DTO의 보조 판정 메서드는 `is`, `get` 접두사를 가진 공개 메서드로 만들지 않는다.
