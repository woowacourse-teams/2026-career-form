# 작업 유형별 설계 단계

> Topic: design-stages-by-work-type
> Status: Current
> Current: [CF-544 작업 유형별 설계 단계와 두 번의 사람 확정](../../raw/issues/CF-544/documents/adr/544-design-stages-by-work-type.md)
> History: [CF-544 작업 유형별 설계 단계와 두 번의 사람 확정](../../raw/issues/CF-544/documents/adr/544-design-stages-by-work-type.md)
> Updated: 2026-12-10

## 현재 상태

Issue는 작업 유형 다섯 개(서버·데이터, 제품 기능, 하네스·워크플로, 버그 수정, 문서·조사)
가운데 하나를 가진다. 사람이 지정하거나 AI가 분류하고 사람이 첫 확정에서 승인한다.

설계는 1 요구사항, 2 Core Entities, 3 API, 4 HLD, 5 Deep Dive, 6 설계 평가, LLD,
7 배포 전 정할 것 순서로 정하고, 유형마다 각 단계가 필수, 조건부, 생략 가운데 무엇인지
다르다. 단계가 끝날 때마다 검토 질문으로 단계 검토를 한다.

사람 확정은 1~6단계를 묶은 PRD·HLD 확정과, LLD와 배포 전 정할 것을 묶은 LLD 확정 두
번이다. 버그 수정과 문서·조사는 LLD 확정 한 번이다. LLD 확정이 `status:ready`다.

LLD 확정 뒤 개발 스킬은 Draft PR을 만들고 결과 확인을 제시할 때까지 사람을 기다리지
않는다. 사람을 기다리는 곳은 PRD·HLD 확정, LLD 확정, 결과 확인, 머지다.

## 변경 이유

사람 확정이 Issue 계약 한 번뿐이라 설계와 구현 계획이 따로 확정되지 않았고 구현 중에 세
번 멈췄다. 모든 작업에 같은 단계를 요구하면 하네스나 버그 수정에는 빈 단계가 많아, 단계
순서는 하나로 두고 유형에 따라 단계를 고르게 했다.

## 관련 지식

- [설계 단계 계약](design-stage-contract.md)
- [Issue 개발 흐름](issue-development-workflow.md)
- [ADR 작성 규약](adr-authoring.md)
- [저장소 스킬](repository-skills.md)
