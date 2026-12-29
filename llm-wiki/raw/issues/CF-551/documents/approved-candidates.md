# CF-551 승인 후보 스냅샷

> Issue: [CF-551](https://github.com/woowacourse-teams/2026-career-form/issues/551)
> Collected: 2026-12-16
> Approval-Digest: ec090f98063d3ddd16fd69098f6b91ccd701078575b67b99a63d1490df9a7abc

작업 중 모은 후보 네 개의 원문이다. 사람이 2026-12-16 "승인"으로 확정했다.

1. 범용 분석은 평소 JEV만 쓰고, 스위치를 켠 환경에서 거절·무응답·한도 초과·계정 문제 또는 서킷 열림일 때만 로그를 남기며 Perplexity Decider v1.3으로 넘긴다. 요청 오류, 입력 토큰 초과, JEV의 기권은 넘기지 않는다. CF-222 ADR의 '다른 공급자로 대체하지 않는다'를 이 조건의 명시적 폴백으로 바꾼다. 서킷 값과 근거, 대안, 한계는 ADR 551-explicit-provider-fallback에 남긴다. 반영 대상: CF-551 raw ADR(상태 승인됨), llm-wiki/wiki/topics/jev-single-analysis-provider.md
2. 공급자 실패는 다섯 분류(FailureKind)로 통일하고 재시도·폴백·서킷은 이 분류만 본다. 재시도가 서킷 바깥이라 서킷은 공급자에 보낸 시도를 센다. 폴백 답은 답 캐시에 저장하지 않는다. 요청 전체 시한은 응답 제한(폴백을 켜면 합)보다 짧을 수 없다. 반영 대상: llm-wiki/wiki/topics/ai-provider-call-layer.md
3. careerform-ai 모듈과 스타터를 앱의 com.careerform.ai 패키지로 합쳤다. 쓰는 곳이 앱 하나뿐이라 부품마다 어느 쪽에 둘지 정하는 비용만 남았기 때문이다. 앱 밖에서 쓸 일이 생기면 다시 나눈다. 반영 대상: llm-wiki/wiki/topics/backend-package-structure.md
4. 배포: 폴백 스위치는 개발 배포만 전달한다. 응답 제한, 시도 횟수, 느린 호출 기준, 서킷 최소 건수, 전체 시한은 세 배포 워크플로가 변수로 전달하고 없으면 기본값을 쓴다. JEV 응답 제한을 올려 되돌릴 때는 전체 시한도 함께 올린다. 공급자 코드 지문 경로는 backend/src/main/java/com/careerform/ai다. 반영 대상: llm-wiki/wiki/topics/deployment-runbook.md
