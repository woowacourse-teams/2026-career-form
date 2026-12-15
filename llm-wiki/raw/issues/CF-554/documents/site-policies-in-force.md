# 정책 문서 확정본과 운영자 연락처, 홈 링크 미리보기

> Issue: [CF-554](https://github.com/woowacourse-teams/2026-career-form/issues/554)
> Collected: 2026-12-15
> Approval-Digest: 68db4e30fe16a1a90d1eca96b6d62ee1ba3c72e1bf8899b7c1ad8c9f08debe82
> Source-Revision: 1ac84a4c

[승인 후보 스냅샷](approved-candidates.md)의 후보 세 개를 적는다. 랜딩 장면과 온보딩의 나머지는 Supersedes가 가리키는 CF-479 근거를 따른다.

## 정책 문서

- 개인정보처리방침과 이용약관은 2026-12-15 시행 확정본이다. 정책 페이지 배지는 `PolicyDoc.effectiveDate`를 읽어 시행일을 보인다.
- 문의 이메일은 `contact@careerform.kr`이고 개인정보 보호책임자는 실명 없이 직책으로 적는다.
- 문의 이메일과 브랜드 표기(Career Form)는 `frontend/site/operator.ts` 한 곳에 두고 푸터 두 곳(`BrandFooter`, `SiteApp`의 `Footer`)과 정책 문서가 읽는다.
- 랜딩에 운영자 소개 섹션은 두지 않는다. 푸터의 문의 이메일과 정책 문서의 운영 정보로 대신한다(사람 결정 2026-12-15).

## 방침과 코드의 일치

- 방침은 확장 프로그램, 서버, 웹사이트의 실제 처리 내역을 적는다. 계측 이벤트, 확장이 서버로 보내는 요청 항목, 서버의 외부 호출과 저장 기간을 바꾸는 작업은 `frontend/site/policies.ts`를 함께 고친다.
- 자동 기입은 프로필 값과 지원서 입력값 없이 화면 구조만 서버로 보낸다. 아래는 예외로 방침에 고지한다.
  - 이력서 가져오기: 이력서 글자 전체가 서버를 거쳐 OpenAI로 간다.
  - 주소 검색: 검색어가 서버를 거쳐 행정안전부 검색 서비스로 간다.
  - 학력 종류 힌트: 프로필에서 정한 `recordSectionId`가 범용 칸 분석 요청에 붙을 수 있다.
  - 카카오 우편번호 창: 지원서 사이트가 띄운 창에 프로필 주소를 검색어로 넣는다.
- 방침과 코드의 일치는 자동으로 검사하지 못한다.

## 홈 링크 미리보기

- `og:*`와 canonical은 홈 HTML(`frontend/site/index.html`)에만 둔다. 하위 페이지는 HTML 진입 파일이 따로 있어 미리보기가 없다.
- 대표 이미지는 주소가 빌드마다 바뀌지 않도록 `frontend/site/public/og.png`에 두고 `vite.site.config.ts`의 `publicDir`로 배포한다.
- `frontend/scripts/assert-site-build.mjs`가 홈의 태그 다섯 개와 이미지 파일을 검사한다.
