# CF-552 답 캐시의 소유 위치

> Issue: [CF-552](https://github.com/woowacourse-teams/2026-career-form/issues/552)
> Collected: 2026-12-14
> Source-Revision: f5efcce4

승인 후보 원문은 [승인 후보 스냅샷](approved-candidates.md)에 있다. 이 문서는 CF-537 bundle의 "AI 호출 모듈과 자동 구성 스타터" 문서 가운데 답 캐시의 위치만 바꾼다. 그 밖의 모듈 경계, 스위치, 호출 기록, 재시도 서술은 CF-537 문서가 그대로 근거다.

## 결정

- `careerform-ai` 모듈의 호출 정책(`com.careerform.ai.policy`)에는 앱이 존재를 몰라도 되는 호출의 뒷일만 둔다. 지금은 429 재시도(`RetryPolicy`), 동시 호출 상한(`ConcurrencyLimitedChoiceModel`), 토큰 초과 반분(`TokenLimitSplitter`)이다.
- 답 캐시(`ChoiceAnswerCache`)는 앱의 `com.careerform.formanalysis.ai.analyzer.choice`에 둔다.
- 모듈은 Caffeine에 기대지 않는다. Caffeine은 앱의 `backend/build.gradle`만 선언한다.

## 이유

- 캐시 단위가 호출이 아니라 섹션이다. 섹션 하나를 칸 묶음으로 여러 번 묻고 모든 질문에 답을 받았을 때만 섹션 전체를 저장한다. 섹션은 지원서 분석의 개념이라 모듈이 알지 못한다.
- 키 만들기, 찾기, 모델 호출, 넣기의 순서가 모두 앱의 `ChoiceFieldAnalyzer`에 있고, 켤지와 기간, 크기도 앱의 `ChoiceAnalysisConfiguration`이 정한다. 모듈 안에는 이 캐시를 쓰는 코드가 없었다.
- 모듈에 있을 때는 생성자가 Caffeine의 `Ticker`를 받아 모듈이 Caffeine을 `api`로 내보내야 했다. 모듈을 쓰는 쪽이 메모리 캐시 라이브러리를 함께 떠안았다.

## 검토한 대안

- 키 계산만 모듈에 남기고 저장소만 옮기기: 모듈에 부르는 코드가 없는 클래스가 남는다. 이 모듈을 쓰는 서비스가 이 앱 하나라 고르지 않았다.
- 모듈에 저장소 인터페이스를 두고 Caffeine 구현을 스타터에 두기: 모듈 안에 인터페이스를 부를 코드가 없어 고르지 않았다.

## 다시 볼 때

- 이 모듈을 쓰는 두 번째 서비스가 답 캐시를 필요로 할 때
- 서버가 둘 이상이 되어 공유 캐시가 필요할 때

## 바뀌지 않은 동작

캐시 키(모델 이름, state, 선택 기준을 키 순서로 정렬한 SHA-256), 지표 `career.form.analysis.section.cache`와 `outcome` 태그, 설정 키 `career-form.analysis.jev.section-cache.*`와 기본값(켜짐, 7일, 5,000개)은 그대로다. 클래스 본문은 고치지 않고 패키지만 옮겼다.
