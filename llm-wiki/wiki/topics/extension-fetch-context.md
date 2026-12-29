# 확장 품질 보고의 fetch 호출 문맥

> Topic: extension-fetch-context
> Status: Current
> Current: [CF-558 이름만 남은 staging과 개발 서버 기준 확인](../../raw/issues/CF-558/documents/staging-name-only.md)
> History: [CF-183 fetch 호출 문맥](../../raw/issues/CF-183/documents/extension-fetch-context.md); [CF-558 이름만 남은 staging과 개발 서버 기준 확인](../../raw/issues/CF-558/documents/staging-name-only.md)
> Updated: 2026-12-20

## 현재 상태

브라우저 fetch를 클래스 속성으로 보관한 품질 보고 경계에서는 `fetcher.call(globalThis, ...)`로 전역 수신자를 명시한다. 회귀 테스트는 전역 문맥을 요구하는 fetch 경계와 POST 요청 계약, 204 응답을 확인한다. 확장을 다시 불러온 뒤 개발 서버로 하는 확인은 사람이 한다.

## 변경 이유

분석은 성공해도 보고용 fetch 호출 문맥이 클래스 인스턴스이면 브라우저 수신자 검증에서 실패할 수 있다. 수정 전 회귀 테스트 실패, 수정 후 통과와 당시 스테이징 서버에서 Console로 보정한 뒤 확인한 204를 근거로 한다. 2026-12-19에 스테이징 서버가 없어져 확인할 곳을 개발 서버로 바꿨다.
