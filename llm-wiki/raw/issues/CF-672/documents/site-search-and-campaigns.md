# 소개 사이트의 검색 노출과 홍보 링크 출처

> Issue: [CF-672](https://github.com/woowacourse-teams/2026-career-form/issues/672)
> Collected: 2027-01-02
> Approval-Digest: 45d23b84ba03361ae9d243a4647f9132a58e73989164813eebf8122616654b38
> Source-Revision: 759c5ed1

[승인 후보 스냅샷](approved-candidates.md)의 후보 네 개를 적는다. 첫 설치 온보딩은 Supersedes가 가리키는 CF-669 근거를, 정책 문서와 링크 미리보기는 CF-554 근거를 따른다.

## 미리 만든 HTML

- 소개 사이트의 공개 페이지 여섯 개는 빌드할 때 본문을 HTML에 넣고 브라우저가 이어받는다. 네이버는 스크립트로 그리는 사이트의 해석 비용이 크다고 안내하고, 2024년 12월 조사에서 주요 AI 수집기는 스크립트를 실행하지 않았다. 페이지를 더하면 scripts/site-pages.mjs 목록, vite.site.config.ts 진입점, 페이지 HTML의 canonical을 함께 추가한다.
- 미리 만든 HTML은 스크립트가 연결되기 전에 먼저 보인다. 사이트 컴포넌트는 렌더링 중에 window를 읽지 않고, 스크립트가 위치를 정하는 장면 요소는 그 전까지 화면 밖에 둔다. 이 상태는 자바스크립트를 끈 브라우저 사진으로 확인한다. 확장 사이드패널을 쓰는 /try/의 체험은 브라우저에서만 그린다.
- `frontend/scripts/assert-site-build.mjs`가 페이지별 본문 길이(홈 500자, 나머지 200자 이상), h1, canonical, robots.txt, 사이트맵을 검사한다.
- `/demo/`와 `/experiment/`는 검색 제외(noindex)라 미리 만들지 않고 사이트맵에도 넣지 않는다.
- 옛 주소 `careerform-drab.vercel.app`은 `frontend/vercel.json`이 새 주소의 같은 경로로 넘긴다. 미리보기 배포 주소는 그대로 둔다.

## 홍보 링크 출처

- 홍보 링크의 utm 값 다섯 가지는 웹스토어 링크와 휴대폰의 공유하기 링크로 넘어간다. 없으면 출처는 careerform_site, 매체는 referral이다. 웹스토어 통계에서 글별 방문과 설치를 보려는 것이며, PostHog에는 출처를 보내지 않는다. 2027-01-02 이전의 ext_sidebar에는 소개 사이트에서 온 방문이 섞여 있다.
- 사이트 안에서 다른 페이지로 옮겨 가면 출처가 이어지지 않는다.

## 배포와 계측

- 소개 사이트는 develop에 머지하면 Vercel이 운영에 바로 배포한다. 2027-01-02에 배포된 사이트에는 VITE_POSTHOG_KEY가 없어 사이트 이벤트가 전송되지 않았다. 키는 Vercel 환경 변수로 사람이 넣는다.
