# 에이치닷 MRS2 정책 v5 대학교 본교/분교

> Issue: [CF-532](https://github.com/woowacourse-teams/2026-career-form/issues/532)
> Collected: 2026-12-04
> Approval-Digest: 300d2eeef2a3bcd7301728b0f63de9df6123ab7a00dd3562427f1aa49b161549
> Source-Revision: 9777118

[승인 후보 스냅샷](approved-candidates.md)의 후보 1을 적는다. 실제 지원값, 계정, 세션, 회사 화면 원문, 공고 제목은 적지 않는다.

## 수정 전 상태

- MRS2 대학교·대학원 행에는 `본교/분교` 라디오(`college[i].headOrBranch`, `graduateSchool[i].headOrBranch`)가 있다. 값은 `01`=본교, `02`=분교다.
- 정책 v4의 대학교·대학원 칸 목록에 이 칸이 없어 확장은 수집도 기입도 하지 않았다.
- 라디오는 학위구분을 고른 뒤 활성화된다. 학위구분만 고르면 사이트는 어느 쪽도 선택하지 않는다.

## 정책 v5

- `backend/src/main/resources/policies/hplace-mrs2-v5.json`은 v4에 대학교 `hplace.mrs2.college.headOrBranch` 칸 하나만 더한다. 실행 칸, 섹션 계약(최대 칸 수 20), fieldRule에 같은 바인딩을 넣고, 학위구분 driver의 의존 칸과 `enabled` 대기 조건에 이 칸을 더한다.
- 바인딩은 DERIVED recipe `UNIVERSITY_CAMPUS_TYPE`이고 프로필 키는 `education.university.schoolName`이다.
- `HplaceCompanyFormPolicyFactory.createNativeV5()`가 문서 `hplace-policy-v5`를 만들고, `HplaceFormPolicySeeder`는 v3·v4·v5를 없을 때만 넣는다.
- 활성 버전 기본값(`careerform.hplace.active-policy-version`)은 4로 둔다. 대학원은 바꾸지 않았다.

## 확장의 값 계산

- 프로필 대학교 항목의 식별자가 카탈로그 선택이고, 카탈로그 버전이 현재와 같고, 표시 이름이 학교명과 같을 때만 계산한다.
- 그 카탈로그 항목 detail의 ` · ` 구획 중 `본교`·`분교`로 시작하는 것이 하나뿐이면 그 라벨을 낸다. 수기 입력, 식별자 없음, 옛 버전, 둘 다 있거나 없으면 값을 내지 않는다.
- 정책 검사는 이 recipe를 `education.university.schoolName`과 함께 쓸 때만 허용한다.

## 배포 순서

- 옛 확장의 정책 검사는 모르는 recipe가 하나라도 있으면 정책 전체를 거절한다. v5를 먼저 켜면 옛 확장 사용자는 모든 MRS2 지원서에서 업데이트 필요로 막힌다.
- 그래서 v5 문서와 확장 지원을 먼저 배포하고, 새 확장이 보급된 것을 확인한 뒤 활성 버전을 5로 올린다.

## 실측

- 2026-12-04 안랩 2단계(로컬 백엔드 활성 버전 5, 디버그 빌드)에서 자동 기입: 대학교 칸 12→13, 본교/분교 라디오 1개 선택. 페이지 학교명으로 찾은 카탈로그 항목의 캠퍼스와 선택값이 같았다.
