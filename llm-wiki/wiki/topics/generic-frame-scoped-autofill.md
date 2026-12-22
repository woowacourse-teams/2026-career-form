# 범용 frame 안 지원서 자동 기입

> Topic: generic-frame-scoped-autofill
> Status: Current
> Current: [CF-559 같은 출처 frame 안 지원서의 자동 기입 실행 위치](../../raw/issues/CF-559/documents/adr/559-frame-scoped-autofill.md)
> History: [CF-559 같은 출처 frame 안 지원서의 자동 기입 실행 위치](../../raw/issues/CF-559/documents/adr/559-frame-scoped-autofill.md)
> Updated: 2026-12-20

## 현재 상태

자동 기입 content script는 `allFrames`로 모든 http(s) frame에서 실행된다. 모든 인스턴스가 최상위 문서에 같은 선택 함수 `selectAutofillFrame`(`frontend/src/extension/autofill-frame-selection.ts`)을 적용한다. 최상위가 generic이고 채울 칸이 없으며, 보이는 같은 출처 web frame 가운데 채울 칸이 있는 frame이 정확히 하나일 때만 그 frame이 담당이다. 그 밖에는 최상위가 지금처럼 처리하고 하위 frame은 휴면한다.

담당 frame은 툴바·단축키 runtime 메시지에 응답하고 기존 범용 엔진을 자기 realm에서 그대로 실행한다. 담당 frame 문서가 generic이 아니면 background를 거쳐 최상위(`frameId: 0`)가 처리한다. 명령 경로는 확장 runtime 메시지만 쓰며, 페이지가 위조할 수 있는 `window.postMessage`는 쓰지 않는다. 실행 정책 요청과 주소 포트는 탭 최상위와 같은 origin의 하위 frame만 허용한다.

frame 판정 코드는 `instanceof`를 쓰지 않는다. 다른 frame 요소는 다른 realm의 생성자를 가져 `instanceof`가 false가 되고, 수집·쓰기의 안전 가드가 열리기 때문이다. frameset 최상위 문서에 그린 UI는 보이지 않으므로 런처와 패널은 지원서 frame 안에 둔다.

한계: 다른 출처 frame 안 지원서, 최상위와 frame 양쪽에 칸이 있는 페이지는 지원하지 않는다. 정책은 실행 문맥마다 따로 설치돼 드문 정책 페이지에서 최상위와 frame이 다르게 판단할 수 있다. 하위 frame마다 약 2.6MB 스크립트가 평가된다.

## 변경 이유

같은 출처 frame(특히 frameset) 안에 지원서를 둔 사이트에서 자동 기입이 0건이었다. 버린 대안(최상위 패널의 직접 수집, postMessage 위임)과 근거는 [CF-559 ADR](../../raw/issues/CF-559/documents/adr/559-frame-scoped-autofill.md)에 있다.

## 관련 주제

- [지원서 패널 안 자동 기입 흐름](autofill-panel-workflow.md)
- [범용 폼 컨텍스트 수집](generic-form-context.md)
