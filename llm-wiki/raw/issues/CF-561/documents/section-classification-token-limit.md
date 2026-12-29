# 범용 영역 분류의 토큰 한도 분할 재질문

> Issue: [CF-561](https://github.com/woowacourse-teams/2026-career-form/issues/561)
> Collected: 2026-12-21
> Approval-Digest: 421760127995a1a31ba3878cb6274758d5ba9178c17f2a25ffa6b0039192213b
> Source-Revision: efdd8bce

[승인 후보 스냅샷](approved-candidates.md)의 후보 1~5을 정리했다. 실제 지원값, 사이트 이름, 화면 원문, 선택자는 적지 않는다.

## 원인

범용 영역 분류(`ChoiceSectionAnalyzer`)는 영역마다 질문 하나를 만들고, 질문마다 지시문과 범주 기준 전체를 되풀이한다. 그래서 입력이 영역 수에 비례해 커진다. 여러 단계가 한 문서에 있고 영역이 잘게 나뉜 지원서에서 영역 약 60개가 한 번에 오자 공급자가 입력 토큰 한도로 거절했다(HTTP 400 max_tokens_exceeded). 수정 전에는 서비스가 이 예외를 받아 모든 영역을 ABSTAIN(확신도 0)으로 돌려줬다. 확장에서는 서버가 프로필과 연결한 칸도 영역 미확정(CATEGORY_UNCONFIRMED)으로 남았다.

## 결정

토큰 한도 초과(`TokenLimitExceededException`)면 칸 분석과 같은 `TokenLimitSplitter("GENERIC_SECTIONS")`로 질문 묶음을 반으로 나눠 다시 묻는다. 질문 id는 전체 영역에 한 번만 붙이고, 나눈 호출에도 전체 영역 state를 보내 상위 영역 참조가 유지된다. 질문 하나로도 넘는 영역만 답 없이 두어 그 영역만 ABSTAIN이 된다. 그 밖의 공급자 실패(`AnalysisFailedException`)는 지금처럼 재시도 없이 모든 영역을 ABSTAIN으로 돌려준다. #232의 "토큰 한도 초과도 분할 없이 전체 ABSTAIN" 동작을 대신한다. 지시문, 범주 기준 문구, API 계약은 바꾸지 않았다.

쓰지 않은 대안: 영역 수로 미리 나누기는 안전한 영역 수의 근거가 없어 쓰지 않았다. 실패할 때만 나누면 보통 화면의 호출 수가 그대로다. 질문마다 되풀이되는 범주 기준 줄이기는 프롬프트가 바뀌어 분류 정확도 평가를 다시 해야 한다. 확장이 보이지 않는 단계의 영역을 요청에서 빼기는 숨은 칸 드러내기 흐름에 영향이 있다. 뒤의 둘은 후속 후보다.

## 실측

로컬 백엔드에 실측 영역 60개 요청을 수정 전후 1회씩 보냈다(값 미기록). 수정 전 ABSTAIN 60개, 호출 1회, 0.46초. 수정 후 확신도 0인 영역 0개, 호출 3회(60개 실패, 30+30 성공), 1.76초. 로그는 `GENERIC_SECTIONS_TOKEN_LIMIT_SPLIT questions=N halves=A+B`와 `GENERIC_SECTIONS_TOKEN_LIMIT_ABSTAINED questions=1`이다.

## 교훈

서버 수정만으로는 화면 결과가 달라지지 않았다. 저장본 화면에서 영역 미확정 칸은 실행당 약 70칸에서 약 2칸으로 줄었지만 입력 완료는 수정 전후 모두 2칸이었다. 확장 쪽에 다른 원인(미리 그려진 반복 줄 미인식, CF-564)이 남아 있었다. 서버의 분류 수정은 API 응답뿐 아니라 실제 기입 결과로 확인해야 한다.
