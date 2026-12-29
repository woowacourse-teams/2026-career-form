# CF-530 승인 후보 스냅샷

> Issue: [CF-530](https://github.com/woowacourse-teams/2026-career-form/issues/530)
> Collected: 2026-12-05
> Approval-Digest: af046c3fe1663fb546e4a3a054cfe9ca4b68c2f3f92178ca7cc5727cb6d8fd32

작업 중 모은 후보 다섯 개의 원문이다. 사람이 2026-12-05 "둘 다 승인"으로 이슈 본문 갱신안과 함께 확정했다.

1. Mongo에 저장된 타입은 `_class` 별칭을 걸면 데이터 마이그레이션 없이 옮길 수 있다.
2. `formanalysis` 패키지 구조가 기능별 구조(`adapter`, `generic`, `policy`, `ai`, `common`)로 바뀌었다. CF-452의 옛 구조 설명을 대체한다.
3. 정책 없는 화면의 정적 분석은 AI를 부르지 않고 `LLM_UNAVAILABLE`로 답한다.
4. Spring AI는 OpenAI 상호작용 호출 한 곳에서만 쓰고, 실제 이점은 답장 양식(스키마) 자동 생성뿐이다.
5. JEV 요청의 선택지는 실행마다 키 순서가 달라지므로, 본문 비교는 키 순서를 무시해야 한다.
