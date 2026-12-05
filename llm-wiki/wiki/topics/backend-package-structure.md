# 백엔드 패키지 구조와 책임 경계

> Topic: backend-package-structure
> Status: Current
> Current: [CF-530 formanalysis 기능별 구조와 AI 호출 계층](../../raw/issues/CF-530/documents/form-analysis-structure.md)
> History: [근거 1](../../raw/issues/CF-452/documents/adr/452-backend-package-structure.md), [근거 2](../../raw/issues/CF-530/documents/form-analysis-structure.md)
> Updated: 2026-12-05

## 현재 상태

`formanalysis`는 기능별 패키지(`adapter/{field,preparation}`, `generic/{section,field,interaction}`, `policy`, `ai`,
`common`)로 나누고, 기능 안에서 `api`·`application`·`domain`·`infrastructure`로 나눈다. `domain`은 `application`을
보지 않고(요청 DTO를 읽는 것은 알려진 예외), 판정 어휘는 `common/domain/{binding,decision,match}`에 둔다.
`profileimport`도 같은 네 계층으로 나눴다. 그 밖의 모듈은 CF-452의 계층형 패키지를 유지한다. 요청·답 검증은
각 기능의 `application/validator`에 둔다.

Mongo에 `_class`가 저장되는 정책 저장 타입은 `MongoPolicyMappingConfiguration`의 옛 이름 별칭으로 읽고 써서,
데이터 마이그레이션 없이 옮겼다. `quality`의 `QualityRecord.payload` 타입은 별칭이 없어 옮기지 않는다.

## 변경 이유

CF-452의 계층별 한 벌 구조는 정적·범용·정책 코드를 한 패키지에 섞었고, `domain`이 DTO와 `application` 포트를
import했다. CF-530은 기능별로 나눠 경계를 드러내고 저장 데이터 호환은 별칭으로 지켰다. CF-40 validator 결정을
대체한 CF-452의 판단은 유지된다.
