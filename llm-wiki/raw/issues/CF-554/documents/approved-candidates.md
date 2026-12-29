# CF-554 승인 후보 스냅샷

> Issue: [CF-554](https://github.com/woowacourse-teams/2026-career-form/issues/554)
> Collected: 2026-12-15
> Approval-Digest: 68db4e30fe16a1a90d1eca96b6d62ee1ba3c72e1bf8899b7c1ad8c9f08debe82

worktree 체크포인트에 기록한 후보 세 개의 원문이다. 사람이 2026-12-15 "승인"으로 확정했다.

1. 소개 사이트의 개인정보처리방침과 이용약관은 2026-12-15 시행 확정본이다. 문의 이메일은 contact@careerform.kr, 보호책임자는 직책으로만 적는다. 문의 이메일과 브랜드 표기(Career Form)는 frontend/site/operator.ts 한 곳에서 읽는다.
2. 개인정보처리방침은 실제 처리 내역을 적으므로 계측 이벤트, 확장이 서버로 보내는 요청 항목, 서버의 외부 호출과 저장 기간을 바꾸는 작업은 frontend/site/policies.ts를 함께 고쳐야 한다. 자동 기입은 값 없이 구조만 보내지만 이력서 가져오기(글자 전체가 OpenAI로), 주소 검색(검색어), 학력 종류 힌트(recordSectionId), 카카오 우편번호 창 입력은 예외로 고지한다.
3. 링크 미리보기 메타 태그는 홈 HTML에만 둔다. 대표 이미지는 주소가 바뀌지 않도록 frontend/site/public/og.png에 두고 vite.site.config.ts의 publicDir로 배포하며 assert-site-build.mjs가 태그와 파일을 검사한다.
