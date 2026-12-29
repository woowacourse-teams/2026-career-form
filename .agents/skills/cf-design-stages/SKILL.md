---
name: cf-design-stages
description: >-
  Issue 계약의 설계 단계 섹션을 작업 유형에 맞는 기준으로 작성한다. 비기능 요구사항,
  Core Entities, API, HLD, Deep Dive, 설계 평가, 배포 전 정할 것을 무엇을 어디까지 적을지
  단계별 참고 문서에서 읽어 온다. "HLD 섹션 써줘", "이 작업의 Core Entities를 정리해줘",
  "배포 전 정할 것을 채워줘", "비기능 요구사항을 숫자로 적어줘"처럼 기획 중 설계 단계를
  작성하거나 cf-project-issue-planning이 단계를 진행할 때 사용한다. 작성한 섹션의 검토는
  cf-design-stage-review를, 구현 계획과 코드 작성은 cf-issue-workflow를 쓴다.
metadata:
  calls:
    - cf-design-stage-review
  portable: true
  external_dependencies: []
---

# Design Stages

Issue 본문의 설계 단계 섹션 하나를 작업 유형에 맞는 기준으로 작성한다. 유형별로 거칠 단계와
단계마다 꼭 적을 정보는 `harness/policies/design-stages.md`가 정본이고, 이 스킬은 그 단계를
어떻게 채우는지를 담는다.

## 1. 단계와 유형 확인

1. Issue 본문 `작업 유형` 섹션의 값을 읽는다. 없으면 `cf-project-issue-planning`으로 돌아가
   유형부터 정한다.
2. `harness/policies/design-stages.md`의 "작업 유형별 단계"에서 이번 단계가 필수, 조건부,
   생략 중 무엇인지 확인한다.
3. 생략이면 섹션을 만들지 않고 끝낸다.
4. 조건부이면 같은 문서의 "조건부 기준"에 해당하는지 판정한다. 해당하지 않으면 섹션에
   `해당 없음`과 이유 한 줄을 적고 끝낸다. 판정 근거는 확정 때 사람에게 함께 보여 준다.

## 2. 참고 문서 읽기

단계에 해당하는 문서 하나만 읽고, 그 안에서 작업 유형에 해당하는 절만 따른다.

| 단계 | 참고 문서 |
|---|---|
| 1 요구사항 | `references/requirements.md` |
| 2 Core Entities | `references/core-entities.md` |
| 3 API | `references/api.md` |
| 4 HLD | `references/hld.md` |
| 5 Deep Dive | `references/deep-dive.md` |
| 6 설계 평가 | `references/design-evaluation.md` |
| 7 배포 전 정할 것 | `references/pre-deploy.md` |

LLD는 `cf-project-issue-planning`이 커밋 단위 계획으로 작성한다.

참고 문서의 각 절에는 근거가 적혀 있다. "학습 자료"는 사람이 공부한 시스템 디자인 정리를
이 저장소에 맞게 옮긴 기준이고, "제안"은 AI가 만든 기준이라 사람이 PR 리뷰에서 확정한 것이다.

## 3. 섹션 작성

1. `harness/policies/design-stages.md`의 "단계별 필수 정보"에 있는 항목을 빠짐없이 적는다.
2. 참고 문서의 작성 순서와 "하지 않는 것"을 따른다.
3. 숫자는 가정과 함께 적는다. 모르는 값은 지어내지 않고 모른다고 적은 뒤 질문 후보로 둔다.
4. 실제 지원서 값, 계정, 세션 정보는 적지 않는다. 비식별 구조만 적는다.
5. 사람만 아는 정보가 필요하면 질문 하나를 하고 답을 받아 이어 쓴다. 저장소에서 확인할 수
   있는 사실은 묻지 않고 직접 확인한다.

## 4. 참고 문서가 다루지 않는 작업

참고 문서에 이 작업 유형이나 도메인에 맞는 절이 없으면 멈추지 않는다.

1. 가장 가까운 절의 형식을 빌려 이 작업에 맞는 작성 기준을 3~5줄로 제안한다.
2. 섹션 맨 위에 `작성 기준: AI 제안`과 제안한 기준을 적고 그 기준으로 섹션을 쓴다.
3. 제안한 기준은 다음 사람 확정에서 함께 승인받고, 결과 확인의 지식 후보에 넣는다.

## 5. 단계 검토로 넘기기

섹션을 쓰면 `cf-design-stage-review`로 그 단계의 검토 질문을 판정한다. 미충족이 있으면
사람을 기다리지 않고 고치고 다시 검토한다. 두 번 고쳐도 남은 미충족은 다음 사람 확정에서
검토 결과와 함께 보여 준다.
