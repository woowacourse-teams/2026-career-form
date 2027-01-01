# 프론트 브라우저 테스트

> Topic: frontend-browser-testing
> Status: Current
> Current: [CF-665 저장본의 목록표와 빠짐 검사](../../raw/issues/CF-665/documents/site-snapshot-lists.md)
> History: [CF-304 shard 실행과 병합 검증 경계](../../raw/issues/CF-304/documents/frontend-test-sharding.md); [CF-178 실행 경계](../../raw/issues/CF-178/documents/browser-testing.md); [CF-415 프론트엔드 CI의 frontend 경로 필터와 실행 시간 측정](../../raw/issues/CF-415/documents/frontend-ci-path-filter.md); [CF-417 20초 넘는 fixture 통합 테스트 38개 삭제 결정과 측정](../../raw/issues/CF-417/documents/slow-fixture-test-removal.md); [CF-458 프론트 단위 파일 실행 명령과 확장 옵션 페이지 수동 확인](../../raw/issues/CF-458/documents/frontend-unit-run-and-extension-manual-check.md); [CF-480 develop에서도 실패하는 native-form 정책 테스트 두 파일](../../raw/issues/CF-480/documents/native-form-policy-test-failures-on-develop.md); [CF-585 저장한 지원서 화면으로 하는 자동 기입 검사](../../raw/issues/CF-585/documents/saved-site-replay.md); [CF-591 에이치닷 새 방식 이력 통합 테스트의 저장본 검사 교체](../../raw/issues/CF-591/documents/hplace-v1-history-test-replacement.md); [CF-599 커리어링크 통합 테스트의 저장본 검사 교체](../../raw/issues/CF-599/documents/careerlink-test-replacement.md); [CF-600 에이치닷 새 방식 기본정보 테스트의 저장본 검사 교체](../../raw/issues/CF-600/documents/hplace-v1-basic-test-replacement.md); [CF-665 저장본의 목록표와 빠짐 검사](../../raw/issues/CF-665/documents/site-snapshot-lists.md)
> Updated: 2027-01-02

## 현재 상태

저장본의 검색은 저장한 실제 응답, 전체 목록을 검색어로 거른 결과 순서로 답한다. 학교, 전공, 자격증처럼 전체 목록이 있는 칸은 저장할 때 쓰지 않은 값으로도 시나리오를 쓸 수 있다. 목록의 범위와 검색 규칙은 저장본의 목록표에 적고 빠짐 검사가 실제 응답과 대조한다. 에이치닷의 회사와 주소처럼 전체 목록이 없는 검색은 지금도 응답을 먼저 저장해야 한다. 사이트를 저장할 때는 `cf-site-snapshot-capture` 스킬을 쓴다. 근거는 [CF-665 저장본의 목록표와 빠짐 검사](../../raw/issues/CF-665/documents/site-snapshot-lists.md)를 따른다.

에이치닷 새 방식 1단계 기본정보는 저장본 검사가 두 회사 화면의 시나리오 5개로 확인한다. 고장 25개로 비교한 뒤 겹치는 테스트 5개를 지웠고, 주소를 포함한 전체 기입 테스트 1개는 키가 없는 PR에서도 돌도록 남겼다. 고장 세 개(같은 도로명 둘 중 첫째 고르기, 상세주소가 없으면 주소를 쓰지 않기, 취미 칸에 쓰기)는 저장본 검사만 잡는다. 제한 시간을 끝까지 기다리는 테스트는 가짜 시계로 돌리고, 제한보다 일찍 끝나는 것과 끝나지 않는 것을 모두 실패로 본다. 새 주소를 시나리오에 쓰려면 검색 응답을 먼저 `site-snapshots`에 저장한다. 근거는 [CF-600 에이치닷 새 방식 기본정보 테스트의 저장본 검사 교체](../../raw/issues/CF-600/documents/hplace-v1-basic-test-replacement.md)를 따른다.

커리어링크 개인정보와 반복 항목의 전체 흐름은 저장본 검사가 세 회사 화면의 시나리오 6개로 확인한다. 통합 테스트는 43개 중 3개만 지웠다. 고장 시험이 도중에 멈춰, 다른 검사도 같은 고장을 잡는다고 확인한 테스트만 지웠기 때문이다. 외국 번호의 국가번호, 이름이 같은 단추, 줄 수 승인 같은 고장 7개는 통합 테스트만 잡는다. 더 지우려면 그 상황을 시나리오나 작은 테스트에 먼저 더하고 고장을 다시 넣어 본다. 근거는 [CF-599 커리어링크 통합 테스트의 저장본 검사 교체](../../raw/issues/CF-599/documents/careerlink-test-replacement.md)를 따른다.

에이치닷 새 방식 이력의 전체 흐름은 저장본 검사가 두 회사 화면으로 확인하고, 통합 테스트는 저장본이 없는 회사 화면 1개만 남겼다. 다른 통합 테스트를 저장본으로 바꿀 때도 먼저 고장을 넣어 교체 전후에 잡는지 비교한다. 검색이 실패하면 멈추는 고장은 저장본 검사만 잡아, 읽을 키가 없는 PR에서는 놓친다. 근거는 [CF-591 에이치닷 새 방식 이력 통합 테스트의 저장본 검사 교체](../../raw/issues/CF-591/documents/hplace-v1-history-test-replacement.md)를 따른다.

자동 기입이나 서버 정책을 바꾸는 PR에서는 CI가 저장한 지원서 화면에 진짜 확장을 실행하고 사람이 적은 정답표와 비교한다. 화면 코드는 비공개 저장소에만 두고, 읽을 키가 없으면 건너뛰었다고 표시한다. 사이트가 바뀐 것은 알 수 없어 실사이트 확인을 대신하지 않는다. 근거는 [CF-585 저장한 지원서 화면으로 하는 자동 기입 검사](../../raw/issues/CF-585/documents/saved-site-replay.md)를 따른다.

2026-11-18 기준 `npm run test:unit -- src/autofill/policy`의 `native-form-exam.test.ts`와 `native-form-gpa.test.ts`는 develop에서도 실패한다. 다른 변경의 회귀로 읽기 전에 develop 기준에서 같은 명령으로 비교한다. 실패 원인은 확인되지 않았다. 근거는 [CF-480 develop에서도 실패하는 native-form 정책 테스트 두 파일](../../raw/issues/CF-480/documents/native-form-policy-test-failures-on-develop.md)를 따른다.

기존 jsdom 단위 테스트와 Playwright Chromium 상호작용 테스트를 Vitest의 별도 프로젝트로 실행한다. 합성 달력, 실제 같은 출처 iframe 탐색, Shadow CSS 클릭 전달은 브라우저에서 확인하고, 기존 단위 회귀와 네 지표 80% 커버리지 기준을 유지한다.

로컬 `npm run coverage`는 한 명령으로 두 프로젝트를 실행한다. CI는 여덟 shard job이 워커 1개로 blob 보고서를 만들고, 병합 job이 보고서 여덟 개를 확인한 뒤 `npm run coverage:merge`로 테스트 실패, browser 미수집, 커버리지 미달을 검사한다. CF-415부터 이 CI는 `frontend/**`나 `frontend-ci.yml`을 바꾼 pull_request와 develop·main push에서만 실행되며, develop 보호 규칙에 필수 상태 체크가 없어 건너뛰어도 머지는 막히지 않는다. 2026-11-04 측정으로 597개 파일·2,808초 중 20초 넘는 38개 파일이 73%를 차지하고 shard 합계가 146~702초로 치우쳐 FE PR CI는 14~16분이며, shard 균형 분배와 느린 fixture 테스트 정리는 별도 FE 작업이다([CF-415 근거](../../raw/issues/CF-415/documents/frontend-ci-path-filter.md)). shard 실행은 커버리지 기준을 검사하지 않는다. 범용 폼 그룹 계산은 읽기 패스 안에서 캐시한다. 2026-11-05 CF-417에서 20초 넘는 fixture 통합 테스트 38개(CF-177 C-시리즈 에이치닷·현대·네이버·SK·안랩 시나리오, 사이드패널 App 테스트 2개)와 보조 파일 2개를 사용자 결정으로 지웠다. 삭제 뒤 테스트 파일 559개·테스트 6,528개, 커버리지 statements 89.08·branches 85.65·functions 92.88·lines 91.55이고 CI shard 합계는 약 2,808초에서 약 760초로 준다. 지워진 시나리오의 회귀는 자동 테스트가 더 잡지 않고 실사이트 QA에 의존한다. 같은 작업에서 vitest `sequence.hooks`를 `list`로 바꿔 setup의 `cleanup`이 파일별 afterEach(URL 되돌리기·정책 해제)보다 먼저 돌게 했다. 기본 `stack` 역순에서는 아직 돌고 있는 워크플로가 바뀐 환경을 보고 `Missing hidden-code execution rules`로 간헐 실패했다([CF-417 근거](../../raw/issues/CF-417/documents/slow-fixture-test-removal.md)). 브라우저 미수집이나 미설치를 성공으로 처리하지 않는다. 이 계층의 성공을 설치 확장 E2E, 실사이트 성공률 또는 R1 기준선으로 해석하지 않는다. 원격 CI 성공은 실제 PR check를 별도로 확인한다.

단위 테스트 파일만 돌릴 때는 `npm run test:unit -- <파일>`을 쓴다. `npx vitest run <단위 파일>`은 브라우저 테스트가 하나도 수집되지 않으면 `frontend/tests/vitest/run-policy.ts`가 `Browser tests were not collected`로 실패시킨다. 확장 옵션 페이지 수동 확인은 production 빌드(`.output/chrome-mv3`)를 Playwright가 설치한 Chrome for Testing에 임시 프로필로 `--load-extension` 해서 `channel: "chromium"`으로 띄운다. 채널을 지정하지 않은 기본 headless shell에서는 확장 서비스 워커가 뜨지 않는다. 외부 요청은 `--host-resolver-rules`로 localhost만 남겨 막는다. 저장은 500ms 디바운스라 저장됨 표시(`[data-status="saved"]`)를 본 뒤 `chrome.storage.local`의 `careerForm.profile`을 읽고, 확인한 빌드는 `build-info.json`의 revision과 source_state로 남긴다. 이 수동 확인도 설치 확장 E2E 자동화가 아니다([CF-458 근거](../../raw/issues/CF-458/documents/frontend-unit-run-and-extension-manual-check.md)).

## 변경 이유

CF-665는 저장본이 저장할 때 쓴 검색어에만 답하던 것을 전체 목록으로 답하게 하고, 빠진 목록을 찾는 검사와 저장 절차를 더했다. 다섯 플랫폼의 전체 목록을 채워 저장본은 72.02MB에서 80.50MB가 됐다.

CF-600은 CI에서 가장 느린 파일이던 `hplace/v1-basic.test.ts`를 줄이고, 진짜 화면으로 확인하지 않던 에이치닷 새 방식 1단계를 저장본 검사에 더했다. 같은 PC에서 잰 파일 시간의 가운데 값은 109.38초에서 38.66초가 됐다.

CF-599는 커리어링크를 저장본 검사에 더했다. 저장본 검사는 같은 PC에서 78초에서 약 172초로 늘었다. 시간을 재기 전에는 PC를 쓰는 다른 프로그램이 없는지 본다.

CF-591은 테스트 9개에 CI에서 253~421초가 걸리던 파일을 저장본 검사로 바꿔 같은 PC의 가운데 값을 237초에서 24초로 줄였다.

CF-585는 손으로 만든 화면의 통합 테스트가 통과하는데도 저장한 화면에서 버그 3개가 드러나, 한 사람의 PC에만 있던 검사를 저장소와 CI로 옮겼다.

CF-480은 합친 브랜치 검증에서 이 두 파일의 실패를 만났고, develop 기준 비교로 변경과 무관함을 확인해 기록했다.

CF-458은 단위 파일 하나를 `npx vitest run`으로 돌리면 실패하는 이유와, 옵션 페이지 수정을 실제 확장으로 확인하는 반복 절차를 기록했다. CF-417은 frontend PR CI 14~16분의 73%를 차지하던 느린 fixture 통합 테스트를 사용자 결정으로 지우고, 잃은 회귀 범위를 기록했다. CF-415는 frontend를 바꾸지 않은 BE·Infra PR에서도 shard 8개가 14~16분씩 돌던 낭비를 경로 필터로 없앴다. jsdom의 문서 속성 재정의와 CSS 모사만으로는 실제 포커스, iframe 문서 수명과 클릭 전달을 입증할 수 없어 브라우저가 필요한 경계만 분리했다(CF-178). 단일 워커, 단일 job 실행은 테스트 시간 총합이 CI 시간이 되어 러너 편차만으로 제한 시간을 넘었기 때문에 shard 분할과 병합 검증으로 바꿨다(CF-304). 세부 대안은 연결된 raw의 ADR에서 확인한다.
