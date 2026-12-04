# CF-523 승인 후보 스냅샷

> Issue: [CF-523](https://github.com/woowacourse-teams/2026-career-form/issues/523)
> Collected: 2026-12-02
> Approval-Digest: 2e024cfa1a78962604f6f1c9bcec2ef2fccaf66502a968a8dd993e2463fa8738

worktree 체크포인트에 기록한 후보 한 개의 원문이다. 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해. 메모리에 박아놔"라고 말해 에이전트가 자동 승인했다.

1. 에이치닷 MRS2 공용 템플릿 resources-2.0.3a는 검색 위젯 코드 입력(academyCode·majorCode·licenseCode·languageExamCode)과 현주소 zipCode를 class 없는 type=hidden으로 그린다(이전: type=text class=hidden). 확인한 MRS2 테넌트 7곳이 모두 2.0.3a이고 두 테넌트 템플릿이 바이트 단위로 같았다. 정적 경로는 코드 입력을 두 형식(type=text+hidden 클래스, class 없는 type=hidden)으로만 인정하고 나머지 위젯 구조 조건은 그대로 둔다. 결과 선택 뒤 사이트는 코드 값을 넣고 jQuery .blur()로 linkedForm을 적용한다. 수정 전에는 학교명·전공명·자격증·어학시험 검색 칸이 control-missing으로 수집에서 빠졌다.
