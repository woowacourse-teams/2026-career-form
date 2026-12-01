# 백엔드 패키지 구조와 책임 경계

> Topic: backend-package-structure
> Status: Current
> Current: [현재 근거](../../raw/issues/CF-452/documents/adr/452-backend-package-structure.md)
> History: [근거 1](../../raw/issues/CF-452/documents/adr/452-backend-package-structure.md)
> Updated: 2026-12-01

## 현재 상태

`formanalysis`는 `api`, `application`, `domain`, `infrastructure`, `config`, `exception`으로 나누고 그 밖의 모듈은
계층형 패키지를 쓴다. 요청·답 검증은 `application/validator`에 둔다. CF-40의 standalone validator 금지를
대체하는 결정이며, **CF-40 작성자와 승인자의 확인 전이라 제안 상태다.**

## 변경 이유

CF-40이 전제한 작은 파일 수가 맞지 않게 됐고, 서비스 하나에 여러 책임이 쌓였다.
