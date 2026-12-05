# AI 호출 계층과 공급자 요청 본문 비교

> Topic: ai-provider-call-layer
> Status: Current
> Current: [CF-530 formanalysis 기능별 구조와 AI 호출 계층](../../raw/issues/CF-530/documents/form-analysis-structure.md)
> History: [근거 1](../../raw/issues/CF-530/documents/form-analysis-structure.md)
> Updated: 2026-12-05

## 현재 상태

서비스는 형식별 분석기(`Choice*Analyzer`, `StructuredInteractionAnalyzer`)를 거치고, 분석기는 모델 포트
(`ChoiceModel`, `StructuredOutputModel`)만 안다. 공급자는 `AnalysisProvider` 묶음으로 `AnalysisProviderRegistry`에서
설정 이름으로 고른다.

Spring AI는 OpenAI 상호작용 판정 한 곳에서만 쓰고, 실제로 덜어낸 일은 출력 record에서 OpenAI strict 응답 스키마를
만드는 일이다. JEV와 선택지 형식의 OpenAI 호출은 Java `HttpClient`로 직접 부른다. 병렬 요청 전체 시한은 Spring AI가
제공하지 않아 우리 코드가 맡아야 한다.

공급자 요청 본문은 develop에서 뽑은 정답과 비교해 고정한다. JEV 선택지 맵은 JVM마다 키 순서가 달라질 수 있어
객체 키 순서만 무시하고 배열 순서는 그대로 본다.

## 변경 이유

CF-530에서 구조를 옮기는 동안 공급자 요청이 바뀌지 않았음을 보이려고 비교 테스트를 만들었고, Spring AI를 계속
쓸지 판단하려고 실제 사용 범위를 정리했다.
