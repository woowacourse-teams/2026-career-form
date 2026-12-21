# CF-551 Knowledge Bundle

> Issue: CF-551
> Collected: 2026-12-16
> Approval-Digest: ec090f98063d3ddd16fd69098f6b91ccd701078575b67b99a63d1490df9a7abc
> Source-Revision: 8f84c533

승인 digest는 [후보 네 개 스냅샷](documents/approved-candidates.md)의 후보 digest이며 사람이 2026-12-16 "승인"으로 확정했다. payload는 폴백을 허용하는 조건과 서킷 값, 코드 위치, 배포에서 값을 바꾸는 방법을 정한 ADR 하나다. 실제 지원값, 계정, 세션, 키 값, 대화 전문은 포함하지 않는다.

## ai-provider-call-layer

> Payload: [CF-551 명시적 폴백과 서킷 브레이커](documents/adr/551-explicit-provider-fallback.md)
> Supersedes: [CF-552 답 캐시의 소유 위치](../CF-552/documents/answer-cache-ownership.md)

## backend-package-structure

> Payload: [CF-551 명시적 폴백과 서킷 브레이커](documents/adr/551-explicit-provider-fallback.md)
> Supersedes: [CF-537 AI 호출 모듈과 자동 구성 스타터](../CF-537/documents/ai-module-split.md)

## deployment-runbook

> Payload: [CF-551 명시적 폴백과 서킷 브레이커](documents/adr/551-explicit-provider-fallback.md)
> Supersedes: [CF-558 스테이징 서버 없는 배포 흐름](../CF-558/documents/release-without-staging.md)

## jev-single-analysis-provider

> Payload: [CF-551 명시적 폴백과 서킷 브레이커](documents/adr/551-explicit-provider-fallback.md)
> Supersedes: [범용 분석 provider의 JEV 단일화 ADR 초안](../CF-222/documents/adr/222-jev-single-analysis-provider.md)
