# 설계 단계 계약

> Topic: design-stage-contract
> Status: Current
> Current: [CF-544 설계 단계 계약의 확정본과 검토 질문, 해당 없음 규칙](../../raw/issues/CF-544/documents/design-stage-contract.md)
> History: [CF-544 설계 단계 계약의 확정본과 검토 질문, 해당 없음 규칙](../../raw/issues/CF-544/documents/design-stage-contract.md)
> Updated: 2026-12-10

## 현재 상태

유형별 단계 표, 조건부 기준, 단계별 필수 정보, 검토 질문, 사람 대기 지점의 확정본은
`harness/policies/design-stages.md`다. `harness/lib/design_stages.py`가 같은 표를 코드로
두고, 두 곳이 다르면 테스트가 실패한다. 스킬은 표와 검토 질문을 복사하지 않고 정책 문서를
읽는다.

검토 질문은 시스템 디자인 학습 자료가 단계 끝에 다시 묻는 질문을 일반화해 옮긴 것이고
원문과 그림은 저장소에 두지 않는다. 질문마다 근거를 `학습 자료`, `학습 자료 본문`,
`제안`으로 표기한다. 5 Deep Dive와 6 설계 평가는 본문에서 도출했고 LLD는 제안이다.

조건부 섹션은 `해당 없음`과 이유를 적을 수 있다. 필수 섹션은 `해당 없음`으로 둘 수 없고,
`비기능 요구사항`(이유 필요), `수동 검증`, `위험 작업`만 예외다.

## 변경 이유

같은 표를 스킬, 검증기, 문서가 따로 가지면 한쪽이 낡는다. 확정본을 하나로 두고 코드와의
일치를 테스트로 묶었다.

## 관련 지식

- [작업 유형별 설계 단계](design-stages-by-work-type.md)
- [스킬 정본과 사본](skill-source-and-mirror.md)
