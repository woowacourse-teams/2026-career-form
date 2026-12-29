# 범용 분석 provider의 JEV 단일화

> Topic: jev-single-analysis-provider
> Status: Current
> Current: [CF-551 명시적 폴백과 서킷 브레이커](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)
> History: [범용 분석 provider의 JEV 단일화 ADR 초안](../../raw/issues/CF-222/documents/adr/222-jev-single-analysis-provider.md); [CF-551 명시적 폴백과 서킷 브레이커](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)
> Updated: 2026-12-16

## 현재 상태

평소 범용 분석 provider는 JEV 하나이고 공급자에는 비식별 구조만 보낸다. JEV가 답하지 못할 때는 스위치를 켠 환경에서만, 정한 실패와 서킷 열림에 한해 로그를 남기며 Perplexity Decider v1.3으로 넘긴다. JEV의 기권은 대체하지 않는다([CF-551 근거](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)). 채움 양 한계와 전송, 보관, 학습 정책 미검증 위험은 검증된 사실이 아니라 위험으로만 기록한다. OpenAI 제거는 평가에서 비열위가 확인된 뒤에만 한다.

## 변경 이유

공급자 단일화는 데이터 경계와 제품 품질에 장기적으로 영향을 주므로 조건과 위험을 함께 남긴다. 상세 근거와 대안은 ADR을 따른다. CF-222 ADR은 제안됨 상태다. CF-551은 JEV 장애 때 세 기능이 함께 멈추는 문제를 줄이려고, CF-222의 "다른 공급자로 대체하지 않는다"를 조건을 정한 명시적 폴백으로 바꿨다.
