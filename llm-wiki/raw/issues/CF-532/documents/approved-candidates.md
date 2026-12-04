# CF-532 승인 후보 스냅샷

> Issue: [CF-532](https://github.com/woowacourse-teams/2026-career-form/issues/532)
> Collected: 2026-12-04
> Approval-Digest: 300d2eeef2a3bcd7301728b0f63de9df6123ab7a00dd3562427f1aa49b161549

worktree 체크포인트에 기록한 후보 한 개의 원문이다. 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해. 메모리에 박아놔"라고 말해 에이전트가 자동 승인했다.

1. adapter-hplace: 에이치닷 MRS2 대학교 본교/분교 라디오(college[i].headOrBranch, 01=본교, 02=분교)는 학위구분 선택 뒤 활성화된다. 정책 v5(hplace-mrs2-v5.json)가 이 칸을 DERIVED recipe UNIVERSITY_CAMPUS_TYPE(education.university.schoolName)로 추가하고, 확장은 카탈로그에서 고른 대학교(현재 카탈로그 버전, 표시 이름=학교명)의 detail에 본교/분교가 하나만 있을 때만 값을 낸다. 시더는 v5를 insert-only로 넣고 활성 버전 기본값은 4로 둔다. 옛 확장은 모르는 recipe가 있으면 정책 전체를 거절하므로, 확장 보급 확인 뒤 활성 버전을 5로 올린다. 대학원은 바꾸지 않았다.
