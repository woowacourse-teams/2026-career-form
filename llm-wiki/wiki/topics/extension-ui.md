# 확장 프로그램 프로필·지원서 패널 UI

> Topic: extension-ui
> Status: Current
> Current: [CF-669 확장의 주 동작 색과 온보딩 버튼](../../raw/issues/CF-669/documents/extension-action-colour.md)
> History: [CF-82 확장 프로그램 프로필·지원서 패널 UI](../../raw/issues/CF-82/documents/extension/extension-ui.md); [CF-368 사이드 패널의 선택형 값 라벨 표시, 반복 항목 구분, 패널 열기 단축키](../../raw/issues/CF-368/documents/side-panel-labels-entries-and-shortcut.md); [CF-547 확장 화면 시각 체계 통일과 결과 다시 보기](../../raw/issues/CF-547/documents/extension-visual-system-and-result-review.md); [CF-669 확장의 주 동작 색과 온보딩 버튼](../../raw/issues/CF-669/documents/extension-action-colour.md)
> Updated: 2027-01-02

## 현재 상태

CF-669부터 확장의 주 동작 색은 `#0f62fe`, 올리거나 누른 색은 `#0a4fd6`다. 공개 사이트는 이전 남색을 쓴다. 온보딩은 모서리 14px와 회색·테두리 보조 버튼을 쓰고 모든 버튼에 올림·눌림 효과를 둔다. 나머지 시각 체계는 CF-547 그대로다. 근거는 [CF-669 확장의 주 동작 색과 온보딩 버튼](../../raw/issues/CF-669/documents/extension-action-colour.md)를 따른다.

CF-547부터 확장 화면 전체가 `extension-theme.css`의 팔레트 하나를 쓰고 Apple식 체계는 폐기했다. 바탕은 중립 회색이고 하늘색은 강조와 버튼에만 쓰며 그림자는 얇다. 공개 사이트도 읽는 스타일시트는 확장 전용 토큰을 옛 값 fallback과 함께 읽는다. 패널 톱니바퀴는 프로필 관리를 바로 열고 단축키 안내는 닫기 버튼 툴팁에 있다(아래 헤더 안내 설명은 더 유효하지 않다). 결과 구역 확인은 체크박스이고, 결과 다시 보기는 워크플로를 mount한 채 숨겨 메모리로만 유지하며 패널을 닫으면 사라진다. 패널의 주 동작 버튼은 패널 폭에 맞추고, 남은 결과는 `방금 결과` 카드로 보이며, 패널 안 결과·오류 화면은 `돌아가기` 대신 헤더의 뒤로가기를 쓴다. 온보딩 단계는 카드 하나에 이전/다음이 마지막 줄로 들어가고 건너뛰기 링크는 없다. 알림 안내는 저절로 넘어가다 번호를 누르거나 키보드 초점이 들어오면 멈춘다. 프로필 관리의 가져오기와 백업은 폼 위 카드 두 장이고 예시 글자는 일부러 옅다. 패널 안 그림은 `web_accessible_resources`에 등록한 파일을 `chrome-extension://` 주소로 넘긴다. 근거는 [CF-547 확장 화면 시각 체계 통일과 결과 다시 보기](../../raw/issues/CF-547/documents/extension-visual-system-and-result-review.md)를 따른다.

프로필 탐색과 지원서 패널은 하늘색 바탕, 카라멜 동작 강조, 코코아 계열 텍스트 계층을 공유한다. 이 UI 계층은 저장·승인·쓰기 동작과 분리된다(CF-82).

자동 기입의 단일 패널 실행, 로딩과 종료 흐름은 [지원서 패널 안 자동 기입 흐름](autofill-panel-workflow.md)을 따른다.

## 사이드 패널의 값 표시, 반복 항목, 단축키 (2026-10-29)

페이지 안 패널, Chrome side panel, 랜딩 미리보기는 같은 `App`을 쓴다. 패널은 필드 정의의 선택지(`optionsFor` 우선)로 코드형 저장값(`region:seoul`, `attendance:day` 등)을 라벨로 보여 주고 라벨을 복사한다. 저장값은 코드 그대로이고 선택지에 없는 값은 그대로 보인다. 값으로 검색하지 않는 계약은 유지한다. 공통 함수는 `frontend/src/profile/field-display.ts`의 `optionLabel`·`fieldDisplayValue`이고 가져오기 검토 화면도 이를 쓴다.

반복 항목은 프로필 관리 카드와 같은 '섹션 라벨 + 범주 안 순번'(고등학교 1, 대학교 2) 소제목과 `role=group`으로 묶고, 옆에 학교명·시험명·자격증명 같은 식별 값을 보여 준다. 반복 항목 복사 버튼 이름은 '<소제목> <필드> 복사'다. 소제목은 검색 대상이 아니며 긴 기관명은 줄바꿈한다.

패널 열기·닫기 단축키는 manifest `commands._execute_action`(제안 키 `Alt+Shift+C`)이다. 팝업이 없어 툴바 클릭과 같은 `action.onClicked` 경로를 타며, 이 경로에서만 토글 메시지를 보내 페이지 안 패널이 열려 있으면 닫기 버튼과 같이 닫고 닫혀 있으면 연다. 런처 버튼 등 다른 경로의 열기 메시지는 계속 열기만 한다. 페이지 안 패널은 background에 메시지로 `commands.getAll()`을 요청하고 background는 `sender.id`를 확인한다. 할당 키가 있으면 헤더에 키를, 없으면 `chrome://extensions/shortcuts` 안내를 보이고, 읽기에 실패하면 안내를 숨긴다. `assert-build`와 `assert-zip`이 `commands`를 검사한다. 근거는 [CF-368 근거](../../raw/issues/CF-368/documents/side-panel-labels-entries-and-shortcut.md)를 따른다.

## 변경 이유

이전 남색 버튼이 흐려 보이고, 기준 색이 문서에 고정돼 새 화면에도 계속 쓰인다는 팀 의견으로 색을 바꿨다(CF-669).

화면마다 다른 색과 버튼 모양을 하나로 맞추고, 온보딩·프로필 관리·패널의 군더더기 안내를 줄여 달라는 사람 요청에 따랐다(CF-547).

마스코트의 색감을 반영하되 갈색이 화면을 지배하지 않도록 하고, 일반 확장 화면과 Shadow DOM 패널의 시각적 일관성을 유지한다(CF-82).

1.4.0 QA에서 패널이 선택형 값을 코드로 보여 주고 복사했고, 학교가 여러 개면 항목 구분 없이 이어졌으며, 패널을 여는 단축키가 없었다. 이후 같은 단축키와 툴바 아이콘으로 패널을 닫을 수도 있게 해 달라는 요청에 따라 토글로 바꿨다. 자동 기입이 쓰는 코드 저장값은 그대로 두고 표시와 복사만 라벨로 바꿨고, 반복 항목은 프로필 관리 화면과 같은 소제목으로 맞췄다(CF-368).
