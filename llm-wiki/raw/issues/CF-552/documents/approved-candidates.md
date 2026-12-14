# CF-552 승인 후보 스냅샷

> Issue: [CF-552](https://github.com/woowacourse-teams/2026-career-form/issues/552)
> Collected: 2026-12-14
> Approval-Digest: 905b392c485906081c6adb10b32a0ec69729575a73fad2f96ac5054e85c0b3ab

작업 중 모은 후보 한 개의 원문이다. 사람이 2026-12-14 "승인"으로 확정했다.

1. careerform-ai 모듈의 호출 정책에는 앱이 존재를 몰라도 되는 호출의 뒷일(429 재시도, 동시 호출 상한, 토큰 초과 반분)만 둔다. 답 캐시(ChoiceAnswerCache)는 캐시 단위가 섹션이고 키 만들기, 찾기, 넣기를 앱의 ChoiceFieldAnalyzer가 직접 하므로 앱의 formanalysis.ai.analyzer.choice 패키지에 둔다. 모듈은 Caffeine에 기대지 않는다. 반영 대상: llm-wiki/wiki/topics/ai-provider-call-layer.md 의 현재 상태(답 캐시의 위치)와 CF-552 raw.
