# 백엔드 코드 컨벤션

> Topic: backend-code-conventions
> Status: Current
> Current: [현재 근거](../../raw/issues/CF-452/documents/backend-code-conventions.md)
> History: [근거 1](../../raw/issues/CF-452/documents/backend-code-conventions.md)
> Updated: 2026-12-01

## 현재 상태

백엔드 main 코드는 import 순서, 140자, 한 줄 한 문장, 생성자 주입, 멤버 사이 빈 줄, `dto/request`·`dto/response`
배치를 따른다. record의 판정 메서드는 `is`, `get` 접두사를 쓰지 않는다. 리뷰에는
`cf-backend-convention-review` 스킬을 사용한다.

## 변경 이유

기준 문서가 없어 파일마다 형식이 달랐고, `isX()` 메서드가 직렬화 결과를 바꾸는 함정이 있었다.
