# 범용 고정 반복 줄 인식과 여러 표 충돌 판정

> Topic: generic-fixed-repeat-rows
> Status: Current
> Current: [CF-568 나뉜 묶음의 줄 추가와 넣지 못한 항목 표시](../../raw/issues/CF-568/documents/split-block-rows.md)
> History: [CF-564 범용 고정 반복 줄 인식과 여러 표 충돌 판정](../../raw/issues/CF-564/documents/fixed-repeat-rows.md); [CF-566 범용 바깥 묶음 제목 문맥과 묶음 단위 항목 배정](../../raw/issues/CF-566/documents/block-heading-context.md); [CF-568 나뉜 묶음의 줄 추가와 넣지 못한 항목 표시](../../raw/issues/CF-568/documents/split-block-rows.md)
> Updated: 2026-12-22

## 현재 상태

범용 수집은 추가 버튼 없이 처음부터 그려진 반복 줄도 반복 묶음으로 잡는다. `implicit-repeat-rows.ts`의 `fixedRepeatGroup`이 같은 부모의 형제 줄을 묶는 조건은 모두 만족해야 한다. 줄 2개 이상, 줄마다 `rowSignature`가 같음, 모든 칸에 name이 있음, 숫자를 지운 name이 같고 원래 name은 줄마다 다름, 부모에 직접 붙은 칸 없음, 안에 추가 버튼 없음, template 안이 아님, 줄이 fieldset이나 role=group이 아님, 줄마다 그려진 칸 2개 이상, 기존 탐지와 겹치지 않음. 추가 버튼에서 시작한 묶음이 겹치는 고정 묶음보다 우선한다.

묶인 줄은 기존 암묵 반복 줄 경로로 줄 순번과 줄 수를 받는다. 줄이 항목보다 많으면 `spareRows` 분기가 줄 i를 프로필 항목 i에 연결하고 남는 줄은 비운다. CF-566부터 남는 줄은 자기 줄 순번을 유지해 다른 항목의 값이 저장값으로 보이지 않고 결과 화면에서 "등록된 정보 없음"이 된다. 줄이 항목보다 적으면 `repeat-count-mismatch`로 막는다.

CF-566부터 한 프로필 항목이 여러 바깥 묶음(`enclosingBlockHeading`의 컨테이너, 없으면 반복 묶음)에서 연결되면 먼저 묶음 단위로 가른다. 그 항목의 식별 칸(`CATALOG_IDENTITY_KEY`: name, schoolName, testName)이 연결된 묶음이 항목을 가지고, 그런 묶음이 없을 때만 선택지 일치 묶음을 본다. 두 묶음이 같은 선택지를 가질 수 있어 식별 칸을 먼저 본다. 주인이 정확히 하나가 아니면 묶음 단위로는 가르지 않는다.

주인 묶음 안에서 한 프로필 항목이 서로 다른 반복 묶음의 줄에 연결되면 선택지 증거가 있는 묶음이 정확히 하나일 때만 그 묶음을 남긴다. 증거는 입력 가능한 SELECT_OPTION 또는 CHECK_RADIO 칸에서 프로필 값과 같은 선택지가 정확히 하나인 것이고, 글자 입력 칸은 증거가 아니다. 그 밖에는 모두 막는다. 한 묶음 안의 중복 거부는 그대로다. 다른 묶음이나 표에 배정돼 빠진 칸은 `entryOfOtherGroup`을 달고 항목과 값을 지워, 확인 필요가 아니라 "등록된 정보 없음"으로 분류된다. 거부와 판정은 `repeat-duplicate-binding {category, count[, resolvedBy: "option-match"]}` 로그에 범주와 개수만 남긴다.

화면 순서로 항목 나눠 주기, 표 제목 글자로 표 가르기, 숫자 없는 name의 줄 묶기는 쓰지 않았다. 단계별 고정 학력 묶음은 CF-566의 묶음 단위 배정으로 풀렸다. 다만 숨은 단계 묶음은 그것을 드러내는 라디오가 서버에서 연결될 때만 나타나 입력되며, 이 연결은 때에 따라 달라진다(CF-568 기록). 글자 입력만 있는 두 표의 한 항목 공유, 숫자 없는 name은 여전히 막힌다. 뜻이 다른 두 줄이 번호만 다른 name을 쓰면 잘못 묶일 수 있고, 서버가 그 칸을 반복 범주로 연결했을 때만 영향이 있다.

지원서 구조 저장본의 로컬 실측에서 입력 완료가 2칸에서 10칸, 13칸으로 늘었다. CF-566 뒤 같은 저장본에서 그 라디오가 연결됐을 때 23칸이 됐다. 두 번째 실제 사이트에서는 확인하지 않았다. 상세는 [CF-564 근거](../../raw/issues/CF-564/documents/fixed-repeat-rows.md), [CF-566 근거](../../raw/issues/CF-566/documents/block-heading-context.md), [CF-568 근거](../../raw/issues/CF-568/documents/split-block-rows.md)를 따른다.

## 변경 이유

반복 줄 탐지가 표시 속성, `-item` 클래스, legend가 같은 fieldset, 추가 버튼에서만 시작해 미리 그려진 줄에는 줄 순번이 없었다. 모든 줄이 프로필 항목 0번에 붙고 중복 거부가 로그 없이 전부 막아, CF-561의 영역 분류 수정 뒤에도 입력 결과가 바뀌지 않았다. 줄 경계를 name 번호로 증명할 때만 묶어 기존 안전 분기를 그대로 쓰게 했다. CF-566은 학력 단계별 묶음처럼 같은 선택지를 가진 묶음끼리 한 항목을 두고 겹치는 경우를 식별 칸 증거로 가렸다.

## 관련 주제

- [범용 구조 반복 실행과 학력 행 격리](generic-structure-loop.md)
- [범용 검토 화면의 3단계 표시](generic-review-tiers.md)
- [범용 바깥 묶음 제목 문맥과 묶음 단위 항목 배정](generic-block-heading-context.md)
