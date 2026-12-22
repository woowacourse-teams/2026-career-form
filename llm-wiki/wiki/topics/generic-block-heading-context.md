# 범용 바깥 묶음 제목 문맥과 묶음 단위 항목 배정

> Topic: generic-block-heading-context
> Status: Current
> Current: [CF-568 나뉜 묶음의 줄 추가와 넣지 못한 항목 표시](../../raw/issues/CF-568/documents/split-block-rows.md)
> History: [CF-566 범용 바깥 묶음 제목 문맥과 묶음 단위 항목 배정](../../raw/issues/CF-566/documents/block-heading-context.md); [CF-568 나뉜 묶음의 줄 추가와 넣지 못한 항목 표시](../../raw/issues/CF-568/documents/split-block-rows.md)
> Updated: 2026-12-22

## 현재 상태

범용 칸 문맥은 가장 가까운 제목에 더해 바깥 묶음 제목 하나를 `section-heading` 라벨로 담는다. `semantic-context.ts`의 `enclosingBlockHeading`이 칸의 줄 위에서(줄이 없으면 칸의 가장 가까운 제목 위에서) 제목이 하나뿐인 첫 컨테이너를 고른다. 페이지 제목에 닿으면 담지 않고, 같은 글자는 두 번 담지 않으며, 깊이 8까지만 본다. 범용 문맥 함수(`genericContextLabels`)에서만 쓰고 정적 경로의 `contextLabels`는 그대로다.

섹션 답 캐시 키(`generic-analysis.ts`의 `cacheKey`)는 칸마다의 `section-heading` 라벨을 담는다. 모양이 같아도 묶음이 다른 섹션은 따로 묻는다. 숫자는 정규화해 번호만 다른 반복 줄은 답을 함께 쓴다.

같은 바깥 묶음 컨테이너로 한 프로필 항목이 여러 묶음에 연결됐을 때 어느 묶음에 배정하는지는 [고정 반복 줄 인식과 여러 표 충돌 판정](generic-fixed-repeat-rows.md)에 있다.

날짜 대상 판정(`field-grading.ts`의 `isNonDateField`)은 `type=month` 입력도 날짜 대상 칸으로 인정한다. 범용 쓰기 경로에서 step 속성이 없는 `type=number` 입력은 저장된 소수 값을 받는다(사용자 결정 2026-12-21). `native-executor.ts`의 `validNumberInput`이 기존 `strict` 신호(LLM_SUGGESTED)로 판단하고, step을 명시한 칸, min·max 검사, 정적 경로는 검사를 유지한다. 브라우저가 그 값을 유효하지 않다고 표시할 수 있다(stepMismatch).

모든 범용 사이트의 분석 요청이 바뀐다. 실측 화면에서 204칸 중 199칸, 다른 기준 구조 1종에서 134칸 중 83칸에 라벨이 더해졌다. 서버 답 캐시가 새로 채워지고 서버 연결 정확도는 다시 평가하지 않았다. 정적 어댑터의 요청과 쓰기 검사는 바뀌지 않는다.

저장본 로컬 실측에서 입력 완료가 13 → 18 → 23, 확인 필요가 23 → 14 → 9, 쓰기 실패가 1 → 0이 됐다. 두 번째 실제 사이트에서는 확인하지 않았다. 고등학교 묶음 입력과 23칸은 숨은 단계 묶음을 드러내는 라디오가 서버에서 연결될 때의 결과다. 칸 설명이 똑같은데 2026-12-21에는 연결됐고(확신도 0.41) 2026-12-22에는 연결되지 않았다(0.5). 연결되지 않으면 그 묶음이 나타나지 않고 확인 필요에도 나오지 않는다([CF-568 근거](../../raw/issues/CF-568/documents/split-block-rows.md)). 상세는 [CF-566 근거](../../raw/issues/CF-566/documents/block-heading-context.md)를 따른다.

CF-568부터 구조 반복 실행도 같은 `enclosingBlockHeading` 컨테이너로 나뉜 섹션을 한 단위로 합친다. 조건은 [범용 구조 반복 실행과 학력 행 격리](generic-structure-loop.md)에 있다.

## 변경 이유

칸 문맥에 가장 가까운 제목만 있어 학력 단계별 묶음 같은 큰 묶음 안의 칸은 서버가 단계를 알 수 없었다. 로그의 요청에 묶음 제목만 더해 다시 보내자 연결이 바로잡혀, 확장에서 단계 글자를 해석하거나(`fixedStageKey` 확장) 백엔드 프롬프트를 바꾸지 않고 문맥을 더하는 쪽을 골랐다. 연·월 입력을 뺀 것은 기록된 결정이 아니었고, step 없는 숫자 칸은 사용자가 소수 값 입력을 골랐다.

## 관련 주제

- [범용 폼 컨텍스트 수집](generic-form-context.md)
- [범용 수집의 페이지 이름 제외](generic-page-title-exclusion.md)
- [범용 섹션 분석 캐시: 확장 쪽과 서버 쪽](generic-section-analysis-cache.md)
- [범용 날짜 형식](generic-date-format.md)
