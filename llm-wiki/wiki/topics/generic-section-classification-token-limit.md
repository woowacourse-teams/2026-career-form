# 범용 영역 분류의 토큰 한도 분할 재질문

> Topic: generic-section-classification-token-limit
> Status: Current
> Current: [CF-561 범용 영역 분류의 토큰 한도 분할 재질문](../../raw/issues/CF-561/documents/section-classification-token-limit.md)
> History: [CF-561 범용 영역 분류의 토큰 한도 분할 재질문](../../raw/issues/CF-561/documents/section-classification-token-limit.md)
> Updated: 2026-12-21

## 현재 상태

범용 영역 분류(`ChoiceSectionAnalyzer`)는 영역마다 질문 하나를 만들고 질문마다 지시문과 범주 기준 전체를 되풀이한다. 입력이 영역 수에 비례해 커지므로 영역이 많은 지원서는 공급자의 입력 토큰 한도를 넘을 수 있다.

토큰 한도 초과(`TokenLimitExceededException`)면 칸 분석과 같은 `TokenLimitSplitter("GENERIC_SECTIONS")`로 질문 묶음을 반으로 나눠 다시 묻는다. 한도 안 요청은 한 번만 묻는다. 질문 id는 전체 영역에 한 번만 붙이고, 나눈 호출에도 전체 영역 state를 보내 상위 영역 참조가 유지된다. 질문 하나로도 넘는 영역만 답 없이 두어 그 영역만 ABSTAIN이 된다. 그 밖의 공급자 실패(`AnalysisFailedException`)는 재시도 없이 모든 영역을 ABSTAIN으로 돌려준다. 지시문, 범주 기준 문구, API 계약은 그대로다.

로그는 `GENERIC_SECTIONS_TOKEN_LIMIT_SPLIT questions=N halves=A+B`와 `GENERIC_SECTIONS_TOKEN_LIMIT_ABSTAINED questions=1`이다. 영역 60개 요청의 로컬 실측에서 호출이 1회에서 3회(60개 실패, 30+30 성공)로, 응답이 0.46초에서 1.76초로 늘었고 확신도 0인 영역은 60개에서 0개가 됐다.

영역 수로 미리 나누기는 안전한 수의 근거가 없어 쓰지 않았다. 범주 기준 줄이기(프롬프트 재평가 필요)와 확장이 보이지 않는 단계의 영역을 빼기(숨은 칸 드러내기 흐름 영향)는 후속 후보다.

서버 분류 수정은 API 응답뿐 아니라 실제 기입 결과로 확인한다. 이 수정만으로는 입력 완료 칸 수가 바뀌지 않았고, 남은 원인(미리 그려진 반복 줄 미인식)은 CF-564가 다뤘다. 상세는 [CF-561 근거](../../raw/issues/CF-561/documents/section-classification-token-limit.md)를 따른다.

## 변경 이유

#232는 토큰 한도 초과도 분할 없이 모든 영역을 ABSTAIN으로 돌려주게 했다. 영역이 잘게 나뉜 지원서에서 영역 약 60개가 한 번에 오자 공급자가 거절했고, 서버가 프로필과 연결한 칸까지 영역 미확정으로 남았다. CF-561은 칸 분석이 이미 쓰던 분할 재질문을 영역 분류에도 적용해 이 동작을 대신했다.

## 관련 주제

- [범용 전용 API 분리와 섹션 범주별 칸 매칭](generic-api-section-category-matching.md)
- [범용 섹션 분석 캐시: 확장 쪽과 서버 쪽](generic-section-analysis-cache.md)
