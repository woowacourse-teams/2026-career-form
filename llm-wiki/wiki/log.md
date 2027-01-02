# Wiki Log

## [2026-10-19] ingest | CF-280 분류 추적 게이트 보완

- Approval-Digest: 93111e1673e3486b37ce6fe5adbd51226592b1737c7eccdfc613ec4bcda86bb6
- Source-Revision: 8688dfd5dcaf2f958ee2a915ace52c0f92c9b755
- 아직 병합되지 않은 [CF-280 bundle](../raw/issues/CF-280/manifest.md)에 fixture 투영 출처와 분류 서비스 응답부터 매칭까지의 오프라인 추적 후보를 추가했다.
- [날짜 텍스트 칸 매칭 조사](topics/generic-date-text-matching-investigation.md)에 mock 공급자 경계와 실제 분류 파이프라인, FE collector·실사이트 CSS 미실행 한계를 구분했다.

## [2026-10-19] ingest | CF-280 범용 전체 날짜 텍스트 칸 매칭 조사

- Approval-Digest: 7f7a1af804f79e38d63b1b046937d0fd7a33a8355d3c7698d727f2f3b6fab8e3
- Source-Revision: 8f9a02657ff1856b570e2dd98c97a15a90486190
- 승인한 두 후보를 [CF-280 bundle](../raw/issues/CF-280/manifest.md)에 기록하고 [전체 날짜 텍스트 칸 매칭 조사](topics/generic-date-text-matching-investigation.md)를 추가했다.
- 기존 raw는 변경하지 않았다. 모의 응답은 코드 경로만 보이며 실제 JEV 판단과 실사이트 CSS 상태는 미확인으로 남긴다.

## [2026-10-18] ingest | CF-260 범용 구조 반복 실행과 학력 행 격리

- Approval-Digest: 3af32cb932097163bced35189944304b518e3778188cbd73b763cfa764e1128c
- Source-Revision: 252e9e1fb86ca7b631d9e18b26dbfeccc8aea44c
- 승인한 후보 네 개를 [CF-260 bundle](../raw/issues/CF-260/manifest.md)에 기록하고 [구조 반복 실행](topics/generic-structure-loop.md)을 추가했다.
- 기본 수집 보존, 단계별 행 식별과 보류 격리의 합성 검증을 기록했다. 기존 raw와 구조 행동 ADR의 제안 상태를 유지하며 실사이트 검증으로 확대하지 않는다.

## [2026-10-18] ingest | CF-259 범용 검토 화면의 3단계 표시

- Approval-Digest: 2ec99be9cf99938cbeb5b9489acb77830cddf0df2b1bc7355eb47d0497fe35ff
- Source-Revision: 0ca3ef09cc9d4296f456d807aed2ba3e28cb9731
- 승인한 후보 네 개를 [CF-259 bundle](../raw/issues/CF-259/manifest.md)에 기록하고
  [범용 검토 화면의 3단계 표시](topics/generic-review-tiers.md)를 추가했다.
- 브라우저 QA와 실사이트 검증은 하지 않았다.

## [2026-10-18] ingest | CF-263 검색 표면 닫기 안전 판정과 사유 타입

- Approval-Digest: b3cd2e7383f13f6aa4efbe5b4a9b8094dbf7cd672175f9a8c840a3b516b52ec3
- Source-Revision: e0849a8ee250a0f8c588a85b7a0511ad7dc97a68
- 승인한 세 후보를 [CF-263 bundle](../raw/issues/CF-263/manifest.md)에 기록하고 [검색 표면 닫기 판정](topics/generic-search-surface-close-safety.md)을 추가했다.
- 기존 raw는 변경하지 않았다. 특성화와 변이 실패는 합성 DOM의 현재 복구 검증이며 과거 커밋 전 RED나 실사이트 검증으로 기록하지 않는다.

## [2026-10-18] ingest | CF-261 범용 등급의 다른 사람 대상 칸 차단

- Approval-Digest: efaf5d4ecaf8f6976e70d9aefc2c5196e03ffe049bc661bcae08f52f7a236f72
- Source-Revision: 76ecbdac4d71b174390ff5efa5d66d07be4d8a11
- 승인한 후보 세 개를 [CF-261 bundle](../raw/issues/CF-261/manifest.md)에 기록하고
  [범용 등급의 다른 사람 대상 칸 차단](topics/generic-other-person-context.md)을 추가했다.
- 화면 문구는 Task 12(#259)의 변환 표에 위임하며 실사이트 검증은 하지 않았다.

## [2026-10-18] update | CF-251 범용 합성 값 binding 소비와 등급 경계

- Approval-Digest: b280bc6ed4d3bd17c43b277a87b1322d47113bd2f22c96c83ea4be78fd8d9ef1
- Source-Revision: a7eac91a98982932bb6ecd6d34ada6487ac7aa35
- 승인한 후보 1개를 [CF-251 bundle](../raw/issues/CF-251/manifest.md)에 기록하고 [frontend 검증 경계](topics/generic-binding-frontend-validation.md)의 현재 상태를 소비 완료로 갱신했다.
- CF-250 raw는 변경하지 않고 History에 남겼다. 실사이트 실행은 하지 않았다.

## [2026-10-18] ingest | CF-252 범용 칸 문맥·형식 검사와 DOM fixture 검토 경계

- Approval-Digest: c0af678e0f5e91a1f8edbf7d9446fb69b054b135db7ce4264c1ec2c0c82325cf
- Source-Revision: e04949fb6c20943a0d0c994dc29c2455d5ffff0c
- 승인된 수정 후보 네 개를 [CF-252 bundle](../raw/issues/CF-252/manifest.md)에 기록하고
  [범용 칸 문맥과 형식 검사](topics/generic-field-context-safety.md),
  [DOM fixture 검토와 재현 경계](topics/dom-snapshot-review-boundaries.md)를 추가했다.
- 자체 title/placeholder의 범용 로컬 읽기는 2026-10-18 사용자 승인 사항이다.
  기존 raw는 변경하지 않고 실제 JEV·실사이트 검증의 미실행 경계를 유지한다.

## [2026-10-18] ingest | CF-250 범용 응답 합성 값 표현

- Approval-Digest: 0ee8fe6c546245d56ad81d38d4fde2a719b830d39c8181f43ac8a8d48c5fef6b
- Source-Revision: 01c430db48c9e2d6277a84e544f106dc6b7cc00f
- 승인한 후보 4개를 [CF-250 bundle](../raw/issues/CF-250/manifest.md)에 기록하고 [합성 값 표현](topics/generic-synthetic-binding-response.md)과 [frontend 검증 경계](topics/generic-binding-frontend-validation.md)를 추가했다.
- 합성 요청·응답 검증 경계를 유지한다. 기존 raw는 변경하지 않는다.

## [2026-10-18] ingest | CF-253 범용 검색 실패 격리와 fixture 공백 정규화

- Approval-Digest: 39539b34214157c8ade45d63698fd83be4ca20b3c668b66d2d2de77776379603
- Source-Revision: 470686cd80f395921b6daf499fe40c13b63122ac
- 승인한 후보 4개를 [CF-253 bundle](../raw/issues/CF-253/manifest.md)에 기록하고 [검색 실패 격리](topics/generic-search-failure-isolation.md), [fixture 공백 정규화](topics/dom-snapshot-fixture-whitespace.md)를 추가했다.
- 합성 DOM과 검색 경계 mock의 검증 경계를 유지한다. 실사이트에서 실제로 탄 분기는 확인되지 않았다.

## [2026-10-17] ingest | CF-244 범용 클릭 경계, 섹션 캐시와 endpoint 부재 전달

- Approval-Digest: c03f361ba687892e12dd432b8b9607ec34af9fd86545fe697a7896e6ba510135
- Source-Revision: 7aac227f4663c5e402d92158607adaeb3f3342db
- 승인한 세 후보를 [CF-244 bundle](../raw/issues/CF-244/manifest.md)에 기록하고 [드롭다운 클릭 경계](topics/generic-dropdown-click-gate.md), [섹션 분석 캐시](topics/generic-section-analysis-cache.md), [endpoint 부재 전달](topics/generic-endpoint-unavailable.md)를 추가했다.
- 합성 DOM·API mock의 검증 경계를 유지한다. 기존 raw와 ADR 초안의 상태는 변경하지 않는다.

## [2026-10-16] ingest | CF-222 범용 구조 행동, JEV 단일화, 범용 API 분리 ADR 초안

- Approval-Digest: 7d9a06235498d16e25310b1a8ecb773c87d2a4fa6c1e4656991a891cfdb4dbef
- Source-Revision: fa9125d656cf4f645b7f317318a35e9dd5f2d9a5
- 승인한 세 후보를 [CF-222 bundle](../raw/issues/CF-222/manifest.md)에 기록하고 [구조 행동 자동 실행](topics/generic-autonomous-structural-actions.md), [JEV 단일 provider](topics/jev-single-analysis-provider.md), [범용 API 분리](topics/generic-api-section-category-matching.md)를 추가했다.
- 세 ADR은 제안됨 상태이며 구현 결과를 반영한 확정은 후속 작업에서 한다.

## [2026-10-15] ingest | CF-198 범용 폼 컨텍스트 수집 경계와 전후 비교

- Approval-Digest: a62db0f0fe59c1802b8232a2d513137ad07c402bcb9cd25b185461b7e9a53ba2
- Source-Revision: adc78ef58f88c1a8070fc084c62355ba52cde08a
- 승인한 세 후보를 [CF-198 bundle](../raw/issues/CF-198/manifest.md)에 기록하고 [범용 폼 컨텍스트 수집](topics/generic-form-context.md)을 추가했다.
- 실사이트 전후 비교는 혼합·고분산 결과이며 개선으로 판정하지 않는다. 후보 수 동일은 악화 원인을 확정하지 않으며 원인은 미확인이다. 설치 revision은 UNVERIFIED이고 범위는 보이는 native control이다.

## [2026-10-11] ingest | CF-178 브라우저 테스트 계층과 CI 경계

- Approval-Digest: a44d4319a65cb6f0fc17934d216e915b38e1c1fec8acb5c1d1839957fa6b7013
- Source-Revision: 2bed14247592b4710bdfa3b2fcd5e4f217576d32
- 승인한 ADR 전문과 구현 경계 두 후보를 [CF-178 bundle](../raw/issues/CF-178/manifest.md)에 기록했다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)에 unit/browser 프로젝트, 합성 fixture 검증, 80% 커버리지와 CI 경계를 연결했다.
- 설치 확장 E2E와 실사이트 R1 기준선을 이번 브라우저 테스트 결과로 대체하지 않는다.

## [2026-10-09] ingest | CF-173 실패 원인 집계와 설치 revision 근거

- Approval-Digest: 13f6d39b24eeee80a26b35b202c456ab067910ad145274757c03802220f336f9
- Source-Revision: 094e3b43522fa2ec464fb841ba53b8c7b2c9be8c
- 승인한 네 후보와 설치본 메타데이터 ADR을 [CF-173 bundle](../raw/issues/CF-173/manifest.md)에 기록했다.
- [평가 기준선](topics/generic-autofill-evaluation-baselines.md)과 [실사이트 평가](topics/live-autofill-evaluation.md)에 계약 1.1의 원인 집계, 미발견 분리, 설치 snapshot 근거, 비교 보류를 연결했다.
- 과거 v1 artifact와 raw는 변경하지 않았다. 합성 CLI 및 설치본 재로드 검증을 새 실사이트 자동 입력 결과로 기록하지 않는다.

## [2026-10-07] ingest | CF-162 카탈로그 식별 검색 선택

- Disposition: Adds profile-catalog-identity topic; supersedes CF-160 adapter-greeting topic
- Approval-Digest: 4bba7d6154fe33711cb12bc5d00772d1c26e81b57827b3678bcc5672130381f3
- Source-Revision: 8824d14828234a684ee9852a8565231590f63f4e
- Raw: llm-wiki/raw/issues/CF-162/manifest.md
- Topics: 2

## [2026-10-06] ingest | CF-160 Greeting 기본정보, 날짜, 주소와 추가 필드

- Disposition: Supersedes CF-94 adapter-greeting and adapter-field-inventory topics
- Approval-Digest: 03ed4dab97485d3f52bc4069336d4a0cb5d9b31fba41a083db342596c497ab5b
- Source-Revision: 6a75891b8806f28d51583f7705304c6205d61e6c
- Raw: llm-wiki/raw/issues/CF-160/manifest.md
- Topics: 2

## [2026-10-02] ingest | CF-146 범용 기입 활성 여부 배포 설정

- Disposition: Supersedes CF-62 cicd-setup topic
- Approval-Digest: 81b34972abbbdbfd75a2094723621262d17ccb2def411ee03370eb59bc11509c
- Source-Revision: af9dc2f8429c0b13eebb3d6ccccf3c2858fe4dc4
- Raw: llm-wiki/raw/issues/CF-146/manifest.md
- Topics: 1

## [2026-10-02] ingest | CF-147 미지원 안내와 선택적 이용 계측

- Disposition: New
- Approval-Digest: 6e01ddd1fe145b97cfe572a34fa01dac1efb3844d81c27ffca19eb3354086e65
- Source-Revision: 02cae24217a2ab02e3b65b5d32492b8a8c3f3421
- Raw: llm-wiki/raw/issues/CF-147/manifest.md
- Topics: 2

## [2026-09-11] ingest | CF-88 검증 이후 코드 이해 체크포인트

- Disposition: Supersedes CF-41 issue-development-workflow topic
- Approval-Digest: 8e7f84a750fc8d327f231b987bbc5f04acdd0a618828f07ccc0c9a212ba5dfde
- Source-Revision: 2cbfb305bff1b96c94f9667ec383d49df34e0186
- Raw: llm-wiki/raw/issues/CF-88/manifest.md
- Topics: 1

## [2026-09-09] ingest | CF-82 프로필 입력과 확장 UI

- Disposition: New
- Approval-Digest: cabff5388840dd58b1396514f705083113a98ebeeaebc2ed6eee15a2a027990a
- Source-Revision: f8069272a64bcdd4d9c6ff8268a8573e71c8e83a
- Raw: llm-wiki/raw/issues/CF-82/manifest.md
- Topics: 5

## [2026-09-07] ingest | CF-76 로컬 프로필 JSON 전송 계약

- Disposition: New
- Approval-Digest: faa201aaabf6f8c182db50ceb22f33f3cba9285ea098761ec0ce1d8a8b185d1b
- Source-Tree: cb98cbd3372e4ad77bb5c235753b10ec771afe65
- Raw: llm-wiki/raw/issues/CF-76/manifest.md
- Topics: 1

## [2026-08-18] ingest | 제품, 하네스, 개발 컨벤션 초기 정본
- Disposition: New
- Raw: llm-wiki/raw/business/product-principles.md
- Raw: llm-wiki/raw/technical/harness-lifecycle.md
- Raw: llm-wiki/raw/conventions/development-conventions.md

## [2026-08-22] ingest | CF-41 기존 docs baseline과 append-only 지식 모델

- Disposition: New
- Approval-Digest: fa9b17330c14a8b740fac6a3945fdaac1eca3907bcbbe46061cb83610da777e3
- Source-Tree: acc0c186e310f2582bbae0d5f48694ca159fd7cf
- Raw: llm-wiki/raw/issues/CF-41/manifest.md
- Topics: 16

## [2026-08-24] ingest | CF-44 지원서 분석 API와 데이터 경계

- Disposition: New
- Approval-Digest: 82759db7cd94a01a18eccbc2074396c9900b4fb09e299f4e364664af4bf060ed
- Source-Tree: b6bb3eff9d590ddf43b1f906b7e7cccd9c4ec6c9
- Raw: llm-wiki/raw/issues/CF-44/manifest.md
- Topics: 2

## [2026-08-25] revise | CF-44 Snapshot 전용 endpoint 분리

- Disposition: Revised before merge
- Approval-Digest: ddf207c25e086b724918aea420f1718266069d9920ad8bef08a955620f222cbf
- Raw: llm-wiki/raw/issues/CF-44/manifest.md
- Topics: 2

## [2026-08-25] revise | CF-44 반복 입력 action 실행 경계

- Disposition: Revised before merge
- Approval-Digest: eb5dd4337e91f7503dfeed6582f2f81fca0c06a225196185fb709f014449c3cb
- Raw: llm-wiki/raw/issues/CF-44/manifest.md
- Topics: 2

## [2026-08-25] revise | CF-44 반복 실행 횟수의 browser 책임화

- Disposition: Revised before merge
- Approval-Digest: 70cb0b1946eb0f058fc3b92d1920a8650a76f27e3bb50a044dd2e7e487261c10
- Raw: llm-wiki/raw/issues/CF-44/manifest.md
- Topics: 2

## [2026-08-25] revise | CF-44 반복 레코드 item 문맥 추가

- Disposition: Revised before merge
- Approval-Digest: 39378e4cefce4574a1305bf1fdcfb1cfd091803d3b7114b737086fff53117a92
- Raw: llm-wiki/raw/issues/CF-44/manifest.md
- Topics: 2

## [2026-08-25] revise | CF-44 canonical field key와 LLM 전체 candidate 계약

- Disposition: Revised before merge
- Approval-Digest: 35b4142c8c0e9e7f8483e1e434433071033273d5c35481d1825a409c7188c050
- Raw: llm-wiki/raw/issues/CF-44/manifest.md
- Topics: 2

## [2026-08-26] ingest | CF-47 자동 기입 모달 경계

- Disposition: New
- Approval-Digest: 47c048bdc2eb40e20be1e1bf88721b0aae256ccbf973be817703029e945f200a
- Raw: llm-wiki/raw/issues/CF-47/manifest.md
- Topics: 1
## [2026-08-26] ingest | CF-48 발표 디자인 시스템

- Disposition: New
- Approval-Digest: 0893d3bc4b52808ffabfc6df1791b6d49f382238d00a86e418d1eb59653a8aa5
- Source-Tree: e60aef0cd60a5fbe5f62dc1a4018108cdebe4ae7
- Raw: llm-wiki/raw/issues/CF-48/manifest.md
- Topics: 1

## [2026-08-26] ingest | CF-40 범용 LLM 지원서 분석 계약

- Disposition: Supersedes CF-44 application form analysis topics
- Approval-Digest: e8635edc3fa60442af7b6f28723a2bfd12379ce5798e83acd282ded5acb8958c
- Source-Tree: 5fc6b76a1037746c7dacb58950586d77e63e82e2
- Raw: llm-wiki/raw/issues/CF-40/manifest.md
- Topics: 2

## [2026-08-27] revise | CF-40 지원서 분석 구조와 검증 소유권 단순화

- Disposition: Revised before merge
- Approval-Digest: d101af26fc0cd558a4b4ed3f7e9e64c7bd8b5364d0570f0a5b0ba0ae46e15a04
- Source-Tree: 548461d59e367e3324bc8a52be86a6a60a7c0b18
- Raw: llm-wiki/raw/issues/CF-40/manifest.md
- Topics: 2

## [2026-08-27] revise | CF-40 공용 OpenAI Secret 기반 원격 LLM 실행

- Disposition: Supersedes CF-41 CI/CD setup topic
- Approval-Digest: 8e30d82663277bab17b279009eb5e8431b8fb9802c7359532eed08acef6bd9e3
- Source-Tree: 5f06a881a2e64c97dd4390a5da62a8eed7ee51c5
- Raw: llm-wiki/raw/issues/CF-40/manifest.md
- Topics: 3

## [2026-08-27] ingest | CF-57 OpenAI Chat Completion 응답 저장

- Disposition: Supersedes CF-40 application-form-analysis-data-boundary topic
- Approval-Digest: c841fa98e025acbc49245c311d7ca73666747720ba719b71e806272c8e95e59f
- Source-Tree: 551c3b27a53256d0e5526fda27789ee40ba05fbb
- Raw: llm-wiki/raw/issues/CF-57/manifest.md
- Topics: 1

## [2026-08-27] ingest | CF-61 필드 매핑 provider output 계약 안전화

- Disposition: Supersedes CF-40 API and CF-57 data-boundary topics
- Approval-Digest: 24484961339269c5afdfc9d853b0c918696b0ada4511eb23ce978e580b8fdb76
- Source-Tree: 20b74dd793ac0fc26ede51a99939b83e61963079
- Raw: llm-wiki/raw/issues/CF-61/manifest.md
- Topics: 2

## [2026-09-07] ingest | CF-46 프론트 회사 어댑터 경계

- Disposition: Supersedes CF-41 adapter-development and adapter-field-inventory; adds Hyundai and SK topics
- Approval-Digest: df027b5910423b1ffad4ad267c719385039d40aeb09259bbacb19780ac393101
- Source-Revision: dd9f867ad020a72dec51b27ab54073d59eef48ac
- Raw: llm-wiki/raw/issues/CF-46/manifest.md
- Topics: 4


## [2026-09-07] ingest | CF-46 현대 취득일 식별과 미입력 점검

- Disposition: 승인된 미병합 CF-46 bundle의 현대 어댑터와 지원 현황 보완
- Approval-Digest: c6dd7f157308a54725e298ce056c553ce575d294e74da94d77645377d1ef85be
- Source-Base-Revision: 325535401b2c5ab8999142fa41f7f3c0f6b157a1
- Source-State: CF-46 작업 트리의 미커밋 보완 포함
- Raw: llm-wiki/raw/issues/CF-46/manifest.md
- Topics: 2

## 2026-09-07 현대 반복 행 준비 보완

- 승인 digest `0b3ad344c8d413acd5d691120d2884b4e1b1d3384fd32ae5daba5bc843f50924`의 전체 후보를 CF-46 미병합 raw와 현대,지원 현황 topic에 반영했다.
- 실제 구조의 추가 동작 식별 누락, 어학 하위 섹션별 개수, 자격증명 매핑과 반복 추가,입력 회귀를 기록했다. 실제 입력값은 기록하지 않았다.

## 2026-09-07 현대 어학 선택과 첫 실행 회귀

- 승인 digest `2227ce4216e2c2ff5436f16be4451aa39d683491ba015bfed9ab19c0bf021280`의 전체 후보를 CF-46 미병합 근거와 현대,지원 현황 topic에 반영했다.
- 정확한 추가 동작 재탐색, 검증된 어학 매핑, 단계별 정상 직접입력 준비와 같은 메뉴 선택 검증을 기록했다. 실프로필 값은 기록하지 않았다.

## 2026-09-08 — CF-46 SK 주소 검색 검증 반영

- 승인된 전체 후보18개(digest: 28d877aae8306a494fe2eace6bf4e0baf55bddd0e31b87ffdfacb55c53c74d9f)를 기준으로 [CF-46 bundle](../raw/issues/CF-46/manifest.md)을 갱신했다.
- SK 후속 반복 버튼/어학 개수 분리, 기존 API capability 협상, 카카오 iframe 검색,정확 선택,최종 반영과 실제 fixture 검증 및 원복을 회사 문서와 지원 현황에 반영했다.
- 경력,날짜,시험 성적 등 남은 제한과 다른 회사의 미검증 상태를 보존했다.

## 2026-09-08 — CF-46 전체 패널 검증과 SK 검색 후속 근거 반영

- 승인된 신규 후보 9개(digest: `964819f79cb6d5cba4ffbffad54f89d49a66e114cfa9f714d8d4e720796362f3`)를 기존 승인18개(digest: `28d877aae8306a494fe2eace6bf4e0baf55bddd0e31b87ffdfacb55c53c74d9f`) 위에 누적해 CF-46 미병합 bundle을 갱신했다.
- SK 경력 exact DOM,재직상태 후속 분석, `YEAR_MONTH` 날짜,대한민국 국적 lookup, widget 검색의 유일 확정,직렬 처리와 전체 공개 fixture의 실제 popup→사이드 패널→자동 기입 검증을 기록했다.
- UI writer 집계의 범위, 204개 제어 원복, WXT watcher의 reload 경계와 저장,제출 미검증을 함께 기록했으며 P1/P3/P4 전체 완료로 확대하지 않았다.

## 2026-09-08 — CF-46 현대 주소,국적,학력 검증 반영

- 승인 digest `c0e3c1533f98c631846cdd6e7e769b749c3bb7d07a70986e5d1be3f034416df6`의 현대 후보 7개를 기존 CF-46 지식 위에 누적했다.
- 국내 주소 유일 결과 선택과 실행 소유 modal cleanup, 국적1 대한민국/KR,국적2 불변, 학력 정책 v4의 그룹별 행,필드와 실제 `school`/`basic` auto-type을 기록했다.
- 설치 production smoke는 고교,학사 2행을 확인하고 주소 3값,readonly, 학교,전공 코드와 기간,GPA,졸업 코드를 독립 대조했다. API 7회는 HTTP 200/ADAPTER/COMPLETE였고 UI 38/0은 전체 성공이 아니다.
- 실제 대학원,전문학사,박사, 저장,제출, toolbar icon 클릭은 검증하지 않았으며 지원서 1149개 제어와 원래 프로필 키 부재 상태를 복원했다. 개인 입력값,원본 DOM,세션은 기록하지 않았다.

## 2026-09-09 — CF-83 SK,현대 자동 기입 보완

- 승인 digest `8ee710bc2303688173a36b717de467a7f31b20054ecacfb9ade8d74c931bd4dd`의 후보 6개를 [CF-83 bundle](../raw/issues/CF-83/manifest.md)에 기록했다.
- SK 학력 재식별,병역/보훈 기존 값 보호, 현대 만점기준,추가 전공,라벨 및 소수점 정책 저장 보완을 회사 topic과 현황표에 반영했다.
- CF-46 근거는 보존하고 CF-83 자동 검증과 실제 설치 재기입 미검증을 구분했다.

## [2026-09-09] revise | CF-83 후속 검증 근거 보완

- 승인 digest `dce8d6f067af9892c4c2a3da6d1957ef6498091e2b1ea16d72b5a3530c01b5e4`의 전체 후보 8개를 CF-83 미병합 bundle에 반영했다.
- SK `만기전역`→군필 alias의 회사,필드 한정 정규화와 준비,실행,검토 경로, 현대 복수,부전공 검색의 0개 결과 수동 확인,나머지 입력 계속 규칙을 기록했다.
- Hyundai negative fixture는 40개 입력,2개 수동 확인으로 기록했다. 설치 hash와 구조적 import 일치는 확인했으나 실제 SK alias 재진입, 저장,제출,toolbar icon 및 운영 정책 rollout은 미검증으로 유지했다.

## 2026-09-10 CF-86 학력 소재지,주야간 계약 갱신

- 승인 digest `dd275895addeb2568dd3e7b517a5dc8867f83e0fdb03afc39d6a2e2aa2d6dbed`의 후보 전체 4개를 [CF-86 bundle](../raw/issues/CF-86/manifest.md)에 기록했다.
- SK,현대 회사 문서와 지원 현황표를 함께 갱신하고 CF-83 불변 근거는 보존했다.
- 표준/기존 값 호환, 정확한 메뉴,hidden 코드, 국가→도시 재분석과 실패 격리를 기록했다. 자동 테스트,실제 설치 대상 필드,미검증 범위를 분리하고 개인정보,세션은 포함하지 않았다.

## [2026-09-12] ingest | CF-90 지원서 패널 안 자동 기입 흐름

- Disposition: New
- Approval-Digest: 6d84c630c0cdc78c6bd9d05ecb5ee9f1845464846eeceed5feb29f3cdbde59b1
- Source-Revision: 7c03209dbc22f1e216db1f8359c23f5f9d08471a
- Raw: llm-wiki/raw/issues/CF-90/manifest.md
- Topics: 1

## [2026-09-19] ingest | CF-96 랜딩,온보딩 웹 페이지

- Approval-Digest: 514b194740c528ad3a9354d2de0f96e4e38719507d2990c34dc0143be4794daa
- Raw: [CF-96 bundle](../raw/issues/CF-96/manifest.md)
- 승인된 후보 3개를 기록하고 [랜딩,온보딩 topic](topics/landing-onboarding.md)을 색인에 연결했다.

## [2026-09-22] ingest | CF-99 입력 위치 표시와 설치 안내

- Approval-Digest: 2a87ccd12e581e9177e8a4b527ab2df5d39800efdebddfc7ef698c47392463d2
- Raw: [CF-99 bundle](../raw/issues/CF-99/manifest.md)
- 승인된 후보 3개를 기록하고 [입력 위치 표시와 설치 안내 topic](topics/autofill-follow-and-install.md)을 색인에 연결했다.

## [2026-09-23] ingest | CF-98 범용 분석과 검색 표면

- 승인 digest `09f47713670f79bb2053d52af823b912cd0b06bc635066c63f9457d7b9f74db3`의 후보 6개와 제안 ADR 전문을 [CF-98 bundle](../raw/issues/CF-98/manifest.md)에 비식별 기록했다.
- 정적 정책 우선, OpenAI/Jev 단일 공급자 선택, 비식별 의미 문맥, 로컬 검색 링크 1회 클릭과 사후 검증을 분석 API,데이터 경계,검색 표면 topic에 연결했다.
- 합성 확장과 실제 CJ 화면의 관측 범위를 구분했다. Jev 실호출,보관 정책, Greeting 실제 화면, CJ 항목별 확장 판정과 저장 상태는 미검증으로 유지했다.

## [2026-09-24] ingest | CF-102 OpenAI 분석 예산과 안전 진단

- 승인 digest `e350514e46e5143c397314f3209dc2d4295bfdd7b8654d2d61d492b94bd79476`의 후보 3개를 [CF-102 bundle](../raw/issues/CF-102/manifest.md)에 비식별 기록했다.
- 준비,필드 30초 기본/60초 미만, 상호작용 별도 SDK 8초,무재시도, 구조화된 종료 사유와 안전한 실패 분류를 [topic](topics/openai-analysis-budget-and-diagnostics.md)에 연결했다.
- Docker/실제 공급자/CJ 검증은 환경 및 승인 부재로 미완료로 남겼다.

## [2026-09-24] ingest | CF-101 범용 날짜 형식 변환과 로컬 승인

- 승인 digest `62463e58e4e9043e334ba50b33b3a8b81140469f775e2b9eb9598763ea975219`의 후보 3개를 [CF-101 bundle](../raw/issues/CF-101/manifest.md)에 비식별 기록했다.
- 엄격한 날짜 DIRECT 변환, 로컬 DOM 승인 재검증과 원본 fallback 금지를 [topic](topics/generic-date-format.md)에 연결했다.
- 합성 통합,설치 UI,실사이트 검증을 구분하고 개별 unavailable 이유의 기존 표시 제한을 기록했다.

## [2026-09-24] ingest | CF-104 DOM 검증 기반 연월 달력 선택

- 승인 digest `0d4d85a28616d32e0e203efbedf10812ee26115f76ab57c44c80f188e5daf030`의 ADR 제안 전문을 [CF-104 bundle](../raw/issues/CF-104/manifest.md)에 기록했다.
- 모델의 비식별 후보 역할 판별과 브라우저의 개별 승인,DOM 소유권,연월 선택,실제 값 검증을 [topic](topics/generic-calendar-selection.md)에 연결했다.
- 합성 fixture와 설치 확장 UI 자동 검증을 수행했으며, 실제 지원서 입력과 외부 공급자 실호출은 확인하지 않았다.

## [2026-09-24] ingest | CF-99 최종 입력 결과와 안내 흐름

- Approval-Digest: 20126b48eacbf09b8af7fcaddbaad25843ec829a766fb688ebe465b8363c913b
- [CF-99 bundle](../raw/issues/CF-99/manifest.md)의 최종 후보 6개를 반영했다.
- 입력 중 화면 고정, 범주별 결과 검토, 선택적인 접기, 합성 안내 시연과 현대,SK 진단 경계를 관련 topic 및 현황표에 연결했다.

## [2026-09-25] ingest | CF-108 범용 검색 실패 진단과 후속 보류

- Approval-Digest: 80dfb2e074f122e975d4d611d9d0c2f5c80519bcbac1247d1d8d3720bae3deb9
- 승인된 후보 4개를 [CF-108 bundle](../raw/issues/CF-108/manifest.md)에 기록했다.
- 공개 진단과 승인된 후속 보류, 학교 구조의 미지원 경계, native GET 완료 검사 정정과 격리 설치 검증 범위를 [검색 표면 topic](topics/generic-autofill-search.md)에 반영했다. 실제 CJ와 서버 저장은 미검증이다.

## [2026-09-25] ingest | CF-110 검증된 CJ 대학교 주전공 검색

- Approval-Digest: ad86e9a311c54fb3b9fc132310c2375b1972ebc129c46261fef22aa1d6c0bd19
- 승인된 후보 3개와 제한된 ADR을 [CF-110 bundle](../raw/issues/CF-110/manifest.md)에 기록하고 [범용 검색 topic](topics/generic-autofill-search.md)에 연결했다.
- 검색 POST의 정확한 소유권,두 필드, callback 비실행과 응답 내 유일성,표시값/코드/팝업 종료/500ms 유지, 버튼형 input 라벨,실패 보호 경계를 반영했다. 일반 검색 거부와 CF-108 진단은 유지한다.
- 합성 입력 대상 브라우저 검증과 설치 확장 실제 화면의 읽기 전용 관측을 구분한다. 실제 화면 결과 UI는 확인 필요 및 입력 완료 0개였으며, 전체 패널 성공,서버 저장,제출,CJ 데이터베이스 전체 유일성은 입증되지 않았다.

## [2026-09-26] ingest | CF-112 CJ 첫 대학교 학교명과 국가 문맥 검색

- Approval-Digest: e78f86f65972ab454f6e92f7fcb1d98e14a4855551975bec8598772c8f021d0e
- 승인된 후보 2개와 Issue의 결정을 [CF-112 bundle](../raw/issues/CF-112/manifest.md)에 비식별 기록하고 [범용 검색 topic](topics/generic-autofill-search.md)에 연결했다.
- 최소 학교 POST, 학교명,코드,국가,같은 행 소재지 URL 묶음, 기존 `new_country` 보존, 전체 기존 묶음의 재검증, 학교,전공 공유 팝업 lease와 조건부 복구를 기록했다. 일반 POST 허용이나 회사 전체 어댑터 지원으로 확장하지 않는다.
- 공개 검색과 공개 팝업을 연결한 합성 브라우저에서 두 번의 선택,닫힘,500ms 이상 유지를 확인하고 공개 결과 코드와 독립 대조했다. 설치 확장 전체 패널, 실제 지원서, 저장,제출은 검증하지 않았다.

## [2026-09-27] ingest | CF-94 Greeting 공통 정적 매핑

- Approval-Digest: d36c93eae7d0daa585f8b33f6985c5edde7043a449cf12547daa9b0d6c5a4dbe
- 승인된 후보 5개와 Issue의 ADR 결정을 [CF-94 bundle](../raw/issues/CF-94/manifest.md)에 비식별 기록했다.
- BE 판정,문맥과 FE 어댑터 실행의 경계, 카카오모빌리티,현대오토에버,무신사,당근서비스,메디퀴터스의 화면별 지원 현황, `이메일주소`/`이메일` 단일 칸 호환을 topic과 지원 현황표에 연결했다.
- 자동 테스트와 Aside 설치 확장의 입력 관측을 구분했다. 이메일 인증, 파일, 동의, 실제 저장,제출과 다른 Greeting 양식 전체의 호환성은 검증하지 않았다.
## [2026-09-26] ingest | CF-114 범용 자격증 검색과 후속 재검토

- Approval-Digest: 90d7fdfda386fb1e7451130ed6401efc3669ea4ee10ab3685e883b7ce3fb752a
- 승인된 후보 5개를 [CF-114 bundle](../raw/issues/CF-114/manifest.md)에 기록하고 [범용 검색 topic](topics/generic-autofill-search.md)과 [지원 현황](topics/adapter-field-inventory.md)에 연결했다.
- 회사 중립 반복 행,검색,새 승인 경계를 기록했다. 합성 회귀와 설치 빌드 확인을 실제 CJ 또는 다른 회사의 자동 입력 성공으로 확대하지 않는다.

## [2026-09-28] ingest | CF-115 범용 자동 기입 실사이트 평가 기준선

- Approval-Digest: 518589069f3ccddb753ef238afbb1cfba40604807f9fd95170192ba96ddbb65b
- 승인된 후보 3개와 5개 사이트의 비식별 기준선을 [CF-115 bundle](../raw/issues/CF-115/manifest.md)에 기록하고 [평가 기준선 topic](topics/generic-autofill-evaluation-baselines.md)을 추가했다.
- 실사이트 4개 측정과 1개 미확정, 단계별 지표, 실행 사용량과 오입력 구조를 기록했다. 실제 값, HTML, URL query, selector, 요청과 응답 원문, 계정과 세션 정보는 포함하지 않았다.
- Issue raw는 실행 근거, topic은 revision별 사람용 이력, 하네스 JSON은 기계 판독 정본으로 구분했다. 여러 기준선의 자동 추세 집계는 현재 범위에 포함하지 않았다.

## [2026-09-28] ingest | CF-124 AI 운영 실사이트 자동 입력 평가 워크플로우

- Approval-Digest: 224fb55347d9c7aa08b770bd022e814bb18f5eece660a368eac595a477c95e20
- 승인된 후보와 ADR을 [CF-124 bundle](../raw/issues/CF-124/manifest.md)에 기록하고 [실사이트 평가 워크플로우 topic](topics/live-autofill-evaluation.md)을 추가했다.
- 비민감 기존 값 덮어쓰기, 민감값 보류, Console 원문 비보관과 실제 DOM 재검증 경계를 기록했다. 저장, 이동, 미리보기와 제출은 실행 범위가 아니다.

## [2026-09-28] ingest | CF-124 사전 판정 분모와 실사이트 평가 보고

- Approval-Digest: c7c6e46f9d8c47103fa5e34987b4b9525f96b5f4eaeb60ec0be20e4ebb06ea2a
- 평가 에이전트가 제품 AI와 독립적으로 전체 필드를 분류하고 `AUTOFILLABLE` 분모를 실행 전에 동결하는 계약을 [CF-124 bundle](../raw/issues/CF-124/manifest.md)에 기록했다.
- `neowiz-lever`와 `lg-ai-research`의 두 사이트 실행 결과를 [실사이트 평가 워크플로우](topics/live-autofill-evaluation.md)와 [평가 기준선](topics/generic-autofill-evaluation-baselines.md)에 연결했다.
- 설치된 제품 revision은 `UNVERIFIED`로 기록했다. CF-115 이후 저장소 변경을 설치 빌드의 변경으로 간주하지 않으며 revision 기반 개선 또는 회귀 비교를 보류했다.
- 최초 두 사이트 실행은 CF-115 `ground-truth-v1` 분모를 재사용했다. 이후 `neowiz-lever` 재실행에서 평가 에이전트가 확장 프로그램 실행 전에 전체 30개 필드를 분류하고 `AUTOFILLABLE` 10개를 동결해 새 사전 판정 게이트를 E2E 검증했다. `lg-ai-research`는 이전 분모를 재사용한 결과로 남는다.

## [2026-09-28] ingest | CF-94 기존 회사별 Greeting 라우팅

- Approval-Digest: e059c7035aacff70bb63053c36bd05ff7370595c5af450788ac836798cb49b8a
- 승인된 후보 4개를 [CF-94 bundle](../raw/issues/CF-94/manifest.md)에 반영했다.
- FE host 선택,BE 독립 정적 정책, 전용 API 필드/토큰/추가 준비 요청 제거와 명시 등록의 지원 경계를 갱신했다. 이전 설치 확장 결과는 이번 라우팅 변경 이전 증거로 구분했다.

## [2026-09-28] ingest | CF-94 카카오게임즈 자체 도메인

- Approval-Digest: cac312a1d58fd3930f34a3ec7e62130c7a6026aa5654a054f57065b20c650876
- [CF-94 bundle](../raw/issues/CF-94/manifest.md)의 승인 후보 전체를 갱신해 카카오게임즈 명시 등록과 공개 페이지,CNAME 확인 근거를 추가했다. 런타임 자동 탐지와 전 항목 실화면 입력 검증으로 확대하지 않는다.

## [2026-09-28] ingest | CF-94 Greeting DNS,DOM 공통 판별

- Approval-Digest: c2488a72f8044f14f8edd98d8b975422d669e2a1db3a6b15f0a94760985bc71a
- 승인된 후보 4개를 [CF-94 bundle](../raw/issues/CF-94/manifest.md)에 반영했다.
- BE CNAME 연결,FE 공통 DOM 어댑터 선택으로 기업별 등록을 대체하고 기존 라우팅 API와 필드 보호 조건을 유지한다. 이전 설치 입력 결과와 이번 DNS/API,합성 검증의 범위를 구분한다.

- 2026-09-28: CF-94 승인 후보에 따라 Greeting 영문이름의 이름→성 정책과 카카오게임즈 프로필/양식 지원 공백을 반영했다. 실제 입력값은 수집하지 않았고 미구현 범주는 조사 결과로 구분했다.

- 2026-09-28: CF-94 승인 후보 `2a2272f6138752170845c9b3a7fb03ae7746ccba332a7f6588da3720ea914b01`로 Greeting 고교,대학 추가전공,경력,어학,자격증 지원 및 이메일,재직 결과 보완을 반영했다. 실제 설치 관측과 최신 수정본의 전체 브라우저 재검증 미완료를 분리했고 다른 회사 raw는 변경하지 않았다.
- 2026-09-28: CF-118 승인 후보 `3e40207f5d644edd4f230e4fe7b18dfc3b5175beff2eed764049f03a10e6c5f5` 3개를 [CF-118 bundle](../raw/issues/CF-118/manifest.md)에 반영했다. ui-datepicker 공유 루트 소유권 증명, 0~11 월 select 신뢰 조건, 월,연월일 달력 동시 감지 보류를 기록했고 합성 fixture 검증과 실제 사이트 수동 검증 미완료를 구분했다.

## [2026-09-29] ingest | CF-129 혼합 학력 행과 role 없는 레이어 검색

- Approval-Digest: 244732492bc75aead7f8ca1dfc2e99245e2b6afca3a8b270f1e1f55a885ca494
- 승인된 후보 4개를 [CF-129 bundle](../raw/issues/CF-129/manifest.md)에 기록하고 [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 Current를 갱신했다.
- 합성 자동 테스트 근거만 기록했고 실제 지원서 입력값과 수동 검증 결과는 수집하지 않았다.

## [2026-09-29] ingest | CF-129 구분별 분기 반복 행

- Approval-Digest: 4370b04c1b54c40ecb2453ee7d1eec1afdc9949ba9a7fdacfdfc25d47dce3952
- 승인된 후보 6을 [CF-129 bundle](../raw/issues/CF-129/manifest.md)에 추가하고 [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 반복 행 경계를 갱신했다.
- 합성 자동 테스트와 읽기 전용 구조 관측만 근거로 했고 실제 입력값은 수집하지 않았다.

## [2026-10-01] ingest | CF-117 공급자 중립 검색 결과 구조 해석

- Approval-Digest: 10e27f3d552b78401bed61525d7005d7e3eb9be7a07dba87e0baf9addef7cd11
- 승인된 후보 4개를 [CF-117 bundle](../raw/issues/CF-117/manifest.md)에 기록하고 [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 Current를 갱신했다.
- 합성 자동 테스트와 계약 테스트 근거만 기록했고 실제 지원서 입력값과 수동 검증 결과는 수집하지 않았다.
## [2026-09-30] ingest | CF-131 공용 모니터링

- Approval-Digest: c4372b8759c34da242143a1bda83d89131652f1d19a6bb4c4f702424ae12c02b
- 승인한 후보 5개를 [CF-131 bundle](../raw/issues/CF-131/manifest.md)과 [공용 모니터링 시스템](topics/monitoring-system.md)에 기록했다.
- 로컬 합성 검증과 실제 AWS 배포, Discord 수신 및 장기 보존 미검증을 구분하고 기존 배포 Runbook 근거는 유지했다.

## [2026-10-01] ingest | CF-138 분할 이메일 보호와 공급자 호출 추적

- Approval-Digest: 251cd740a1cb88bba6e71f390215f232002ae888c28ed77a111ad85ee5f8f50a
- Source-Revision: fac9abf8a0019f508bcdb0a833e671a436d34601
- 승인한 후보 4개와 ADR,운영 안내를 [CF-138 bundle](../raw/issues/CF-138/manifest.md)에 기록했다.
- [범용 분할 이메일 보호](topics/generic-split-email-safety.md)와 [Jev,OpenAI 호출 추적](topics/provider-call-tracing.md)을 새 topic으로 연결했다.
- 합성 실제 패널 및 합성 입력의 실제 공급자,LangSmith 검증 범위를 기록하며 실제 지원 정보, 계정, 세션과 시크릿은 수집하지 않았다.

## [2026-10-01] ingest | CF-140 범용 입력 결과 완료 판정

- Approval-Digest: f613f99c662b07a118bee6e68460f9417d62a0e98246c1c318e9938bd2d78892
- Source-Revision: b63ee0327d26cd7984f9211c7f583c78eee19ef6
- 승인한 두 후보를 [CF-140 bundle](../raw/issues/CF-140/manifest.md)에 기록했다.
- [지원서 패널 안 자동 기입 흐름](topics/autofill-panel-workflow.md)에 범용 쓰기의 실제 값 기반 완료 기준과 result-model,progress verifier의 연계를 추가했다. 기존 CF-90 raw를 보존했다.
- 합성 실제 workflow의 정상,불일치,읽기 불가 결과와 데스크톱,모바일 검증 범위를 기록했다. 전체 커버리지의 별도 통합 테스트 실패는 통과로 기록하지 않았다.

## [2026-10-02] ingest | CF-142 범용 버튼 드롭다운

- Approval-Digest: b1d28af146b567a09987ebfeab7e0ee823bc4be8723710f1f19355b77ac2c7e0
- Source-Revision: ca54009aa971b283f3149710361dc57c666e67e8
- 승인한 두 후보를 [CF-142 bundle](../raw/issues/CF-142/manifest.md)에 기록했다.
- [범용 버튼 드롭다운 안전성](topics/generic-button-dropdown-safety.md)을 추가하고 [패널 흐름](topics/autofill-panel-workflow.md)에 값 보존,재승인 후 재검증,실제 반영 판정을 연결했다. 기존 raw는 보존했다.
- 실사이트 DOM 구조 조사와 합성 실제 Chromium의 4개 수집,선택을 구분한다. 실제 지원 정보와 세션은 기록하지 않고 전체 기존 실패,환경 제한도 전체 통과로 표현하지 않는다.

## [2026-10-02] ingest | CF-144 호스트 루트 디스크 알림

- Approval-Digest: 7e3be48100b9de605c9003b848f9799f83f06d952fabc568c025ee7996026056
- Source-Revision: b8d419b74e081f1d7b248e477e58287cf1819b80
- 승인한 두 후보를 [CF-144 bundle](../raw/issues/CF-144/manifest.md)에 기록하고 [공용 모니터링 시스템](topics/monitoring-system.md)의 Current를 갱신했다. 기존 CF-131 raw는 보존했다.
- 호스트별 90%, 5분 지속 조건과 KeepLast의 상태 유지 및 관측 경계를 기록했다. 합성 Grafana와 mock receiver 검증을 실제 서버 반영이나 Discord 수신으로 해석하지 않는다.

## [2026-10-03] ingest | CF-151 dev 호스트 디스크 임계값 95%

- Approval-Digest: 775160facdfcfd37acb841ce7fabf5338b75644155897a0d05e3243b01a98189
- Source-Revision: 7c81d191c810991aabe856699e680dd75e91df2a
- 승인한 후보 한 건을 [CF-151 bundle](../raw/issues/CF-151/manifest.md)에 기록하고 [공용 모니터링 시스템](topics/monitoring-system.md)의 Current를 갱신했다. 기존 raw는 보존했다.
- dev/staging 95%와 기존 정책 유지, 남은 공간의 대응 여유 감소, 로컬 합성 검증과 사람 담당 운영 반영의 경계를 기록했다.

- 2026-10-03: CF-155 승인 후보를 수집해 [릴리스 브랜치 유지와 정리](topics/release-branch-lifecycle.md)를 추가하고 배포 Runbook에 연결했다.

## [2026-10-03] ingest | CF-154 Grafana HTTP 접속

- Approval-Digest: 2668b9f7c5e2968895780831f9e889ad176c65919d2f21bc26fe184e6bd9016b
- Source-Revision: 732932774645a1576264520f3f4c5c4ba6e6d1d3
- 승인한 두 후보를 [CF-154 bundle](../raw/issues/CF-154/manifest.md)에 기록하고 [공용 모니터링 시스템](topics/monitoring-system.md)의 Current를 갱신했다. 기존 raw는 보존했다.
- HTTP UI 진입점과 수집 인증 분리, 필수 외부 URL, 사람 담당 수동 반영 절차를 기록했다.

## [2026-10-06] ingest | CF-158 장애 분석 로그와 외부 호출 P95

- Approval-Digest: 1cb4110f01da3eb03cd9bd1bd5a5d5ffba56c4dd910990521f61bab3527623cf
- Source-Revision: 15a5e992a3e291263ecfdf564162ea04930094e0
- 승인한 네 후보를 [CF-158 bundle](../raw/issues/CF-158/manifest.md)에 기록하고 [공용 모니터링 시스템](topics/monitoring-system.md)의 Current를 갱신했다. 기존 raw는 보존했다.
- 기본 필터 패널, 요청 연결, 외부 성공 P95와 표본, 수집 상태 해석과 사람 담당 반영 경계를 기록했다.

## [2026-10-07] ingest | CF-164 자동 입력 품질 관측

- Approval-Digest: 86514685359a23e2deeeb4323caf4caeb06c67fbc8a7ef5b488caa55b6a4d2de
- Source-Revision: 94ba74906887c5635b8cc031c047f0e079f43f85
- 승인한 후보 9개와 ADR을 [CF-164 bundle](../raw/issues/CF-164/manifest.md)에 기록하고 [자동 입력 품질 관측과 사람 확인 요청](topics/autofill-quality-observation.md)을 추가했다.
- 기존 운영 모니터링 raw와 Current는 보존하고 품질 관측, 사람 참고 분모와 전용 평일 확인 요청을 별도 주제로 연결했다.

## [2026-10-08] ingest | CF-168 상태 드라이버 실패의 안전 범위 보류

- Approval-Digest: f5b043321be6413904e748fc04484291fde3a9e5fe7378d439566b7bf093ec8b
- Source-Revision: 08107e139501224e8f2a71912c8fe40354f3442e
- 승인한 세 후보를 [CF-168 bundle](../raw/issues/CF-168/manifest.md)에 기록하고 [Greeting 공통 어댑터](topics/adapter-greeting.md), [지원서 패널 안 자동 기입 흐름](topics/autofill-panel-workflow.md), [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 갱신했다. 기존 raw는 보존했다.
- 변경 전 실패 판정 기준, Greeting 어학 수준 필드 단위 보류, `OPTION_UNMATCHED` 보고 범위를 기록했다.

## [2026-10-08] ingest | CF-169 현대, SK 어학 상태 드라이버 실패의 행 단위 격리

- Approval-Digest: 334a004a2a7ed47c3557351c9d59635962c10937400d08d3727cc98f980054e2
- Source-Revision: 3539437b04cb50c42f04b8d4b68a001cefdc173e
- 승인한 세 후보를 [CF-169 bundle](../raw/issues/CF-169/manifest.md)에 기록하고 [현대 어댑터](topics/adapter-hyundai.md), [SK 어댑터](topics/adapter-sk.md), [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 갱신했다. 기존 raw는 보존했다.
- 현대 `.field-group`과 SK `.form-item-group.langExam-Item`의 행 격리 조건, 국적과 우대 여부 드라이버 제외를 기록했다.

## [2026-10-12] ingest | CF-192 Greeting 프로필 import 기술 검증

- Approval-Digest: 09e992e80ac677ab64606c19fe1babcff1e300a589fa7a3f99b93e04eafd01c2
- Source-Revision: 2567a6ab93014787eb155670651796ef5013567c
- 승인한 네 후보를 [CF-192 bundle](../raw/issues/CF-192/manifest.md)과 [Greeting 프로필 import 기술 검증](topics/greeting-profile-import.md)에 기록하고 색인을 추가했다.
- 기존 raw와 자동 기입 정책은 보존하고, 읽기 검증 결과와 제품 구현의 후속 조건을 구분했다.

## [2026-10-12] ingest | CF-192 Greeting 프로필 가져오기 제품 연결

- Approval-Digest: 1d53de70607a0afcdd1bf1ae1d18373d5b927860730dbb1efd1606ce09e551dc
- Source-Revision: aa33c040f7f183a3fce454c89db4dc33f5bda415
- 새로 승인한 네 후보로 아직 병합되지 않은 [CF-192 bundle](../raw/issues/CF-192/manifest.md)과 [가져오기 topic](topics/greeting-profile-import.md)을 제품 구현 상태에 맞춰 갱신했다. 기준 브랜치의 raw는 변경하지 않았다.
- 선택 병합·저장, 이름·날짜·학력 확인, 공통 저장 큐의 충돌 보호와 복구, 합성 fixture 검증의 한계를 기록했다.

- 2026-10-12: CF-192 승인된 전체 필드 가져오기·부분 실패 격리·Aside LF/HLB 검증 근거로 병합 전 raw와 topic을 갱신했다.

## [2026-10-12] ingest | CF-183 확장 품질 보고 fetch 호출 문맥

- Approval-Digest: a0023aa706b1b4fd3c776de453075b9a7718c3ff09d069f63780963d8836fc13
- Source-Revision: f2e0634ff9f81c216211aa47fe1280ecaea613a1
- 승인한 후보 하나를 [CF-183 bundle](../raw/issues/CF-183/manifest.md)에 기록하고 [fetch 호출 문맥](topics/extension-fetch-context.md)을 추가했다. 기존 raw는 보존했다.

## [2026-10-12] ingest | CF-185 Wiki 검증 기준 브랜치

- Approval-Digest: 465066ab4d30dd20534d671736989ccaafc3fda9ae84604459ab37a2b8b066c5
- Source-Revision: 0ca328ce84497e30fa10d300141967ca2116693a
- 승인한 후보를 [CF-185 bundle](../raw/issues/CF-185/manifest.md)에 기록하고 [Wiki 검증 기준 브랜치](topics/wiki-validation-base.md)를 추가했다. 기존 raw는 보존했다.

## [2026-10-12] ingest | CF-190 품질 확인 사이트와 공개 지원서 링크

- Approval-Digest: 8a3b7d0be9741e604a6593e6c683295587c16cb5ad0910c1beb820b07187d79e
- Source-Revision: 7e8b704cc8023a109affd75ec30118ff74597f28
- 승인한 네 후보를 [CF-190 bundle](../raw/issues/CF-190/manifest.md)에 기록하고 [품질 확인 사이트와 링크](topics/quality-site-links.md)를 추가했다. 기존 raw는 보존했다.

## [2026-10-12] ingest | CF-195 공고 단위 품질 확인

- Approval-Digest: 638fd7c699ebcece0e16268c71ab4779bde8f1f9a9fbd46757444b88a4ac2d47
- Source-Revision: 6783d4d0b2c9db9717c696196bc63ad9e45b3de1
- 승인한 네 구현 기준과 ADR 195를 [CF-195 bundle](../raw/issues/CF-195/manifest.md)에 기록하고 [품질 확인 사이트와 링크](topics/quality-site-links.md)를 갱신했다. 기존 raw는 보존했다.

## [2026-10-12] ingest | CF-197 시스템 PR 계약

- Approval-Digest: 179ef852f0c27dfbb2cc374949e8b18360c58d912b79a13648622ae02d0c6fc7
- Source-Revision: c2f545f5c1349b1da28feb5203bbbe9ffaf4b525
- 승인한 두 항목을 [CF-197 bundle](../raw/issues/CF-197/manifest.md)에 기록하고 [시스템 PR 계약](topics/release-pr-contract.md)을 추가했다. 기존 raw는 보존했다.

## [2026-10-13] ingest | CF-201 품질 관측 인터럽트 처리

- Approval-Digest: 8e6c08112dd8956d9e9e3b96c057d46cb46125a296ac59b397cb4dbfb21fe226
- Source-Revision: 149244d91f4108c183a9b09e22136bbf8a90e6b3
- 승인한 후보를 [CF-201 bundle](../raw/issues/CF-201/manifest.md)에 기록하고 [품질 관측 인터럽트 처리](topics/quality-observation-interruption.md)를 추가했다. 기존 raw는 보존했다.

## [2026-10-13] ingest | CF-204 품질 report 종료 전송

- Approval-Digest: c77035f9272a13a0c57efcb4397b53809a4cc8f2e4d79b61eb72bafe0e8cc0f3
- Source-Revision: d0ab0303e2b9514b40a32b316f5b88d434d56693
- 승인한 후보를 [CF-204 bundle](../raw/issues/CF-204/manifest.md)에 기록하고 [품질 report 전송 시점](topics/quality-report-lifecycle.md)을 추가했다. 기존 raw는 보존했다.

## [2026-10-13] ingest | CF-207 공용 MongoDB 관측

- Approval-Digest: a6f687d3bd725214fa37de4509a5f0ba195e8fb80ffe2272f2a4381f9acffa2b
- Source-Revision: cbd283762b4b30a485f1ce8be1f48680d00c65cb
- 승인한 세 후보를 [CF-207 bundle](../raw/issues/CF-207/manifest.md)에 기록하고 [공용 모니터링 시스템](topics/monitoring-system.md)을 갱신했다. 기존 raw는 보존했다.

## [2026-10-12] ingest | CF-193 간단 프로필 등록과 첫 클릭률

- Approval-Digest: eea777b397530073223f8dde4d136056a3edb99391d3a4c5bf27968b0b414859
- Source-Revision: a1494f67fb6eaa7b47f328254c1747045670dbae
- 승인한 두 후보를 [CF-193 bundle](../raw/issues/CF-193/manifest.md)에 기록했다.
- [랜딩, 온보딩](topics/landing-onboarding.md)과 [이용 계측](topics/usage-analytics.md)의 Current를 갱신하고 이전 raw와 개인정보 경계를 보존했다.

## [2026-10-13] ingest | CF-193 단계형 프로필 등록과 첫 클릭률 보완

- Approval-Digest: 8ff319811d59ad9d3db60a1b14a87bdf53acb34f44e6755289f0226655a7edf1
- Source-Revision: 070b6c55185da237903ec915b2798a8ace7cf47e
- 새로 승인한 두 후보에 맞춰 아직 병합되지 않은 [CF-193 bundle](../raw/issues/CF-193/manifest.md)을 갱신했다.
- [랜딩, 온보딩](topics/landing-onboarding.md)의 단계형 질문, 선택 보충, 같은 탭 전환과 [이용 계측](topics/usage-analytics.md)의 단계형 첫 저장 표현을 현재 상태로 기록했다. 기존 개인정보 경계와 웹 시연 경계는 보존했다.

## [2026-10-14] ingest | CF-184 사이트별 자동 입력 결과

- Approval-Digest: 44786fd7c6ee3529b9ffdbe14c2f183836d556bf6b822ad4e86d2dc0019caf3d
- Source-Revision: 05b7a90ec1a02050b8ded4adc703f5edc3e6a9d4
- 승인한 세 후보를 [CF-184 bundle](../raw/issues/CF-184/manifest.md)에 기록하고 [사이트별 자동 입력 결과와 일별 그래프](topics/autofill-quality-dashboard.md)를 추가했다. 기존 품질 관측 주제에서 연결하고 기존 raw는 보존했다.

## [2026-10-15] ingest | CF-192 한 화면 가져오기 검토

- Approval-Digest: dcf2130a93c947448df405fedb580e0143e8a836eeca0e6a06be55c783062682
- Source-Revision: f926716d0f1efc792d8129f6d2dff8df6f98cdc5
- 승인한 후보 8개에 맞춰 아직 병합되지 않은 [CF-192 bundle](../raw/issues/CF-192/manifest.md)을 갱신했다.
- [Greeting 지원서에서 프로필 가져오기](topics/greeting-profile-import.md)의 현재 상태를 한 화면 검토, 새 값 미리 선택, 확인 카드, 중복 행 안내, 원본 칸 강조, 화면 문구 규칙으로 갱신했다.

## [2026-10-15] ingest | CF-192 실행 정책 기반 가져오기 통합

- Approval-Digest: e7990fbc0dfac3e68910c58c5e8a6037f640da03eae1c85b69c822281d58ccb1
- Source-Revision: 843c7ebb10e771ac51570dfff7efc8fbda2aded2
- 최신 develop 병합 뒤 승인한 후보 10개에 맞춰 아직 병합되지 않은 [CF-192 bundle](../raw/issues/CF-192/manifest.md)을 갱신했다.
- [Greeting 지원서에서 프로필 가져오기](topics/greeting-profile-import.md)에 실행 정책 기반 읽기, 가져오기 전용 민감 범주, 구분값 기준 추가 전공을 반영했다.

## [2026-10-16] ingest | CF-192 실사이트 테스트와 재가져오기 보완

- Approval-Digest: 9a96f691055d378fe05e9106fab5ed1b61926d2ef0fba8e9fc7a8b5d03d35c0b
- Source-Revision: 79a3dd19f1fc99bcfb4ac0482bf9d2c3f9a944c6
- 승인한 후보 12개에 맞춰 아직 병합되지 않은 [CF-192 bundle](../raw/issues/CF-192/manifest.md)을 갱신했다.
- [Greeting 지원서에서 프로필 가져오기](topics/greeting-profile-import.md)에 재가져오기 생략 조건과 실사이트 테스트 범위를 반영했다.

## [2026-10-19] ingest | CF-281 범용 범주 안 JEV 매칭 누락 원인과 의미 근거 보강

- Approval-Digest: acf6371d55c2272e43692af2e5a7010dc364ddd8162a37b4d7811aeea30b05b8
- Source-Revision: eac609ea083a39ef9c92217abf4cf36affbca43a
- 승인한 후보 3개를 [CF-281 bundle](../raw/issues/CF-281/manifest.md)로 수집하고 [범용 범주 안 JEV 매칭 누락 원인과 의미 근거 보강](topics/generic-category-semantic-matching.md)을 추가했다.

## [2026-10-19] ingest | CF-281 Astra 게이트 B1·B2 정정

- Approval-Digest: f2f0727ce2014c09ef0ec6cf3df54c6f4b44d96e4947aa890fa069fa6f457ec8
- Source-Revision: 25ffdcba6bea7406a704b0499e079867a9893e89
- 사용자 사전 승인 범위에서 후보 4개로 아직 병합되지 않은 [CF-281 bundle](../raw/issues/CF-281/manifest.md)을 갱신했다.
- 기존 등급·점수 계약을 등급 전용으로 좁힌 잘못된 설명을 정정하고, 원본에는 없는 프로젝트 상세 반례를 별도 합성 변이로 명시한 출처를 반영했다.

## [2026-10-19] ingest | CF-177 Hplace 공통 실행 정책과 필드 현황

- Approval-Digest: 5a54ecda82fcd8b70574c9b3b35910433c10db4823ea2ad8b15ef0bd74df4b97
- Source-Revision: c35f229db509ad1fc7d3cc440729a026afb359db
- 승인 후보 파일 전체 UTF-8 바이트의 SHA-256을 재확인하고 [CF-177 bundle](../raw/issues/CF-177/manifest.md)에 계약·현황·결정·관측·검증·후속 후보를 수집했다.
- [Hplace 어댑터](topics/adapter-hplace.md)를 추가하고 [개발 경계](topics/adapter-development.md), [필드 현황](topics/adapter-field-inventory.md)의 Current와 History를 갱신했다. 다른 회사 현황과 기존 raw는 보존했다.
- 127키/사이트 전용27행, 로컬 구현/과거 관측/PENDING-live, 호환 배포 순서를 구분하며 실제 지원값·계정·세션·대화 전문은 저장하지 않았다.

## [2026-10-20] ingest | CF-288 분석 응답과 품질 관측의 비동기 분리

- Approval-Digest: 541589a83e078dd8c571a98b42c1ffd6b5e7bb1e05be47336ad246322b7458a9
- Source-Revision: 541f4c2e473b8575e00ac1d154c41bec9b96fa61
- 승인한 정책 후보 3개와 ADR 전문을 [CF-288 bundle](../raw/issues/CF-288/manifest.md)에 기록했다.
- [비동기 품질 처리](topics/async-quality-observation.md)를 추가하고 기존 품질 관측, report 시점과 이전 실행기의 인터럽트 계약에 현재 구조를 연결했다.

## [2026-10-20] ingest | CF-296 품질 가공 경계 이동과 배치 보고

- Approval-Digest: a0fe90430f2ca019308b9afcef2767a057cb22986e6ae6f486e20ef30982d2da
- Source-Revision: e0730141498ad616f3f0325caac3fc196e998bf5
- 승인한 후보 4개를 [CF-296 bundle](../raw/issues/CF-296/manifest.md)에 기록했다.
- [비동기 품질 처리](topics/async-quality-observation.md)와 [보고 시점](topics/quality-report-lifecycle.md)을 현재 구조로 갱신했다.

## [2026-10-20] ingest | CF-304 프론트 테스트 shard 분할과 병합 검증

- Approval-Digest: 1353a9195e46ac8fd65e3b6c6fb4ce01fc241997b71801d04ea16584531abb88
- Source-Revision: c200452ef88ebab2ecbb148a70f58d54eb229f92
- 승인한 후보 6개(ADR, topic 갱신, Vitest 동작 사실, shard 수 결정 근거, 제품 수집 캐시 근거, 진단 근거)를 [CF-304 bundle](../raw/issues/CF-304/manifest.md)에 기록했다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 CI 경계를 shard 실행과 병합 검증으로 갱신하고 CF-178 실행 경계를 History로 옮겼다.

## [2026-10-20] ingest | CF-177 Hplace step 2·3 실화면 수정

- Approval-Digest: fdbe4510fabdf1aa3e1f9a6e7373ba1558ada47bdde352eea116187bcf17ef52
- Source-Revision: f5866191b17bb75cd5250c76f8bc2f6242ab1a54
- 승인 후보 파일의 신규 후보 절(K41–K55) UTF-8 바이트의 SHA-256을 재확인하고, 아직 병합되지 않은 [CF-177 bundle](../raw/issues/CF-177/manifest.md)에 새 문서를 추가했다. 기존 7개 문서와 manifest 머리말은 바꾸지 않고 topic 절 세 개를 덧붙였다.
- [Hplace 어댑터](topics/adapter-hplace.md), [개발 경계](topics/adapter-development.md), [필드 현황](topics/adapter-field-inventory.md)의 Current와 History를 갱신하고 검색 확정·driver 실행·선택지·날짜 정밀도·live-eval 하네스 경계를 반영했다. 키별 지원 분류 수는 바꾸지 않았다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-20] ingest | CF-177 Hplace C12·C13와 미검증 테넌트 시연 수정

- Approval-Digest: 542da5f91de838b7628a627f71c8299e1434cc346667f7aea70ea92d50921a61
- Source-Revision: 6a7a14174ccf6b21ae691254fbec78bb63aa22e1
- 3차 후보 파일(K56–K65) 전체 UTF-8 바이트의 SHA-256을 재확인하고, 아직 병합되지 않은 [CF-177 bundle](../raw/issues/CF-177/manifest.md)에 새 문서를 추가했다. 기존 문서와 manifest의 앞선 절은 바꾸지 않고 topic 절 세 개를 덧붙였다.
- [Hplace 어댑터](topics/adapter-hplace.md), [개발 경계](topics/adapter-development.md), [필드 현황](topics/adapter-field-inventory.md)의 Current와 History를 갱신하고 정제 fixture 대조, 프로젝트154 활성화, C14 종료, 지원 방식 판별, 현주소 없는 기본정보, 병역 날짜 정밀도, 영문 이름 순서 기본값을 반영했다. 키별 집계는 구현 95·의미 불일치 13·구조 미확인 16으로 바꿨다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-20] ingest | CF-177 Hplace KDI 후속 수정과 구조 미확인 칸 표시

- Approval-Digest: 1f3a2c11feb57fc5644601525129931c8a94c47711ea779bde7c6e96b59ba32d
- Source-Revision: 82bf5e6cc0a00110f3b8efaf36fad800055ad6ad
- 4차 후보 파일(K66–K69) 전체 UTF-8 바이트의 SHA-256을 재확인하고, 아직 병합되지 않은 [CF-177 bundle](../raw/issues/CF-177/manifest.md)에 새 문서를 추가했다. 앞선 절과 문서는 바꾸지 않고 topic 절 세 개를 덧붙였다.
- [Hplace 어댑터](topics/adapter-hplace.md), [개발 경계](topics/adapter-development.md), [필드 현황](topics/adapter-field-inventory.md)의 Current와 History를 갱신하고 생년월일 선택 앵커(K62 정정), 홍길동 예시 순서(K64 정정), 구조 미확인 칸 표시, 진단 로그 기본 꺼짐을 반영했다. 키별 집계는 바꾸지 않았다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-20] ingest | CF-177 Hplace 후속 보완 묶음과 저장 페이지 재로드 보고

- Approval-Digest: 47b52e686c57595fd3b1f51c382fa6aa0bbe447631c0dab2b4b9c3c38cbc1bda
- Source-Revision: b80992013b59475c28f3164e904c70355c3778d0
- 5차 후보 파일(K70–K76, K75-1 포함) 전체 UTF-8 바이트의 SHA-256을 재확인하고, 아직 병합되지 않은 [CF-177 bundle](../raw/issues/CF-177/manifest.md)에 새 문서를 추가했다. 앞선 절과 문서는 바꾸지 않고 topic 절 세 개를 덧붙였다.
- [Hplace 어댑터](topics/adapter-hplace.md), [개발 경계](topics/adapter-development.md), [필드 현황](topics/adapter-field-inventory.md)의 Current와 History를 갱신하고 칸 단위 독립 인식(K66 정정), native 실행기 효율, 안내 구분, 전 프로필 시드, 금지 동작·재실행 회귀, 저장 후 다시 연 페이지의 기존 행 보고, CI 한도를 반영했다. 키별 집계는 바꾸지 않았다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-21] ingest | CF-271 Greeting 가져오기 진입과 저장 완료 계측

- Approval-Digest: dbc296eaa5b5917ca69dc5431dd4f54ef1543cbfb1c8cf8c22a0ca85da05d840
- Source-Revision: 0de01651f6ce0d02f56038013c724d212096e987
- 승인된 후보 4개를 [CF-271 bundle](../raw/issues/CF-271/manifest.md)에 기록하고 CF-193 계측 문서를 대체했다.
- [선택적 이용 계측](topics/usage-analytics.md)의 Current와 History를 갱신하고 가져오기 이벤트 의미, 비교 저장 경계, 발생 화면과 계측 도구 범위를 반영했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-21] ingest | CF-310 실사이트 QA 하네스의 요청 구조와 브라우저 운영 함정

- Approval-Digest: 613b4acd5fd87f8d2186b4ac401715fbed539b93eea1421f11163fb5591ee258
- Source-Revision: 149b350a7ed85aefcb65448f816c6901d30f2b12
- 승인된 후보 5개를 [CF-310 bundle](../raw/issues/CF-310/manifest.md)에 기록하고 승인 후보 스냅샷의 SHA-256을 재확인했다.
- [Hplace 어댑터](topics/adapter-hplace.md), [Greeting 어댑터](topics/adapter-greeting.md), [현대 어댑터](topics/adapter-hyundai.md), [실사이트 평가](topics/live-autofill-evaluation.md)의 Current와 History를 갱신하고 MRS2 저장·조회·무저장 이동 요청, Greeting 검색 서버 액션, 현대 Map·Set 재정의, 새로고침 원복과 Playwright 대화상자 자동 처리를 반영했다. 어댑터 동작과 필드 현황은 바꾸지 않았다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-21] ingest | CF-312 숨은 다른 단계 control의 학력 행 단계 검사 제외

- Approval-Digest: a3e5bc3e0b8bda65a9fa8cb88dd5be5b92e6e6a2e3634c372b6905d203446686
- Source-Revision: cc49b605ada7dddc16ae21ba5ffc599071daad72
- 승인된 후보 3개를 [CF-312 bundle](../raw/issues/CF-312/manifest.md)에 기록하고 CF-307 구조 반복 실행 후속 조사 문서를 대체했다.
- [범용 구조 반복 실행](topics/generic-structure-loop.md)의 Current와 History를 갱신하고 미확정 가설 절을 확인된 경계로 바꿨다.

## [2026-10-21] ingest | CF-313 오프라인 기입 정확도 측정과 달력 최종 확인

- Approval-Digest: 7c2efdcde535f2e513f787da9c444f7014e643c42b7700b2296460049497292f
- Source-Revision: cdd1bd0f10765a040096ce32f143cca9f552a6f2
- 승인된 후보 C1~C3과 실측 기준선을 [CF-313 bundle](../raw/issues/CF-313/manifest.md)에 기록했다.
- [오프라인 기입 정확도 측정](topics/offline-write-accuracy.md)을 새로 만들고 [범용 연월 달력 선택](topics/generic-calendar-selection.md)의 Current와 History를 갱신했다.

## [2026-10-22] ingest | CF-310 실사이트 QA 측정에서 확인한 SK 행 구조, 에이치닷 4단계·패널, 하네스 한계

- Approval-Digest: 6e367ec4018bfd976fab32c98e94b94d35cfc59d33de0747f61917e65736919f
- Source-Revision: 733c097092f54154e8be5e91bb4b10863b75c193
- 승인된 후보 5개를 [CF-310 bundle](../raw/issues/CF-310/manifest.md)의 두 번째 수집으로 기록하고 승인 후보 스냅샷의 SHA-256을 재확인했다.
- [SK 어댑터](topics/adapter-sk.md), [Hplace 어댑터](topics/adapter-hplace.md), [실사이트 평가](topics/live-autofill-evaluation.md)의 Current와 History를 갱신하고 R262309형 고교 행의 재식별 실패, 4단계 분석 `BAD_REQUEST`와 패널 집계 의미, 원복 재키 대조와 표시 규칙의 한계를 반영했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-22] ingest | CF-310 결함 수정에서 확인한 정책 별칭 위치, SK v38 재식별, 빈 단계 분석 생략, 현대 코드 수집 한계, 하네스 재진입

- Approval-Digest: 9fd9bbce11f926e2cc6027742160d7265ecdcdc034a816df189c47238a86477c
- Source-Revision: c5d703f411b7220829268ddf260a289e6cf48814
- 승인된 후보 5개를 [CF-310 bundle](../raw/issues/CF-310/manifest.md)의 세 번째 수집으로 기록하고 승인 후보 스냅샷의 SHA-256을 재확인했다.
- [SK 어댑터](topics/adapter-sk.md), [Greeting 어댑터](topics/adapter-greeting.md), [Hplace 어댑터](topics/adapter-hplace.md), [현대 어댑터](topics/adapter-hyundai.md), [실사이트 평가](topics/live-autofill-evaluation.md)의 Current와 History를 갱신하고 v38·v18 별칭 위치, 재학 상태 select 기준 재식별, 수락 필드 0건의 분석 생략, 버튼형 선택지 코드 한계, 재설치 뒤 재진입과 응답 없는 탭 처리를 반영했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-22] ingest | CF-310 분할 이메일 판정의 도메인 값 근거

- Approval-Digest: c3c933ce146ec66b3958185c45de2324286cfc9db5328bf598208472fae6e941
- Source-Revision: e8e5894173856ba86ca4c3dbdc95ba1aff818dfc
- 승인된 후보 1개를 [CF-310 bundle](../raw/issues/CF-310/manifest.md)의 네 번째 수집으로 기록하고 승인 후보 스냅샷의 SHA-256을 재확인했다.
- [범용 분할 이메일 보호](topics/generic-split-email-safety.md)의 Current와 History를 갱신하고 선택지 값도 판정 근거로 삼는 변경을 반영했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-22] ingest | CF-314 실사이트 기입 정확도 재평가와 측정 절차 정정

- Approval-Digest: 3b1b53de6da1130d6b2be74e11daeec4eb5ead2032558d24e250d1b88b7a691b
- Source-Revision: bf66253f85182b607d91503716f577bf74952147
- 승인된 지식 후보 세 교훈과 실측 수치를 [CF-314 bundle](../raw/issues/CF-314/manifest.md)에 기록하고 CF-173 평가 계약 1.1 측정 절차를 이 topic의 현재 근거로 대체했다.
- [실사이트 자동 입력 평가 워크플로우](topics/live-autofill-evaluation.md)의 Current와 History를 갱신하고 가시 칸 두 시점 측정, 단계별 지표 분리, 숨은 중복 칸 판정을 반영했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-23] ingest | CF-330 병합된 작업 브랜치 자동 정리

- Approval-Digest: 62fd194700b267b992a92148291f6cee2e7d19b3a42e71a54f2757362e620225
- Source-Revision: a429fa8a1a4ebab19635d0dfe327a806edc425ee
- 승인된 후보 3개 중 ADR을 [CF-330 bundle](../raw/issues/CF-330/manifest.md)에 기록하고 [작업 브랜치 정리](topics/branch-cleanup.md) topic을 신설했다.
- [릴리스 브랜치 유지와 정리](topics/release-branch-lifecycle.md)의 수동 정리 문장을 새 topic 링크로 바꿨다. Current와 History는 CF-155를 유지했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-23] ingest | CF-327 배포 정책 Wiki 통합 정리

- Approval-Digest: 460019c1c58c3248f460202a9b0e81f8fa783ffef0981abc96f7bccb2ae237f0
- Source-Revision: 82bcb5cd7e384096ee9b6f70e7f71803ed561af6
- 승인된 후보 6개를 [CF-327 bundle](../raw/issues/CF-327/manifest.md)에 기록하고 승인 후보 스냅샷의 SHA-256을 확인했다.
- [배포 Runbook](topics/deployment-runbook.md), [CI/CD 설정](topics/cicd-setup.md), [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current와 History를 갱신하고 [확장 프로그램 릴리스](topics/extension-release.md), [확장·백엔드 호환 배포](topics/release-compatibility.md)를 신설했다.
- workflow 11개와 infra 스크립트를 구현 기준으로 대조했고, 운영 host 주소·포트 값·시크릿 값·대화 전문은 저장하지 않았다.

## [2026-10-23] ingest | CF-323 릴리스 시작 기준 커밋 선택

- Approval-Digest: 657002f335f7ca06d16eeec0d7e8b4c8e669da4b86130cf31ec5afafcf2aee92
- Source-Revision: 576973c
- 승인된 후보 1개를 [CF-323 bundle](../raw/issues/CF-323/manifest.md)에 기록하고 CF-327 운영 배포 파이프라인 근거 위에 Start release 기준 커밋 선택을 얹었다.
- [배포 Runbook](topics/deployment-runbook.md)의 Current를 CF-323으로 바꾸고 CF-327을 History에 남겼다. 현재 상태에 Start release 기준 커밋 선택을 반영했다.
- 실제 지원값·계정·세션·URL·대화 전문은 저장하지 않았다.

## [2026-10-24] ingest | CF-333 실사이트 QA 하네스 테스트 전용 모드 전환

- Approval-Digest: e3220900fa34d5fd1ee3718f11713ef2c78fa8bbdb93741c0fa6e1be570f8e41
- Source-Revision: fe78625
- 승인된 후보 7개를 [CF-333 bundle](../raw/issues/CF-333/manifest.md)에 세 payload로 기록했다. 실사이트 평가(테스트 계정 모드, 설치본 잠금, 채점 재사용·합계 재계산, 새 정책 검증 환경), 현대 어댑터(작성 화면 재진입 불가, 입사·퇴사연월일 일자 누락, 종료사유 자유입력 오배치), 배포 Runbook(정책 활성 버전은 seeder가 바꾸지 않음, 4값 대조와 배포 뒤 전환).
- [실사이트 자동 입력 평가 워크플로우](topics/live-autofill-evaluation.md), [현대 어댑터](topics/adapter-hyundai.md), [배포 Runbook](topics/deployment-runbook.md)의 Current를 CF-333으로 바꾸고 앞선 근거를 History에 남겼다.
- 실제 지원값·계정·세션·URL 쿼리·대화 전문은 저장하지 않았다.

## [2026-10-24] ingest | CF-337 seeder 활성 정책 버전 동기화

- Approval-Digest: 6c29dfc9ca6d0ca7fea721df4041a85987539e910dbf6c16e0678d96f4e27af0
- Source-Revision: 7fd5b68
- 승인된 후보 2개를 [CF-337 bundle](../raw/issues/CF-337/manifest.md)에 payload 하나로 기록했다. 정책 활성 버전의 정본은 배포 커밋의 seed이고 seeder가 모든 환경에서 DB를 seed에 맞추며(롤백 포함), 운영 배포 승인이 전환 승인이라 수동 Mongo 전환을 폐기한다. 4값 대조 중 seed·DB 버전은 `GET /api/v1/policy-versions`로 읽는다.
- [배포 Runbook](topics/deployment-runbook.md)의 Current를 CF-337로 바꾸고 CF-333 근거를 History에 남겼다.
- 실제 지원값·계정·세션·시크릿·대화 전문은 저장하지 않았다.

## [2026-10-24] ingest | CF-335 현대 경력 날짜·종료사유·자격 등급 수정

- Approval-Digest: 3de73b5b4b19338686b279ee3ded763a4466714ccbd4414c4fda84d6d885eb39
- Source-Revision: c157a16
- 승인된 후보 3개를 [CF-335 bundle](../raw/issues/CF-335/manifest.md)에 두 payload로 기록했다. 현대 어댑터(버튼형 선택지 코드의 읽기 전용 수집과 CF-310 관측 정정, trigger에 name이 없어 id로만 구분, 정책 v25의 경력 날짜·종료사유·자격 등급 매핑), 필드 현황(v25 지원 범위와 전과/편입 보류).
- [현대 어댑터](topics/adapter-hyundai.md)와 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-335로 바꾸고 앞선 근거를 History에 남겼다.
- 실제 지원값·계정·세션·대화 전문은 저장하지 않았다. 선택지 코드 표는 공개 선택지다.

## [2026-10-25] ingest | CF-336 현대 학교명 검색 미확정

- Approval-Digest: 8f1781e209bbaec70946dac4806881f408aad04f7710e76f7df5de24a586fdee
- Source-Revision: 0df5dc2
- 승인된 후보 4개를 [CF-336 bundle](../raw/issues/CF-336/manifest.md)에 두 payload로 기록했다. 현대 어댑터(사이트 바깥 클릭 핸들러가 보이는 검색 창 전부의 표시값을 첫 창 기준으로 지움 → 확장이 창을 닫고 기다리는 수정, 결과 패널은 DOM 값 기준 "확인 필요" 판정이라는 정정, 카탈로그 신원 없는 검색의 "여러 개"), 실사이트 평가(합성 프로필 학교 검색 한계, reset의 버튼형 위젯 잔여와 학력 준비 중단, 읽기 전용 관찰).
- [현대 어댑터](topics/adapter-hyundai.md)와 [실사이트 자동 입력 평가 워크플로우](topics/live-autofill-evaluation.md)의 Current를 CF-336으로 바꾸고 앞선 근거를 History에 남겼다.
- 실제 지원값·계정·세션·대화 전문은 저장하지 않았다.

## [2026-10-25] ingest | CF-334 컬리 구조 반복 분석 0/81 간헐 결함

- Approval-Digest: acc59bf96d7344d991b653eadd0a2176e178eb4f64ddbc6260622d7e2ee5adef
- Source-Revision: a36ea0e
- 승인된 후보 4개를 [CF-334 bundle](../raw/issues/CF-334/manifest.md)에 두 payload로 기록했다. Greeting 어댑터(드라이버가 열어 둔 Ark UI 팝오버의 `aria-hidden`이 양식 전체를 숨김으로 수집시켜 재결합이 전 칸 실패 → 숨김 감지 시 Escape로 닫고 재수집, 남는 칸은 결과 경고에 이름 표시, `searchFlows.cleanup`의 빈틈과 v19 보강 후보), 실사이트 평가(서비스 워커 API는 context 단위 관찰, 디버그 콘솔 객체로 회차 diff, 첫 재현에서 멈추는 반복 루프, 컬리 0/81은 백엔드 응답이 아니라는 정정).
- [Greeting 공통 어댑터](topics/adapter-greeting.md)와 [실사이트 자동 입력 평가 워크플로우](topics/live-autofill-evaluation.md)의 Current를 CF-334로 바꾸고 앞선 근거를 History에 남겼다.
- 실제 지원값·계정·세션·요청 본문·대화 전문은 저장하지 않았다.

## [2026-10-25] ingest | CF-346 Greeting 검색 직접 입력 선택지 미사용

- Approval-Digest: fe9263182f4be99fa243d40d23b9a65061d4226063cc78707b5149c59599feb3
- Source-Revision: d5a5005
- 승인된 후보 5개를 [CF-346 bundle](../raw/issues/CF-346/manifest.md)에 세 payload로 기록했다. Greeting 어댑터(정확 항목이 없을 때 사이트가 붙이는 `직접 입력하기:“값”` 선택지의 구조와 종류별 제공 여부, v19 `directSearch` 범위 확대, `SEARCH_NO_EXACT_MATCH`·`SEARCH_AMBIGUOUS`·`SEARCH_NO_RESULTS`·`SEARCH_TIMEOUT` 사유 보고, 같은 값 재기입의 범용 흐름 후보, 카카오게임즈 기존 미해결 항목), 필드 현황(v19 지원 범위 표), 실사이트 평가(합성값 프로필 전수 조사 절차, 새 볼륨 로컬 스택으로 새 정책 버전 검증, 드라이버 진단 로그).
- [Greeting 공통 어댑터](topics/adapter-greeting.md), [어댑터 필드 현황](topics/adapter-field-inventory.md), [실사이트 자동 입력 평가 워크플로우](topics/live-autofill-evaluation.md)의 Current를 CF-346으로 바꾸고 앞선 근거를 History에 남겼다.
- 실제 지원값·계정·세션·대화 전문은 저장하지 않았다. 전수 조사 값은 합성값이다.

## [2026-10-25] ingest | CF-348 공고 구독 알림 서버

- Approval-Digest: 41070bd2e6e1cd5e2c2f81feb60063cd207325b077be71f1ee0b00b3eb0ab7fd
- Checkpoint-Candidate-Digest: f2db20a764a70d467ff37168a4b737bc7b35749f287bd0fbdf2d949cad5d2f31
- Source-Revision: 650d289
- 승인된 후보 2개 중 ADR을 [CF-348 bundle](../raw/issues/CF-348/manifest.md)에 기록하고 [공고 구독 알림](topics/job-posting-notifications.md) topic을 신설했다. ADR은 Issue #348 본문의 후보 전문을 상태 '승인됨', 관련 Issue #348·#349·#350으로 바꾸고 결과 끝에 단계적 도입 경로(1차 대안 B 실측 → 2차 대안 C는 장애 격리·채널 확장 이유로 같은 숫자 비교)와 숫자의 근거(구독자 1,000명, 하루 5건, 최악 5,000건, FCM 100ms 가정, 큐 필요 지점 약 8,400건)를 더했다.
- 다른 topic 문서는 바꾸지 않았다. 실제 지원값·계정·세션·시크릿·VAPID 키·구독 endpoint·대화 전문은 저장하지 않았다.

## [2026-10-26] ingest | CF-349 확장 Web Push 구독과 공고 알림

- Approval-Digest: dab518584df0f2191e1b2b11ab24a5ebda3ed6297255baad4e3e5142db471952
- Source-Revision: 7dd0712
- 승인된 후보 5개를 [CF-349 bundle](../raw/issues/CF-349/manifest.md)에 두 payload로 기록했다. 확장 Web Push(설치·시작·켜기·알람·구독 변경이 `sync()`로 수렴하는 구독 수명주기와 상태 6종·재시도 규칙, `userVisibleOnly: false`와 Chrome 121 하한의 조용한 푸시 수신, 중복·마감 억제, 사용자 클릭으로만 탭을 여는 알림 정책과 CF-161 저장 연결, `push-api.ts` 계약 정본과 PR #351 대조, 공지함·구독 설정 화면 결정), 계측(이벤트 7개와 surface `notification`, `posting_id`만 허용).
- 새 topic [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md)을 만들고 [선택적 이용 계측](topics/usage-analytics.md)의 Current를 CF-349로 바꾸고 앞선 근거를 History에 남겼다.
- 구독 endpoint·키, 실제 공고·프로필 값, 대화 전문은 저장하지 않았다.

## [2026-10-26] ingest | CF-349 범위 수정: 알림 표시 자가 진단·미확인 배지·열기 자동 저장

- Approval-Digest: a13a98b7258ec33fcc5fa174e18f6134f21ade908376db2df0d821e4042b7010
- Source-Revision: 33c6c45
- 승인된 후보 9개(앞선 5개 유지, 6~9 신규)를 [CF-349 bundle](../raw/issues/CF-349/manifest.md)에 반영했다. 확장 Web Push payload에 OS 알림 허용을 감지할 수 없어 사용자 응답으로 확인하는 자가 진단(테스트 알림은 버튼 클릭으로만, 카드 노출 조건, OS별 안내, 온보딩 발신자 허용 범위), 미확인 배지(`careerForm.push.unread`, 숫자만, 공지함 열람 시 0, 재시작 복원, 사이드 패널 개수), 열기 자동 저장(기본 켜짐, 세 경로, 후속 알림·카드의 취소), 화면 정리(공지함 3건 접기, 설정 패널 위치, 128px 알림 아이콘)와 2026-10-26 실기동 확인 범위·한계를 더했다. 계측 payload에 이벤트 3종과 `answer`·`trigger` 속성을 더했다.
- [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md)과 [선택적 이용 계측](topics/usage-analytics.md)의 현재 상태와 색인 요약을 갱신했다.
- 구독 endpoint·키, 실제 공고·프로필 값, 대화 전문은 저장하지 않았다.

## [2026-10-26] ingest | CF-349 직무 선택 입력

- Approval-Digest: a614605e0a14261d727cde1371ebc8ba7c290d69bd5f59da72f0fbc7f2a8d8dc
- Source-Revision: 5b0a3f6
- 승인된 후보 10개(앞선 9개 유지, 10 신규)를 [CF-349 bundle](../raw/issues/CF-349/manifest.md)에 반영했다. 확장 Web Push payload에 직무 선택 입력(payload·목록의 `role` 누락·빈 문자열 수용, 알림 제목과 카드 분기, CF-161 모델 회사명만 필수, 폼 `required` 제거, 보급 전 운영 규칙) 절을 더했다.
- [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md)의 현재 상태와 색인 요약을 갱신했다.
- 구독 endpoint·키, 실제 공고·프로필 값, 대화 전문은 저장하지 않았다.

## [2026-10-26] ingest | CF-349 표시 지연 계측

- Approval-Digest: 58fbaa1907e00e8d62c1b4f88adb4413722dae936a4a5931773699a306f41f97
- Source-Revision: 480e75f
- 승인된 후보 11개(앞선 10개 유지, 11 신규)를 [CF-349 bundle](../raw/issues/CF-349/manifest.md)에 반영했다. 계측 payload에 알림 표시 이벤트의 `delay_ms`(payload `sentAt` 기준, 0~24시간 클램프)와 허용 목록, 키 없는 빌드의 `console.debug` 기록을, 확장 Web Push payload에 `sentAt` 선택 수용과 기준 수치 목적을 더했다.
- [선택적 이용 계측](topics/usage-analytics.md)과 [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md)의 현재 상태와 색인 요약을 갱신했다.
- 구독 endpoint·키, 실제 공고·프로필 값, 대화 전문은 저장하지 않았다.

## [2026-10-26] ingest | CF-350 Web Push VAPID 시크릿과 알림 기능 배포 설정

- Approval-Digest: e4434614c1e89a70afbbcc7888e48e4574efd1d8e82b811f02845fc4de049961
- Source-Revision: cc7215e
- 승인된 후보 2개를 [CF-350 bundle](../raw/issues/CF-350/manifest.md)에 두 payload로 기록했다. CI/CD 설정(알림 토글·선택값 2개·VAPID 시크릿 3개의 전달 경로로 변수 13개·시크릿 10개, 빈 문자열과 Spring placeholder 기본값 때문에 compose가 선택값 기본값을 채우는 이유, Environment 값은 다음 배포에서만 반영되는 점과 환경별 재배포 트리거), 배포 Runbook(병합 전 점검표의 운영 알림 토글 결정 항목, 스테이징 활성화 순서, 키 회전의 구독 무효).
- [CI/CD 설정](topics/cicd-setup.md)과 [배포 Runbook](topics/deployment-runbook.md)의 Current를 CF-350으로 바꾸고 앞선 근거를 History에 남겼다. 절차의 Wiki 밖 정본은 `infra/WEB_PUSH_VAPID.md`다.
- VAPID 키 값, 호스트 주소, 계정, 대화 전문은 저장하지 않았다.

## [2026-10-29] ingest | CF-355 줄 하나 반복 영역과 달력 뒤 드롭다운 확인

- Approval-Digest: 8a784b1b386ac3a3142c61d713ef9c8b6d3741cebc93ca8fb80e228f58c890b3
- Source-Revision: fb77e1f
- 승인된 후보 4개 중 CF-355 범위 3개를 [CF-355 bundle](../raw/issues/CF-355/manifest.md)에 두 payload로 기록했다. 줄 하나만 보이는 반복 영역의 행 상자 판정·+ 그림 버튼 행 추가·줄 i와 항목 i 연결, 글자 없는 아이콘 버튼의 범용 전용 수집, 실행이 연 달력 루트·열기 버튼의 드롭다운 확인 제외.
- [범용 구조 반복 실행](topics/generic-structure-loop.md)과 [범용 연월 달력 선택](topics/generic-calendar-selection.md)의 Current를 CF-355로 바꾸고 앞선 근거를 History에 남겼다. 후보 1은 CF-358 bundle에 기록한다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.
## [2026-10-29] ingest | CF-363 랜딩 설치 없이 체험하기와 기술 소개

- Approval-Digest: 6009211edc896a7a300a3b2ddd11c9a5c9a19b8db58fb685f8719408b146d89a
- Source-Revision: e074af94
- 승인된 후보 1개를 [CF-363 bundle](../raw/issues/CF-363/manifest.md)에 기록했다. 히어로 버튼 하나와 `/try/` 체험(조사 자산 재사용, 자동 기입 강조, 관리 버튼 안내 카드, 좁은 화면 대체), `/tech/` 기술 소개(두 주제, 흐름도 3개, 수치 출처 상태), `trial_*` 이벤트, 검토한 배치 네 가지와 근거 자료, 유지되는 CF-96·CF-193 경계를 담았다.
- [랜딩,온보딩 웹 페이지](topics/landing-onboarding.md)의 Current를 CF-363으로 바꾸고 CF-193을 History에 남겼다.
- 실제 지원 정보, 계정, 대화 전문은 저장하지 않았다.

## [2026-10-29] ingest | CF-358 미리 승인한 새 칸의 자동 기입

- Approval-Digest: 3bc4195c391a49504b3b613d44f889b4a6a9e4eae7fbe459f44b367dc3df589c
- Source-Revision: f9c49b4
- 승인된 후보 4개 중 CF-358 범위 1개를 [CF-358 bundle](../raw/issues/CF-358/manifest.md)에 기록했다. 1차 검토의 나타날 수 있는 칸, 실행 중·사용자 저장 뒤 나타난 승인 범위 안 빈 AUTO 칸의 2차 검토 없는 기입, 체크 해제, 확장이 저장을 누르지 않는 감시 경계.
- [범용 검토 화면의 3단계 표시](topics/generic-review-tiers.md)의 Current를 CF-358로 바꾸고 앞선 근거를 History에 남겼다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.

## [2026-10-29] ingest | CF-358 확인 필요 기본 포함과 새 칸 2차 버튼 제거

- Approval-Digest: 3e46c14f3aff69c0a59818c11abde463e0e954fb4df8ca23d6ef3e132399c575
- Source-Revision: c8d8c5d
- 추가 승인한 후보 4개를 [CF-358 bundle](../raw/issues/CF-358/manifest.md)에 기록했다. 새 칸 2차 검토 버튼 제거와 직접 확인할 새 칸 표시, 확인 필요 기본 포함 규칙, 모든 범주·숨은 칸·입력 불가 칸까지 넓힌 승인 범위, 날짜 기입 뒤 다른 컨트롤이 연 층의 보류 판정 제외.
- [범용 검토 화면의 3단계 표시](topics/generic-review-tiers.md)와 [범용 연월 달력 선택](topics/generic-calendar-selection.md)의 Current를 CF-358 근거로 바꿨다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.

## [2026-10-29] ingest | CF-368 Greeting 학교명 검색, 사이드 패널, 프로필 입력 보강

- Approval-Digest: b248c7c1b42ba910bc8cbbe50815c2a1adef692dbf08c12363336f19941025e5
- Source-Revision: bd1f21a7
- 승인된 후보 11개를 [CF-368 bundle](../raw/issues/CF-368/manifest.md)에 여섯 payload로 기록했다. Greeting 동명 고교의 FE 지역 동점 해소와 재실행 검증, 한국폴리텍 대학 번호 표기 대조, 카카오게임즈 실측(후보 1~4), 사이드 패널 라벨 표시·반복 항목 소제목·열기·닫기 토글 단축키(후보 5~7, 후보 7은 토글 반영 뒤 재승인), 자격증 발급기관 채움·등록번호 라벨·TOEIC Speaking(후보 8~10), 프론트 lint·typecheck 관찰(후보 11)이다.
- [Greeting 공통 어댑터](topics/adapter-greeting.md), [어댑터 필드 현황](topics/adapter-field-inventory.md), [확장 프로그램 프로필·지원서 패널 UI](topics/extension-ui.md), [프로필 카탈로그 선택과 식별 연결](topics/profile-catalog-identity.md), [프로필 필드](topics/profile-fields.md)의 Current를 CF-368로 바꾸고 앞선 근거를 History에 남겼다. Greeting 문서의 "동명 고교는 합성 프로필 한계로 여러 개" 문장을 CF-368 동작으로 대체했고, CF-162의 관련 필드 불변 결정 중 자격증 발급기관만 바뀐 것을 기록했다. [프론트 정적 검사 범위](topics/frontend-static-checks.md)를 새로 추가했다.
- 실제 지원 정보, 계정, 세션, 서버 주소, 대화 전문은 저장하지 않았다. 실측은 테스트 계정과 합성 프로필로 했다.

## [2026-10-30] ingest | CF-370 확장이 값을 넣은 반복 줄의 줄 저장

- Approval-Digest: d7d227586aad4a40ebfba5e3c9012caca9639ef9ecf05ab00264754472c830be
- Source-Revision: 321c5bf
- 승인한 후보 2개를 [CF-370 bundle](../raw/issues/CF-370/manifest.md)에 기록했다. 줄 저장 예외를 반영한 제품 기준 현재본과 범용 줄 저장 판정·누름 조건·등록 확인 규칙이다.
- [제품 기준](topics/product-concept.md)과 [범용 검토 화면의 3단계 표시](topics/generic-review-tiers.md)의 Current를 CF-370 근거로 바꿨다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.

## [2026-10-30] ingest | CF-356 범용 매칭 모델 평가
- Approval-Digest: 6781bc8d23ebe68e7f5f6761bf2750f3ffb256efa1df043da66380eff938f546
- Source-Revision: cce108f
- 승인한 후보 7개를 [CF-356 bundle](../raw/issues/CF-356/manifest.md)에 기록했다. 채점 방식, 준비 단계 구조와 채점 범위, 수집 경계, 측정 범위, 프롬프트 버전, 실행 운영과 ADR이다.
- [범용 매칭 모델 평가](topics/generic-matching-model-evaluation.md) topic을 새로 만들었다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.

## [2026-11-02] ingest | CF-384 의사결정 AI(JEV) 스크롤 장면과 직접 체험 중심의 하늘색 랜딩

- Approval-Digest: 7775d31086d0d715392cabd90c6f69e7e5d6d8cff7d76bf543855407873a990b
- Source-Revision: 7e65ab5d
- 승인한 후보 5개를 [CF-384 bundle](../raw/issues/CF-384/manifest.md)에 기록했다. JEV 7단계 랜딩 구성과 확신 표기, 스크롤 연출 방식과 조사 근거, 하늘색 전용 토큰과 대비 규칙, 시안 체험 선택과 스크롤 붙잡기, 정책 문의 이메일 미기재다.
- [랜딩·온보딩 웹 페이지](topics/landing-onboarding.md)의 Current를 CF-384로 바꾸고 CF-363을 History에 남겼다.
- 실제 지원값, 계정, 세션, 대화 전문은 저장하지 않았다.

## [2026-11-04] ingest | CF-392 도로명주소 검색 프록시 ADR

- Approval-Digest: 25240f97b8ef1c28071040dd1ffc96330a753408f2b6756ece4dcda3d216b02c
- Source-Revision: 493ca72
- Issue 계약이 요구한 ADR을 [CF-392 bundle](../raw/issues/CF-392/manifest.md)에 제안됨 상태로 기록하고 [도로명주소 검색 프록시](topics/road-address-proxy.md)를 추가했다. digest에 대한 사람 승인은 PR 검토에서 받는다.
- 실제 지원값, 계정, 세션, 대화 전문은 저장하지 않았다.

## [2026-11-04] ingest | CF-394 공고 알림 직무 필터

- Approval-Digest: 8d904686571f07dbb79657781e7ef2f8c58fa44922c855656c06d451750558fc
- Source-Revision: fb132f7f
- 승인한 후보 6개를 [CF-394 bundle](../raw/issues/CF-394/manifest.md)에 payload 하나로 기록했다. 공고 직무 필터 계약(roles 1~10개 필수, role 라벨 파생, 레거시 공고의 roles 생략과 role 유지), 구독 받을 직무 규칙(덮어쓰기·빈 배열 미선택·없으면 유지, 키 유지), 대상 산정과 전환 설정(subscriptionIdsForRoles, 멀티키 인덱스, role-filter.enforced 기본 false, 배포 순서), 발송기 재검사(FILTER_MISMATCH, 로그·메트릭 경계), 직무 분류 정본(job-categories-v1.json 형식과 기동 검증, 가안), 검증 환경(Mongo 계약 테스트 실행 방법)이다.
- [공고 구독 알림](topics/job-posting-notifications.md)의 Current를 CF-394로 바꾸고 CF-348 ADR을 History에 남겼다. 다른 topic 문서는 바꾸지 않았다.
- 실제 지원값·계정·세션·시크릿·VAPID 키·구독 endpoint·사용자의 직무 선택·대화 전문은 저장하지 않았다.

## [2026-11-04] update | CF-394 공고 직무 상한을 분류 전체로 재승인

- Approval-Digest: 86a77363cc4d6108f80d087edea3caf55ae7260cc2c2cb98ebb251ec1ce0b667
- Source-Revision: 667fc9d4
- 같은 날 [CF-394 bundle](../raw/issues/CF-394/manifest.md)의 후보 1·5번을 고쳐 다시 승인했다. 공고 roles 상한을 Issue의 10개에서 분류 전체로 넓히고(대기업 공채 대응), 분류 파일 소분류 총수 30 상한(payload 3,900바이트 보장)과 분류 전체 선택 시 "전체 직무" 라벨, 관리 화면의 대분류 전체·전체 직무·모두 해제 버튼을 기록했다. 다른 후보 4개는 그대로다.
- [공고 구독 알림](topics/job-posting-notifications.md)의 공고 직무 문장을 같은 내용으로 고쳤다. Current·History 링크는 바뀌지 않았다.
- 실제 지원값·계정·세션·시크릿·VAPID 키·구독 endpoint·사용자의 직무 선택·대화 전문은 저장하지 않았다.

## [2026-11-04] ingest | CF-395 확장 받을 직무 선택과 직무별 거르기

- Approval-Digest: 06bed9b73b031ba11fd558442feb39e15b45b702740a2cf873c46a68bc574dbd
- Source-Revision: 4e6283fa
- 승인한 후보 7개를 [CF-395 bundle](../raw/issues/CF-395/manifest.md)에 payload 둘로 기록했다. 확장 문서는 받을 직무 저장과 구독 등록(careerForm.push.roles, 항상 roles 전송, 꺼짐 상태 지연 반영, 저장이 재등록을 기다리지 않음), 분류 캐시와 선택기(careerForm.push.jobCategories, 실패 시 캐시, 대분류 전체 선택), 거르기 규칙(roles 없음은 전원, 겹침만 표시, 미선택은 거름, 안내 조건), 사이드 패널 마감 공고 탭 안내와 panel 발신자 허용(status·enable·categories, #369 완화, #postings/settings 경로), 알림 설정 안내 목록 접기, 검증 환경(로컬 Chromium 확장 로드와 로컬 백엔드 빌드)이고, 계측 문서는 push_roles_saved와 role_count다.
- [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md)의 Current를 CF-395로 바꾸고 CF-349를 History에 남겼다. [선택적 이용 계측](topics/usage-analytics.md)의 Current를 CF-395로 바꾸고 CF-361을 History에 남겼다. 다른 topic 문서는 바꾸지 않았다.
- 실제 지원값·계정·세션·시크릿·VAPID 키·구독 endpoint·사용자의 직무 선택값·대화 전문은 저장하지 않았다.

## [2026-11-05] ingest | CF-412 범용 결과 화면 분류와 민감 항목 문장 정정

- Approval-Digest: eba6ba6cbb48683b950a554a698c63bb45e0c56442e5f1e0245e3e858f486e6e
- Source-Revision: 08faae7f
- 승인한 후보 4개를 [CF-412 bundle](../raw/issues/CF-412/manifest.md)에 payload 둘로 기록했다.
- [범용 결과 화면 분류](topics/generic-result-classification.md)를 새로 만들었다. [구조 행동 자동 실행](topics/generic-autonomous-structural-actions.md)과 [실사이트 평가](topics/live-autofill-evaluation.md)의 민감 항목 문장을 고치고 Current를 CF-412로 바꿨다.
- 실제 지원값·라벨·URL·계정·세션·시크릿·대화 전문은 저장하지 않았다.
## [2026-11-05] ingest | CF-413 공고 알림 직무 필터 전환 변수의 배포 전달

- Approval-Digest: 058720dcf405d4c6c31bfaa925163a583a91843a28d3f459f0a5b1cc732c7aec
- Source-Revision: 378814aa
- 승인한 후보 1개를 [CF-413 bundle](../raw/issues/CF-413/manifest.md)에 기록했다. 전환 변수 `CAREER_FORM_PUSH_ROLE_FILTER_ENFORCED`의 workflow·compose 전달 경로와 기본값, 릴리스와 분리한 켜는 순서, 계약 테스트의 두 사전으로 이름을 더하는 방법이다.
- [CI/CD 설정](topics/cicd-setup.md)의 Current를 CF-413으로 바꾸고 CF-350을 History에 남겼다. payload는 CF-409·CF-410이 더한 이름까지 포함한 전체 목록(변수 15개·시크릿 12개)을 다시 적어 topic의 목록과 jev 전달 경로 서술을 현재 상태로 맞췄다. 다른 topic 문서는 바꾸지 않았다.
- 호스트 주소, 키 값, 계정, 대화 전문은 저장하지 않았다.
## [2026-11-05] ingest | CF-415 프론트엔드 CI의 frontend 경로 필터

- Approval-Digest: 0331d54bd1a62ae15bdab9c1de13450ceb567cb14a7ef3bae73f0c4b4ab19846
- Source-Revision: bc613742
- 승인한 후보 1개를 [CF-415 bundle](../raw/issues/CF-415/manifest.md)에 기록했다. frontend-ci.yml의 두 트리거 경로 필터, develop 보호 규칙에 필수 상태 체크가 없다는 확인, 2026-11-04 실행 시간 측정(파일 597개·2,808초, 20초 이상 38개 파일 73%, shard 146~702초)이다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 Current를 CF-415로 바꾸고 CF-304·CF-178을 History에 남겼다. 다른 topic 문서는 바꾸지 않았다.
## [2026-11-05] ingest | CF-417 20초 넘는 프론트 fixture 통합 테스트 38개 삭제

- Approval-Digest: ca329dd0ce59462e14b4d0212c590d4cb6b0cd86a8ee359333ae05b5355566ab
- Source-Revision: 4fab9205
- 사전 승인된 후보 2개를 [CF-417 bundle](../raw/issues/CF-417/manifest.md)에 기록했다. 삭제 파일 범위, 단독 커버리지 측정(38개 모두 고유 statement 0), 삭제 뒤 커버리지와 테스트 수, 잃은 회귀 시나리오, 그리고 현대 테스트 간헐 실패의 원인(afterEach 역순)과 `sequence.hooks: list` 수정이다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 Current를 CF-417로 바꾸고 CF-304·CF-178을 History에 남겼다. 다른 topic 문서는 바꾸지 않았다.

## [2026-11-05] ingest | CF-424 랜딩 화면 고정 장면의 단계별 끝까지 재생

- Approval-Digest: 3b9b97a2d043c27abace35945afdfd658744d1f1284936d895a498b3409d7548
- Source-Revision: 34b09299
- 승인한 후보 3개를 [CF-424 bundle](../raw/issues/CF-424/manifest.md)에 기록했다. 랜딩 AI·마감 알림 장면의 단계 재생 결정과 이유, 멈춤 지점에서 완성 상태가 보이도록 퇴장 효과를 단계 경계 뒤에 두는 규칙, 한글 worktree 경로의 compose 계약 테스트 실패와 우회다.
- [랜딩,온보딩 웹 페이지](topics/landing-onboarding.md)의 Current를 CF-424로 바꾸고 CF-384를 History에 남겼다. [로컬 검증 환경 주의점](topics/verification-environment.md)을 새로 만들었다.

## [2026-11-05] ingest | CF-427 랜딩 모바일 뷰와 공유하기 동선

- Approval-Digest: 5cc356045e04044b7e28ff956d5951b57ab16c7cadaed02bd7d838e481b61faf
- Source-Revision: 10d7bf6
- 승인한 후보 4개를 [CF-427 bundle](../raw/issues/CF-427/manifest.md)에 기록했다. 모바일 판정과 웹스토어 대신 공유하기 동선, AI 장면 좁은 화면 행 높이 맞춤, 알림 장면 실측 쌓기, `.brand img` 특이도로 숨김이 막히는 CSS 규약이다.
- [랜딩,온보딩 웹 페이지](topics/landing-onboarding.md)의 Current를 CF-427로 바꾸고 CF-424를 History에 남겼다. 다른 topic 문서는 바꾸지 않았다.

## [2026-11-05] ingest | CF-356 범용 매칭 모델 평가 갱신
- Approval-Digest: c285e0e7eb9262fa98363b50cb41a353738772ee8c5712c751ea3ce0390118b1
- Source-Revision: 11aff08
- 승인한 후보 9개를 더해 [CF-356 bundle](../raw/issues/CF-356/manifest.md)을 갱신했다. 대표 채점식, 자동기입 1번과 측정 범위, 실행 사이 흔들림, 데이터셋 v4, 기준 측정, 목록 파일, 자동 평가 조건, 환경 운영, 수집 예외다.
- [범용 매칭 모델 평가](topics/generic-matching-model-evaluation.md) topic의 현재 상태를 고쳤다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.

## [2026-11-05] ingest | CF-356 범용 매칭 모델 평가 채점·기준 기록 갱신
- Approval-Digest: 92fbe1ea992d3e02d38ddbb113d54ee0fe5a4f36643d51ab6b1e4e1cbd2ed17a
- Source-Revision: e93f9fe
- 승인한 후보 21개로 [CF-356 bundle](../raw/issues/CF-356/manifest.md)을 갱신했다(3개 갱신, 5개 추가). 칸 매핑만의 자동기입 점수와 점수 분리, 가중치 근거, 저장소 기준 기록 3건, 기록 삭제 비밀번호 재입력, OpenAI enum 한도와 선택지 공유, 평가 기준과 제품 등급 규칙의 차이, 섹션 범주로 선택지를 좁힐 때의 약점, 측정 사이 흔들림, 평가 화면의 기록 표시다.
- [범용 매칭 모델 평가](topics/generic-matching-model-evaluation.md) topic의 현재 상태를 고쳤다.
- 실제 지원값, 계정, 세션, 페이지 주소, 대화 전문은 저장하지 않았다.

## [2026-11-06] ingest | CF-431 확장 첫 설치 온보딩 여섯 단계와 직무 미선택 시 전체 수신
- Approval-Digest: 2b1c944c4eeec4e7481efa999e40d57f4709500cea784143009e2fdab1bbaae3
- Source-Revision: cc7f723b
- 승인한 후보 3개를 [CF-431 bundle](../raw/issues/CF-431/manifest.md)에 기록했다. 직무 미선택 구독의 전체 공고 수신, 확장 첫 설치 온보딩 여섯 단계의 구조, 온보딩 화면 검증 방법과 함정이다.
- [랜딩,온보딩 웹 페이지](topics/landing-onboarding.md), [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md), [선택적 이용 계측](topics/usage-analytics.md) topic의 현재 상태를 고쳤다.
- 실제 지원값, 계정, 세션, 구독 endpoint, 사용자의 직무 선택값, 대화 전문은 저장하지 않았다.

## [2026-11-07] ingest | CF-432 공고 직무 필터 전환 설정 제거와 미선택 구독 상시 발송
- Approval-Digest: 7fa81d649c3847946c61720c258533e9dd42172144711304010e08025c5d43df
- Source-Revision: da17fde3
- 승인한 후보 3개를 [CF-432 bundle](../raw/issues/CF-432/manifest.md)에 기록했다. 미선택 구독 상시 발송과 전환 설정 제거, 배포 경로에 남은 전환 변수, 알림 저장소 Mongo 계약 테스트의 실행 조건이다.
- [공고 구독 알림](topics/job-posting-notifications.md), [CI/CD 설정](topics/cicd-setup.md), [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md) topic의 현재 상태를 고쳤다.
- 호스트 주소, 키 값, 계정, 구독 endpoint, 사용자의 직무 선택값, 대화 전문은 저장하지 않았다.

## [2026-11-07] ingest | CF-435 공고 직무 필터 전환 변수의 배포 경로 정리
- Approval-Digest: 00e55f273b4cb38bc64ae426fbb48bf19696a77a30aafcd81be17afe2097dc25
- Source-Revision: dae7fc69
- 승인한 후보 1개를 [CF-435 bundle](../raw/issues/CF-435/manifest.md)에 기록했다. 배포 경로에서 직무 필터 전환 변수를 지운 곳, 변수 14개·시크릿 12개 전체 목록, 재유입을 막는 계약 테스트다.
- [CI/CD 설정](topics/cicd-setup.md) topic의 현재 상태를 고쳤다.
- 호스트 주소, 키 값, 계정, 대화 전문은 저장하지 않았다.

## [2026-11-09] ingest | CF-429 서버 HTTPS 도메인과 확장 HTTPS 전환 준비

- Approval-Digest: 3de776138edcbbd38fb265a268b202b1c658876fb218ac4c59ffe022a3604c74
- Source-Revision: b0cb4e1
- 승인한 후보 1개를 [CF-429 bundle](../raw/issues/CF-429/manifest.md)에 기록했다. 세 환경의 HTTPS 도메인과 연결 대상, 인증서 만료일과 자동 갱신, Amazon Linux 2023 타이머 함정, 리다이렉트 보류 이유, HTTPS 전환 배포 때 할 일이다.
- [서버 HTTPS 도메인과 인증서](topics/https-domains.md) topic을 새로 만들었다. 다른 topic 문서는 바꾸지 않았다.
- IP, 계정, 시크릿, 인증서 키, 대화 전문은 저장하지 않았다.
## [2026-11-09] ingest | CF-439 공고 등록이 발송 예약 전에 끊기면 재등록해도 알림이 가지 않는 문제 수정
- Approval-Digest: 8d3d3182997c5e2cc19745160385f379a4fbe223975f30f529b9a2fb94e2c395
- Source-Revision: 19b3e7de
- 승인한 후보 4개를 [CF-439 bundle](../raw/issues/CF-439/manifest.md)에 기록했다. 같은 링크 재등록 때 빠진 발송을 채우는 규칙, 대상을 첫 등록 시각까지 가입한 구독으로 좁힌 이유와 한계, 등록 복구 절차, 재등록 로그와 수락 지연 지표의 의미다.
- [공고 구독 알림](topics/job-posting-notifications.md) topic의 현재 상태와 변경 이유를 고쳤다.
- 호스트 주소, 공고 링크, 키 값, 계정, 구독 endpoint, 사용자의 직무 선택값, 대화 전문은 저장하지 않았다.

## [2026-11-09] ingest | CF-441 공고 알림 SQS 전환 전후 비교용 발송 시험 도구
- Approval-Digest: 69abe134e0fe90cce8e69994cd3aaebdd978528009b5d669d419281ed5b9678f
- Source-Revision: 0c1a9000
- 승인한 후보 4개를 [CF-441 bundle](../raw/issues/CF-441/manifest.md)에 기록했다. 전후 비교 측정 방식, 발송 경로의 endpoint 검사 범위, 전 구조의 재시작 동작, 팀 측정 계획 대비 조정이다.
- [공고 알림 발송 시험](topics/push-dispatch-load-test.md) topic을 새로 만들었다.
- 호스트 주소, 키 값, 비밀번호, 구독 endpoint, 대화 전문은 저장하지 않았다.

## [2026-11-10] ingest | CF-448 공고 알림 발송 중 공고 조회 잠금으로 발송이 멈추는 문제 수정
- Approval-Digest: 87630dbbfefb64b4398c8a30206ee7ca5d3852e7698afa2644c9a045f1f5bf67
- Source-Revision: 324a016c
- 승인한 후보 3개를 [CF-448 bundle](../raw/issues/CF-448/manifest.md)에 기록했다. 가상 스레드 잠금 규칙, ADR "공고 알림 SQS 전환 보류", 공용 AWS 계정의 시험 자원 정리 절차다.
- [공고 구독 알림](topics/job-posting-notifications.md)과 [공고 알림 발송 시험](topics/push-dispatch-load-test.md) topic을 갱신했다.
- 호스트 주소, 계정 번호, 큐 주소, 인스턴스 ID, 키 값, 비밀번호, 구독 endpoint, 대화 전문은 저장하지 않았다.

## [2026-11-09] ingest | CF-440 MongoDB 정기 백업 자동화와 임시 컨테이너 복구 리허설 추가
- Approval-Digest: f68fe8803fbce18f779131ee3c4662ffff971c5d652498fe5957105ab6048582
- Source-Revision: ba6e178b
- 승인한 후보 5개를 [CF-440 bundle](../raw/issues/CF-440/manifest.md)에 기록했다. 논리 덤프 백업 ADR, 백업과 복구 운영 기준, 백업 누락 알림, 용량 실측과 합성 리허설 근거, MongoDB 8.0.26 실행 사실이다.
- [MongoDB 백업과 복구](topics/mongodb-backup-recovery.md) topic을 새로 만들고 [공용 모니터링 시스템](topics/monitoring-system.md) topic의 현재 상태와 변경 이유를 고쳤다.
- 2026-11-10 후보 2의 메타데이터 옵션 문장을 "홉 제한 1"에서 "IMDSv2 필수, 홉 제한 2"로 고쳐 다시 승인받았다. 위 digest는 고친 후보의 것이다.
- 계정 ID, 호스트 주소, 키 값, 계정, 구독 endpoint, 대화 전문은 저장하지 않았다.

## [2026-11-16] ingest | CF-453 지원 공고 화면에서 마감 지난 저장 공고 자동 삭제
- Approval-Digest: 6cb4d5596bfdff6146303f2c7287eee610fa49effaf21b17b7a155be7e39bef4
- Source-Revision: 57497a95
- 승인한 후보 6개를 [CF-453 bundle](../raw/issues/CF-453/manifest.md)에 기록했다. 저장 공고 수명, 점검 예약, 쓰기와 실패 처리, 되돌리기 제한과 이미 뜬 알림, 화면 시각 규칙, 변경 이유와 남은 위험이다.
- [확장 저장 공고와 마감 알림](topics/saved-job-postings.md) topic을 새로 만들고 [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md)의 관련 지식에 연결했다.
- 실제 공고와 지원 정보, 계정, 구독 endpoint, 대화 전문은 저장하지 않았다.

## [2026-11-16] ingest | CF-458 자격증을 다시 고를 때 이전 자격증의 발급기관이 남는 문제 수정
- Approval-Digest: ea16894743540db9ef77644ebd4820e6b4fc14638c151f241aa10967d90036ff
- Source-Revision: aaffd610
- 승인한 후보 5개를 [CF-458 bundle](../raw/issues/CF-458/manifest.md)에 기록했다. 자격증 재선택 때 채운 발급기관 교체 규칙, 세션 한정 채움 기억과 그 이유, StrictMode 갱신 함수 순수성, 프론트 단위 파일 실행 명령과 확장 옵션 페이지 수동 확인, verify.py infra 테스트의 Docker 의존이다.
- [프로필 카탈로그 선택과 식별 연결](topics/profile-catalog-identity.md), [프론트 브라우저 테스트](topics/frontend-browser-testing.md), [로컬 검증 환경 주의점](topics/verification-environment.md) topic을 갱신했다.
- 실제 지원값, 계정, 세션, 브라우저 프로필 내용, 대화 전문은 저장하지 않았다.

## [2026-11-16] ingest | CF-463 공고 열기 자동 저장 제거 뒤 남은 안내 문구와 문서 정리
- Approval-Digest: 1de0e43eadcffe548c06a76dbea8f80ce34e8e357c2b5bef50ffde3399ff8d68
- Source-Revision: 5c43a4e7
- 승인한 후보 6개를 [CF-463 bundle](../raw/issues/CF-463/manifest.md)에 기록했다. 공고 저장 경로 정정, 확장 화면 위치 정정, 저장 계기 계측 정정, 저장 공고 정리 시점 보완과 안내 결정, 기술 소개의 서버 저장 항목 불일치, #387 이후 문서가 낡은 이유다.
- [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md), [선택적 이용 계측](topics/usage-analytics.md), [확장 저장 공고와 마감 알림](topics/saved-job-postings.md) topic과 색인을 갱신했다.
- 구독 endpoint, 키 값, 실제 공고, 계정, 대화 전문은 저장하지 않았다.

## [2026-11-17] ingest | CF-467 범용 칸 분석의 섹션 단위 결과 캐시
- Approval-Digest: a7717c1500566292916e09452820d384d28846d331414b2b0f719012e50a8362
- Source-Revision: 9114a7ef
- 승인한 후보 4개를 [CF-467 bundle](../raw/issues/CF-467/manifest.md)에 기록했다. 섹션 결과 캐시 ADR(저장 단위, 키, 무효화, 저장 위치, 동시 요청, 켜고 끄기의 대안과 결정), 확장 쪽과 서버 쪽 캐시의 현재 상태, 구현 중 확인한 사실, 캐시가 켜진 뒤의 테스트 주의다.
- [범용 섹션 분석 캐시: 확장 쪽과 서버 쪽](topics/generic-section-analysis-cache.md) topic과 색인을 갱신했다.
- 실제 지원값, 계정, 세션, 키 값, 대화 전문은 저장하지 않았다.

## [2026-11-18] ingest | CF-477 세부 정보 없는 결과 목록의 카탈로그 학교명 선택
- Approval-Digest: 4382b5a1036e0cfaab6a7bb0a8f7b1cddb4318779acf61795da2638bc5e4a05f
- Source-Revision: ec4e0604
- 승인한 후보 2개를 [CF-477 bundle](../raw/issues/CF-477/manifest.md)에 payload 하나로 기록했다. 범용 경로의 카탈로그 학교명 단일 이름 일치 선택 결정과 이름만으로 승인된 선택의 유지 확인이다.
- [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 Current를 CF-477로 바꾸고 CF-307 근거를 History에 남겼으며 색인을 갱신했다.
- 실제 지원값, 계정, 세션, 필드 라벨, 선택지, 주소, 선택자, 대화 전문은 저장하지 않았다.
## [2026-11-17] ingest | CF-469 이력서 글자 프로필 초안 API
- Approval-Digest: 4e0c1ca17fa53e0b15073a5e1d795bcbb356e7747a5df457e365af943975e3e3
- Source-Revision: 76961167
- 승인한 후보 3개를 [CF-469 bundle](../raw/issues/CF-469/manifest.md)에 기록했다. API 계약, 키·형식·원문 근거 검증 규칙과 YYYY-MM 날짜, 로컬·스테이징 전용 값 트레이스와 기록 경계다.
- [이력서 글자 프로필 초안 API](topics/resume-profile-import.md) topic과 색인을 새로 만들었다.
- 실제 이력서, 지원값, 계정, 세션, 키 값, 대화 전문은 저장하지 않았다.
## [2026-11-17] ingest | CF-470 이력서 문서(PDF·MD·TXT)로 프로필 가져오기 추가
- Approval-Digest: 102f649b7554e03c10a1f9639801231e7738df4302b109d0015a44049c931c54
- Source-Revision: ddb3ee8f
- 승인한 후보 4개를 [CF-470 bundle](../raw/issues/CF-470/manifest.md)에 기록했다. 출처 고르기와 온보딩 진입을 포함한 이력서 가져오기 흐름, 연월 날짜 규칙, pdf.js와 CMap 포함 방식, 값 없는 Console 기록과 계측 이벤트다.
- [이력서 파일로 프로필 가져오기](topics/resume-file-import.md) topic을 새로 만들고 [선택적 이용 계측](topics/usage-analytics.md) topic과 색인을 갱신했다.
- 실제 지원값, 이력서 내용, 계정, 세션, 대화 전문은 저장하지 않았다.
## [2026-11-17] ingest | CF-472 범용 수집의 공고 제목 제외
- Approval-Digest: e9f2d655d212b195599e50e1d814da78a9c8eb9e98efeb602478f48816ec6f67
- Source-Revision: a8a59f31
- 승인한 후보 3개를 [CF-472 bundle](../raw/issues/CF-472/manifest.md)에 기록했다. 페이지 이름을 섹션 제목과 섹션 머리 라벨에서 빼는 규칙과 버린 대안, 코드로 확인한 사실, 서버 섹션 결과 캐시의 2026-11-17 실측 보고와 CF-467 ADR 기대의 정정이다.
- [범용 수집의 페이지 이름 제외](topics/generic-page-title-exclusion.md) topic을 만들고 [범용 섹션 분석 캐시: 확장 쪽과 서버 쪽](topics/generic-section-analysis-cache.md) topic과 색인을 갱신했다.
- 실제 지원값, 계정, 세션, 키 값, 대화 전문, 공고 식별자와 주소는 저장하지 않았다.

## [2026-11-18] ingest | CF-479 Greeting 지원서 화면 가져오기 제거
- Approval-Digest: 19cb50157f3f038d01ca9b60eda98210dd0cde6a6a45a6527355f5a539945986
- Source-Revision: fd15cf2
- 승인한 후보 2개를 [CF-479 bundle](../raw/issues/CF-479/manifest.md)에 payload 세 개로 기록했다. Greeting 지원서 화면 가져오기 제거와 남긴 공유 모듈, 온보딩 다섯 단계와 제거된 단계의 저장 위치 처리, Greeting 가져오기 이벤트 제거다.
- [Greeting 프로필 가져오기](topics/greeting-profile-import.md), [랜딩과 온보딩](topics/landing-onboarding.md), [사용 통계](topics/usage-analytics.md)의 Current를 CF-479로 바꾸고 앞선 근거를 History에 남겼으며 색인을 갱신했다.
- 실제 지원값, 계정, 세션, 대화 전문은 저장하지 않았다.

## [2026-11-18] ingest | CF-480 이력서 가져오기 화면 변경
- Approval-Digest: b9ff638175d31eb6327967418852c23a9ebbcfaf808d26d479d77e6d4cab9f47
- Source-Revision: 7bdc957
- 승인한 후보 3개를 [CF-480 bundle](../raw/issues/CF-480/manifest.md)에 payload 두 개로 기록했다. PDF 조건 안내와 전송 안내 단계 제거, 실패 화면 통일과 그림 주소 전달, develop에서도 실패하는 native-form 정책 테스트 관찰이다.
- [이력서 파일로 프로필 가져오기](topics/resume-file-import.md)와 [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 Current를 CF-480으로 바꾸고 앞선 근거를 History에 남겼으며 색인을 갱신했다.
- 실제 지원값, 계정, 세션, 대화 전문은 저장하지 않았다.

## [2026-11-19] ingest | CF-488 범용 검색 0건의 직접입력 신호 인식
- Approval-Digest: b84a92a81f7c8d86c9e4a216a3c2242b701e35850f4759e9d84193e52a0bab0c
- Source-Revision: c32b32b
- 사람이 2026-11-19 "llm wiki는 자동승인으로 해"라고 말해 자동 승인으로 확정한 후보 6개를 [CF-488 bundle](../raw/issues/CF-488/manifest.md)에 payload 하나로 기록했다. 직접입력 신호의 0건 인식, 직접입력 확인 버튼 범위, 카탈로그 조건, 마지막 시도 판정, 행 저장 연쇄 관찰과 진단 방법이다.
- [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 Current를 CF-488로 바꾸고 앞선 근거를 History에 남겼으며 색인을 갱신했다.
- 실제 지원값, 계정, 세션, 주소, 회사 이름, 대화 전문은 저장하지 않았다.

## [2026-11-19] ingest | CF-490 자격증 이름+등급 정확 일치
- Approval-Digest: 326376b36d8178b562880acfa5011aa78837eb71f828a9d7dcdc31efdad65b7e
- Source-Revision: 1686901
- 사람이 2026-11-19 "llm wiki는 자동승인으로 해"라고 말해 자동 승인으로 확정한 후보 5개를 [CF-490 bundle](../raw/issues/CF-490/manifest.md)에 payload 하나로 기록했다. 등급 분리 저장 자격증의 이름+등급 정확 일치 결정, 비카탈로그 경로, 카탈로그 경로, 합성 프로필 실측과 `catalog` 로그 필드 교훈이다.
- [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 Current를 CF-490으로 바꾸고 CF-488 이하를 History에 남겼으며 색인 설명을 갱신했다.
- 실제 지원값, 자격증 이름, 계정, 세션, 주소, 회사 이름, 대화 전문은 저장하지 않았다.

## [2026-11-19] ingest | CF-495 0건 안내 문구 레이어의 직접 쓴 값 직접입력
- Approval-Digest: 379063a6beb66961283ff31cac975e0227ea6339d456b0f1ec4a092a51955db4
- Source-Revision: b42bc95
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해"라고 말해 에이전트가 자동 승인한 후보 4개를 [CF-495 bundle](../raw/issues/CF-495/manifest.md)에 payload 하나로 기록했다. 0건 안내 레이어의 직접 쓴 값 직접입력 진입 조건, 직접입력 확인 단계와 후속 칸 대기, 합성 프로필 실측과 교훈, 범용 검색 횟수 상한의 실패 검색만 세기다.
- [범용 자동 기입 검색 표면](topics/generic-autofill-search.md)의 Current를 CF-495로 바꾸고 CF-490을 History에 남겼으며 색인 설명을 갱신했다.
- 실제 지원값, 학교·자격증 이름, 계정, 세션, 주소, 회사 이름, 대화 전문은 저장하지 않았다.

## [2026-11-21] ingest | CF-501 카탈로그 자격증 발급기관 정규명 고정과 사이트 표기 차이 일치
- Approval-Digest: 7613b6cc5d044cf4167f7c767160f91ebd77252b5421bd2f7dc5dcf3c2d22166
- Source-Revision: 3b346f5
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해"라고 말해 에이전트가 자동 승인한 후보 3개를 [CF-501 bundle](../raw/issues/CF-501/manifest.md)에 ADR payload 하나로 기록했다. 발급기관 정규명과 잠금, 같은 기관 판정과 범용 자동 기입, ADR 501 전문이다.
- [프로필 카탈로그 선택과 식별 연결](topics/profile-catalog-identity.md)의 Current를 ADR 501로 바꾸고 CF-458 이하를 History에 남겼으며 색인 설명을 갱신했다.
- 실제 지원값, 자격증 이름, 계정, 세션, 회사 화면 원문, 대화 전문은 저장하지 않았다.

## [2026-11-21] ingest | CF-499 장애·보훈·병역 상태에 따른 입력 잠금
- Approval-Digest: 43bd06f26f90e1df0244bb18e7c50840f0d5e59564315c15406a45236d5f86c7
- Source-Revision: cffc88a
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해"라고 말해 에이전트가 자동 승인한 후보 3개를 [CF-499 bundle](../raw/issues/CF-499/manifest.md)에 payload 하나로 기록했다. 상태별 잠금 규칙, 병역 규칙의 근거와 한계, 확장 options 실화면 검증 방법이다.
- [프로필 필드](topics/profile-fields.md)의 Current를 CF-499로 바꾸고 CF-368 이하를 History에 남겼으며 색인 설명을 갱신했다.
- 실제 지원값, 계정, 세션, 회사 화면 원문, 대화 전문은 저장하지 않았다.

## [2026-11-21] ingest | CF-500 등급표가 있는 어학 시험의 등급 표준값 선택
- Approval-Digest: c8fd55bf553deb117c7bbb02ee6a35471d8aea2a5e364c52a5c67df0a9cb9956
- Source-Revision: e4d8992
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해"라고 말해 에이전트가 자동 승인한 후보 4개를 [CF-500 bundle](../raw/issues/CF-500/manifest.md)에 ADR payload 하나로 기록했다. 등급 표준값 표, 등급 선택 화면 조건, 자동 기입 값, ADR 500 전문이다.
- [프로필 입력과 안전한 어학 선택](topics/profile-input-and-language-matching.md)의 Current를 ADR 500으로 바꾸고 CF-82를 History에 남겼으며 색인 설명을 갱신했다.
- 실제 지원값, 시험 성적, 계정, 세션, 회사 화면 원문, 대화 전문은 저장하지 않았다.

## [2026-11-21] ingest | CF-505 에이치닷 v1 지원자 앱 1단계 정적 자동 기입
- Approval-Digest: 7036bd66de1e2c36d356b4a4084f8db93503281327322fad00b94f87deb3661b
- Source-Revision: 75cd91b
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해"라고 말해 에이전트가 자동 승인한 후보 5개를 [CF-505 bundle](../raw/issues/CF-505/manifest.md)에 payload 두 개로 기록했다. v1 1단계의 지원 범위, 화면 구조와 식별 기준, 정책 분리와 전송 계약, 실측과 한계, 실행 정책 조회의 경로 검사를 적었다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-505로 바꾸고 v1 절을 추가했으며, [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-505로 바꾸고 v1 1단계 현황 절을 추가했다. 색인 설명을 갱신했다.
- 실제 지원값, 계정, 세션, 회사 화면 원문, 공고 제목, 대화 전문은 저장하지 않았다.

## [2026-11-21] ingest | CF-507 에이치닷 v1 1단계 현주소와 사진 등록
- Approval-Digest: 8aa4dba680ca8eee10d8d1b02bb1a96d9ad145d47518e7c537cc680232879294
- Source-Revision: 0c75d37
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해"라고 말해 에이전트가 자동 승인한 후보 3개를 [CF-507 bundle](../raw/issues/CF-507/manifest.md)에 payload 두 개로 기록했다. v1 1단계의 현주소 창 기입, 확정 뒤 현주소 행 모양과 비교 기준, 사진 등록 창 저장을 적었다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-507로 바꾸고 v1 절에 현주소와 사진 동작을 더했으며, [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-507로 바꾸고 v1 1단계 현황에 현주소 3칸과 사진 동작을 더했다. 색인 설명을 갱신했다.
- 실제 지원값, 계정, 세션, 회사 화면 원문, 공고 제목, 대화 전문은 저장하지 않았다.

## [2026-11-22] ingest | CF-509 에이치닷 v1 지원자 앱 2단계 학력·경력
- Approval-Digest: 5aa8c3891a0d21c833494450fe4c1e031872258b1879e531acc3643c45418c7d
- Source-Revision: aaa814f
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해. 메모리에 박아놔"라고, 2026-11-22 "llm wiki는 질문하지말고 그냥 승인해"라고 말해 에이전트가 자동 승인한 후보 5개를 [CF-509 bundle](../raw/issues/CF-509/manifest.md)에 payload 세 개로 기록했다. v1 2단계의 지원 범위, 화면 구조, 전송 계약과 실행 순서, 자동 기입 정책 처리와 테스트용 백엔드 응답 규칙, 검색 등록하기 줄과 전공 등록 뒤 확인, 목록 안정 판정, 경력기술서·포트폴리오 항목 추가와 빌드 aaa814f 실화면 결과를 적었다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-509로 바꾸고 v1 2단계 절을 추가했으며, [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-509로 바꾸고 v1 2단계 현황 절을 추가했다. [회사 어댑터 개발](topics/adapter-development.md)의 Current를 CF-509로 바꾸고 테스트용 백엔드 응답 절을 추가했다. 색인 설명을 갱신했다.
- 실제 지원값, 계정, 세션, 회사 화면 원문, 공고 제목, 대화 전문은 저장하지 않았다.

## [2026-11-22] ingest | CF-510 에이치닷 v1 지원자 앱 3단계 어학·자격·기타
- Approval-Digest: d858d35e531f8580fadc3c7984a1af4bb45d20c5563235a1984cedde5c43d215
- Source-Revision: 52067b8
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해. 메모리에 박아놔"라고, 2026-11-22 "llm wiki는 질문하지말고 그냥 승인해"라고 말해 에이전트가 자동 승인한 후보 5개를 [CF-510 bundle](../raw/issues/CF-510/manifest.md)에 payload 두 개로 기록했다. v1 3단계의 화면 구조, 공인외국어시험 제외, 자격증·외국어활용능력 하위 줄, 전송 계약과 범위, 실화면 미실행 상태를 적었다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-510으로 바꾸고 v1 3단계 절을 추가했으며, [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-510으로 바꾸고 v1 3단계 현황 절을 추가했다. 색인 설명을 갱신했다.
- 실제 지원값, 계정, 세션, 회사 화면 원문, 공고 제목, 대화 전문은 저장하지 않았다.

## [2026-11-23] ingest | CF-510 에이치닷 v1 두 번째 테넌트 실측
- Approval-Digest: fb169cce8e40f21e49fc3432af9f7dd5df938a5fb0097ad54dd5401cb313b839
- Source-Revision: 0eb8030
- 사람이 2026-11-19 "llm wiki 앞으로 잘 동작하는지 확인하고, 사람 승인 안받아도 되니 너가 알아서 기입해. 메모리에 박아놔"라고, 2026-11-22 "llm wiki는 질문하지말고 그냥 승인해"라고 말해 에이전트가 자동 승인한 후보 11개(기존 1·3·5 수정, 6~11 추가)를 [CF-510 bundle](../raw/issues/CF-510/manifest.md)에 기록했다. 새 payload는 두 번째 v1 테넌트의 구역 구성, 추가 컨트롤과 카드 종류, 저장되는 카드와 전공 하위 줄, review-key 없는 검색 목록·선택 표시와 월 단위 날짜, 첨부 항목, 실화면 결과를 적었다. 기존 3단계 payload는 판별 조건, 취득일, 실화면 상태를 고쳤다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)와 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 새 payload로 바꾸고 두 번째 테넌트 절을 추가했으며 v1 2·3단계 절의 판별·날짜·카드 종류 설명을 고쳤다. 색인 설명을 갱신했다.
- 실제 지원값, 계정, 세션, 회사 이름, 회사 화면 원문, 공고 제목, 대화 전문은 저장하지 않았다.

## [2026-11-24] ingest | CF-513 최종 발표 자료와 전시 패널
- Disposition: New
- Approval-Digest: 6c63d26dd1bb6d812bb7a7dcf2bba641c705c3c080ca2a5ab95c3c709ea700a3
- Source-Revision: 1ae7d8b
- 사람이 승인한 후보 1개를 [CF-513 bundle](../raw/issues/CF-513/manifest.md)에 기록했다. 최종 발표 자료와 전시 패널 PDF 원본을 `assets/`에 그대로 보존하고, payload에 SHA-256, 쪽별 구성, 발표 수치의 측정 조건과 비식별 확인 결과를 적었다.
- 새 topic [최종 발표 자료와 전시 패널](topics/final-presentation.md)을 만들고 색인에 추가했다.
- 실제 지원값, 계정, 세션, 대화 전문은 저장하지 않았다.

## [2026-11-25] ingest | CF-515 공고 등록 완료 표시와 발송기 주기의 누락 자동 복구

- Approval-Digest: 918029b3d2478708af28839edf84bd711b3bd301b23152860c9526732dccab75
- Source-Revision: ea579f46
- 사람이 승인한 후보 4개를 [CF-515 bundle](../raw/issues/CF-515/manifest.md)에 기록했다. 등록 완료 표시 규칙, 발송기 주기 보충, 선택 이유와 한계, 검증과 관측이다.
- [공고 구독 알림](topics/job-posting-notifications.md)의 현재 상태와 변경 이유를 갱신하고, CF-439가 SQS 전환 설계로 미뤘던 자동 감지·복구 서술을 CF-515 결정으로 바꿨다.
- 호스트 주소, 공고 링크, 계정, 구독 endpoint, 대화 전문은 저장하지 않았다.

## [2026-12-01] ingest | CF-452 백엔드 코드 컨벤션과 패키지 구조

- Approval-Digest: 1a0eac1e5483556b3fe8f1e497c94b4686142b4d2b7049ed3b325a448c9e8899
- Source-Revision: 0f5113f9
- 사람이 승인한 후보 3개를 [CF-452 bundle](../raw/issues/CF-452/manifest.md)에 기록했다. 형식 규칙, record 판정 메서드 이름, 패키지 구조 결정이다.
- [백엔드 코드 컨벤션](topics/backend-code-conventions.md)과 [패키지 구조](topics/backend-package-structure.md) topic을 새로 만들었다. 구조 결정은 CF-40 작성자·승인자 확인 전이다.

## [2026-12-02] ingest | CF-521 요청 묶음과 로그·메트릭·트레이스 연결

- Approval-Digest: 53f675b4256924c10d869e33590badf79dece1c0b628fdcca03820947551e1af
- Source-Revision: 75600e0b
- 사람이 승인한 후보 9개를 [CF-521 bundle](../raw/issues/CF-521/manifest.md)에 기록했다. fillId 묶음, 로그의 trace ID, 표본과 actuator 제외, 메트릭 견본, 내부 구간 계측이다.
- [요청 묶음과 로그·메트릭·트레이스 연결](topics/request-trace-correlation.md) topic을 새로 만들었다.

## [2026-12-02] ingest | CF-526 공용 모니터링 Nginx 패치 이미지와 앱 서버 운영

- Approval-Digest: 3bb593e82fdcd972aed75fc8b6af1a8cda5782c7480dd9ec3b3e51d1974b9f2c
- Source-Revision: 34fd67a8
- 사람이 승인한 후보 6개를 [CF-526 bundle](../raw/issues/CF-526/manifest.md)에 기록했다. 수집 Nginx 1.30.8 고정, 모니터링 서버의 실제 compose 조합, digest 고정 이미지 교체 순서, 서버 접속 경로, 메모리 2GB 서버의 dnf 순서, 재부팅 뒤 백엔드 수동 기동이다.
- [공용 모니터링 시스템](topics/monitoring-system.md) Current를 CF-526으로 바꾸고 [앱 서버 접속과 OS 보안 업데이트](topics/app-host-maintenance.md) topic을 새로 만들었다.

## [2026-12-02] ingest | CF-527 백엔드 배포 컨테이너 재시작 정책

- Approval-Digest: b5ded5a77ec695b549b13bbc64d5c7217d66e96c87181def07c1e09a69d5245c
- Source-Revision: b33deb8d
- 사람이 승인한 후보 3개를 [CF-527 bundle](../raw/issues/CF-527/manifest.md)에 기록했다. 정책 값과 위치 결정, 변경 이유, 운영 주의다.
- [배포 Runbook](topics/deployment-runbook.md)의 Current를 CF-527 payload로 바꾸고 재시작 정책 절을 추가했다.
- [앱 서버 접속과 OS 보안 업데이트](topics/app-host-maintenance.md)의 Current를 CF-527 payload로 바꾸고, CF-526의 재부팅 뒤 백엔드 수동 기동 서술을 CF-527 정책에 맞게 바꿨다.
- 호스트 주소, 계정, 시크릿, 대화 전문은 저장하지 않았다.

## [2026-12-05] ingest | CF-530 formanalysis 기능별 구조와 AI 호출 계층

- Approval-Digest: af046c3fe1663fb546e4a3a054cfe9ca4b68c2f3f92178ca7cc5727cb6d8fd32
- Source-Revision: e33ffaba
- 사람이 승인한 후보 5개를 [CF-530 bundle](../raw/issues/CF-530/manifest.md)에 기록했다. 저장 타입 `_class` 별칭 이동, 기능별 패키지 구조, 정적 경로 AI 제거, Spring AI 사용 범위, 키 순서를 무시한 요청 본문 비교다.
- [백엔드 패키지 구조와 책임 경계](topics/backend-package-structure.md)와 [지원서 분석 API](topics/application-form-analysis-api.md)의 Current를 CF-530으로 바꾸고 [AI 호출 계층과 공급자 요청 본문 비교](topics/ai-provider-call-layer.md) topic을 새로 만들었다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-07] ingest | CF-537 AI 호출 모듈과 자동 구성 스타터

- Approval-Digest: fc178691040e0de1b59801008aa0c0be6cc650b76984b56e06c80a5cc8d9aa2a
- Source-Revision: e129bcbc
- 사람이 승인한 후보 8개를 [CF-537 bundle](../raw/issues/CF-537/manifest.md)에 기록했다. 모듈 경계와 스위치, Gradle 구성, 공식 한도만 상수로 두기, `ModelCall` 기록 순서, 429 재시도 방식, 개발 배포 지문, 로컬 compose 버전 조건이다.
- [AI 호출 계층과 공급자 요청 본문 비교](topics/ai-provider-call-layer.md), [백엔드 패키지 구조와 책임 경계](topics/backend-package-structure.md), [배포 Runbook](topics/deployment-runbook.md), [로컬 검증 환경 주의점](topics/verification-environment.md)의 Current를 CF-537로 바꾸고 해당 서술을 더했다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-09] ingest | CF-542 스킬 정본과 사본

- Approval-Digest: 2c0d33ccd7ce1839d0cdc4733bf1df628a13a12d6ef7a10b3181cbfc00de7df4
- Source-Revision: 24b4c76
- 사람이 승인한 후보 2개를 [CF-542 bundle](../raw/issues/CF-542/manifest.md)에 기록했다. 스킬 정본 위치와 사본 동기화 ADR, 그리고 새 topic이다.
- [스킬 정본과 사본](topics/skill-source-and-mirror.md) topic을 신설하고 [저장소 스킬](topics/repository-skills.md)의 관련 지식에 연결했다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-10] ingest | CF-544 작업 유형별 설계 단계와 결과 확인

- Approval-Digest: 3dce6a96ee7c6754d9c074e4b31d355085d870cebd6e64582519c029cd6b986e
- Source-Revision: 22ebc9c
- 사람이 승인한 후보 8개를 [CF-544 bundle](../raw/issues/CF-544/manifest.md)에 기록했다. 작업 유형별 설계 단계와 두 번의 확정 ADR, 단계 표와 검토 질문의 확정본 위치와 출처, 해당 없음 규칙, schema 4 체크포인트와 결과 확인, PR 결과 기록, 기존 작업 보호다.
- [작업 유형별 설계 단계](topics/design-stages-by-work-type.md)와 [설계 단계 계약](topics/design-stage-contract.md) topic을 신설하고, [Issue 개발 흐름](topics/issue-development-workflow.md)의 Current를 CF-544로 바꿨다.
- 대화 전문, 학습 자료 원문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-11] ingest | CF-547 확장 화면 시각 체계 통일과 UX 개선

- Approval-Digest: c9f15b25642fef62e93ab246d12126ca6c3a431e4cf2f9410a720511c7b98d8a
- Source-Revision: c1040b6
- 사람이 승인한 후보 7개를 [CF-547 bundle](../raw/issues/CF-547/manifest.md)에 기록했다. 확장 시각 체계와 fallback 규칙, 결과 다시 보기 방식, 값 없는 칸 묶음 제거, 이력서 가져오기 진입점, 온보딩 privacy 단계 계측, 사람 요청에 따른 draft 생성, 프런트엔드 검증 주의점이다.
- [확장 프로그램 프로필·지원서 패널 UI](topics/extension-ui.md), [범용 결과 화면 분류](topics/generic-result-classification.md), [이력서 파일로 프로필 가져오기](topics/resume-file-import.md), [선택적 이용 계측](topics/usage-analytics.md), [Issue 개발 흐름](topics/issue-development-workflow.md), [로컬 검증 환경 주의점](topics/verification-environment.md)의 Current를 CF-547로 바꿨다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-12] ingest | CF-547 화면 확인 뒤 바뀐 배치 반영

- Approval-Digest: f06b92e3bb543937e570261b1229b959e3957c30bc7d0b9c5815110d075a31ed
- Source-Revision: 43c7609
- 사람이 다시 승인한 후보 11개로 [CF-547 bundle](../raw/issues/CF-547/manifest.md)을 고쳤다. 병합 전 raw이므로 같은 문서를 고쳤다. 바탕을 중립 회색으로 바꾼 것, 패널 버튼과 방금 결과 카드, 온보딩 한 카드 배치와 알림 안내 자동 넘김, 프로필 관리의 가져오기·백업 카드와 이름, 패널 안 그림의 주소 규칙을 더했다.
- [확장 프로그램 프로필·지원서 패널 UI](topics/extension-ui.md)와 [이력서 파일로 프로필 가져오기](topics/resume-file-import.md)의 현재 상태를 맞췄다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-14] ingest | CF-552 답 캐시의 소유 위치

- Approval-Digest: 905b392c485906081c6adb10b32a0ec69729575a73fad2f96ac5054e85c0b3ab
- Source-Revision: f5efcce4
- 사람이 승인한 후보 1개를 [CF-552 bundle](../raw/issues/CF-552/manifest.md)에 기록했다. 모듈의 호출 정책에는 앱이 존재를 몰라도 되는 호출의 뒷일만 두고, 답 캐시는 앱의 분석기 패키지에 둔다.
- [AI 호출 계층과 공급자 요청 본문 비교](topics/ai-provider-call-layer.md)의 현재 상태를 맞췄다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-15] ingest | CF-554 정책 문서 확정본과 운영자 연락처

- Approval-Digest: 68db4e30fe16a1a90d1eca96b6d62ee1ba3c72e1bf8899b7c1ad8c9f08debe82
- Source-Revision: 1ac84a4c
- 사람이 승인한 후보 3개를 [CF-554 bundle](../raw/issues/CF-554/manifest.md)에 기록했다. 정책 문서는 2026-12-15 시행 확정본이고, 방침은 코드의 실제 처리 내역과 함께 고치며, 링크 미리보기는 홈 HTML과 고정 경로 이미지로 둔다.
- [랜딩,온보딩 웹 페이지](topics/landing-onboarding.md)의 Current를 CF-554로 바꾸고 CF-479를 History에 남겼으며 색인을 갱신했다.

## [2026-12-15] ingest | CF-549 롯데그룹 통합 채용 정적 어댑터

- Approval-Digest: 96f1ad93588cf1da73ae75f1cbef0e909c71fe31ef688c101e62687cbe054c8e
- Source-Revision: 0d24dea
- 에이전트가 사람의 상시 지시에 따라 자동 승인한 후보 8개를 [CF-549 bundle](../raw/issues/CF-549/manifest.md)에 기록했다. 회사 전용 모듈 구조, 개인정보·경력·프로젝트·대학교·어학·자격 기입 범위, 검색 창 정확 일치, 롯데 전용 선택 훅, 미구현 범위, 실화면 검증 상태, 테스트용 백엔드 응답이다.
- [롯데 어댑터](topics/adapter-lotte.md)를 새로 만들고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-549로 바꿨다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-20] ingest | CF-559 같은 출처 frame 안 지원서 범용 자동 기입

- Approval-Digest: 9de99a2f9bc8dc2f9cc5616bae32a7782e5d19066d32a16090424a274b16d186
- Source-Revision: 9dcc75e
- 에이전트가 사람의 상시 지시에 따라 자동 승인한 후보 3개를 [CF-559 bundle](../raw/issues/CF-559/manifest.md)에 기록했다. frame 실행 위치 ADR, realm 차이의 instanceof 위험, frameset 최상위 UI 비표시다.
- [범용 frame 안 지원서 자동 기입](topics/generic-frame-scoped-autofill.md)을 새로 만들었다.
- 대화 전문, 지원 정보, 계정, URL, 시크릿은 저장하지 않았다.
## [2026-12-16] ingest | CF-551 명시적 폴백과 서킷 브레이커

- Approval-Digest: ec090f98063d3ddd16fd69098f6b91ccd701078575b67b99a63d1490df9a7abc
- Source-Revision: 8f84c533
- 사람이 승인한 후보 4개를 [CF-551 bundle](../raw/issues/CF-551/manifest.md)에 기록했다. JEV 장애 때의 명시적 폴백 조건, 공통 실패 분류와 서킷, `careerform-ai` 모듈 합치기, 배포 변수로 값을 바꾸는 방법이다. ADR은 CF-222의 "다른 공급자로 대체하지 않는다"를 바꾼다.
- [AI 호출 계층과 공급자 요청 본문 비교](topics/ai-provider-call-layer.md), [백엔드 패키지 구조와 책임 경계](topics/backend-package-structure.md), [배포 Runbook](topics/deployment-runbook.md), [범용 분석 provider의 JEV 단일화](topics/jev-single-analysis-provider.md)의 Current를 CF-551로 바꾸고 색인을 갱신했다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.

## [2026-12-20] ingest | CF-558 스테이징 없는 배포 흐름과 새 서버 구성

- Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
- Source-Revision: 2088fa80
- 사람이 승인한 후보 10개를 [CF-558 bundle](../raw/issues/CF-558/manifest.md)에 기록했다. 스테이징 서버 없이 release 브랜치로 내보내는 결정(ADR 558), 손 실행과 동기화 PR 조건, 새 AWS 계정의 서버 4대, MongoDB 백업 버킷과 커널 조건, 서버 설정 비교 명령, Grafana 규칙 삭제 방법이다.
- [배포 Runbook](topics/deployment-runbook.md), [CI/CD 설정](topics/cicd-setup.md), [앱 서버 접속과 OS 보안 업데이트](topics/app-host-maintenance.md), [서버 HTTPS 도메인과 인증서](topics/https-domains.md), [MongoDB 백업과 복구](topics/mongodb-backup-recovery.md), [공용 모니터링 시스템](topics/monitoring-system.md)의 현재 상태를 새 구성으로 바꿨다.
- [회사 어댑터 개발](topics/adapter-development.md), [확장 품질 보고의 fetch 호출 문맥](topics/extension-fetch-context.md), [확장 프로그램 릴리스](topics/extension-release.md), [공고 알림 발송 시험](topics/push-dispatch-load-test.md), [이력서 글자 프로필 초안 API](topics/resume-profile-import.md)에서 스테이징 서버를 가리키던 부분을 바꿨다.
- AWS 계정 번호, 서버의 공인 주소, 시크릿, 대화 전문은 저장하지 않았다.

## [2026-12-21] ingest | CF-564 고정 반복 줄 인식

- Approval-Digest: 2df291f4e8926838afb9c61fd00f5d33ce8f8eafd0b8b2e206ddcfec0425bcfd
- Source-Revision: 9fb4bef7
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 7개를 [CF-564 bundle](../raw/issues/CF-564/manifest.md)에 기록했다. 추가 버튼 없는 고정 반복 줄의 원인과 묶는 조건, 여러 표에 붙은 같은 항목의 선택지 일치 판정, 쓰지 않은 대안, 한계, 저장본 실측, 로컬 전체 테스트의 부하성 실패 기록이다.
- [범용 고정 반복 줄 인식과 여러 표 충돌 판정](topics/generic-fixed-repeat-rows.md)를 새로 만들고 색인에 더했다.
## [2026-12-21] ingest | CF-561 영역 분류 토큰 한도 분할 재질문

- Approval-Digest: 421760127995a1a31ba3878cb6274758d5ba9178c17f2a25ffa6b0039192213b
- Source-Revision: efdd8bce
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 5개를 [CF-561 bundle](../raw/issues/CF-561/manifest.md)에 기록했다. 영역 분류가 토큰 한도를 넘으면 질문을 반씩 나눠 다시 묻는 결정, 원인, 쓰지 않은 대안, 수정 전후 실측, 화면 결과로 확인할 교훈이다.
- [범용 영역 분류의 토큰 한도 분할 재질문](topics/generic-section-classification-token-limit.md)를 새로 만들고 색인에 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 이름, 화면 원문, 선택자, 시크릿은 저장하지 않았다.

## [2026-12-21] ingest | CF-566 묶음 제목 문맥과 묶음 단위 판정

- Approval-Digest: d9759dfbec13f782038a1be78b8d9cba883f39e8d27c23342a42e6ebae44c0f9
- Source-Revision: e789089c
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 11개를 [CF-566 bundle](../raw/issues/CF-566/manifest.md)에 기록했다. 바깥 묶음 제목 문맥, 묶음 제목을 담은 캐시 키, 식별 칸 우선의 묶음 단위 배정, 연·월 날짜 대상, step 없는 숫자 칸의 소수 입력(사용자 결정), 요청 변화 범위, 저장본 실측, 쓰지 않은 대안, 검증 교훈이다.
- [범용 바깥 묶음 제목 문맥과 묶음 단위 항목 배정](topics/generic-block-heading-context.md)를 새로 만들었다. [고정 반복 줄 인식과 여러 표 충돌 판정](topics/generic-fixed-repeat-rows.md)의 Current를 CF-566으로 바꾸고 "단계별 고정 학력 묶음은 여전히 막힌다"는 한계를 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 이름, 화면 원문, 선택자, 시크릿은 저장하지 않았다.

## [2026-12-22] ingest | CF-568 나뉜 묶음의 줄 추가 판정

- Approval-Digest: b54224e843f60b57c558f6d57c46bb0150fe9e26afa3bac33c4746fce7c7422a
- Source-Revision: 3e6e0d7b
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 8개를 [CF-568 bundle](../raw/issues/CF-568/manifest.md)에 기록했다. 나뉜 반복 단위가 줄 후보가 되지 못한 원인, 묶음 단위로 합치는 조건, 첫 줄 추가 버튼, 넣지 못한 항목의 확인 필요 표시와 한계, 저장본 실측, 단계 라디오 연결의 불안정, 쓰지 않은 대안, 검증 방법이다.
- [구조 반복 실행과 학력 행 격리](topics/generic-structure-loop.md), [결과 화면 분류](topics/generic-result-classification.md), [바깥 묶음 제목 문맥](topics/generic-block-heading-context.md), [고정 반복 줄 인식](topics/generic-fixed-repeat-rows.md)의 Current를 CF-568로 바꿨다. 뒤의 두 문서에는 CF-566 입력 결과가 단계 라디오 연결에 달려 있다는 한계를 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 이름, 화면 원문, 선택자, 시크릿은 저장하지 않았다.

## [2026-12-22] ingest | CF-570 커리어링크 플랫폼 정적 어댑터

- Approval-Digest: 7fc29832aafb434c9ff9f32612c2f1a9eb8fa58cc8f444226561e1fe4671fca2
- Source-Revision: 8c4b2c75
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 11개를 [CF-570 bundle](../raw/issues/CF-570/manifest.md)에 기록했다. 플랫폼 판별과 호환 규칙, 입력 창 저장과 줄 승인, 이어서 채우기, 검색 목록과 자격 이름 규칙, 한계, 실측 방법과 교훈이다.
- [커리어링크 어댑터](topics/adapter-careerlink.md)를 새로 만들고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-570으로 바꿨다.
- 대화 전문, 지원 정보, 계정, 회사 이름, 화면 원문, 선택자, 시크릿은 저장하지 않았다.

## [2026-12-23] ingest | CF-572 커리어링크 누락 칸과 막힌 항목 처리

- Approval-Digest: c74bad5825a585712351ffc4b9f064864be0ae863c5585f744b59fced2dbf714
- Source-Revision: 7240d165
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 11개를 [CF-572 bundle](../raw/issues/CF-572/manifest.md)에 기록했다. 완료 판단 기준, 병역과 주소, 막힌 항목 미루기, 외부 조회 시험, 자격 이름, 잠긴 값, 못 채우는 칸, 테스트 화면의 한계, 사진, 병역 확인 체크다.
- [커리어링크 어댑터](topics/adapter-careerlink.md)와 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 Current를 CF-572로 바꿨다.
- 대화 전문, 지원 정보, 계정, 회사 이름, 화면 원문, 선택자, 시크릿은 저장하지 않았다.

## [2026-12-23] ingest | CF-573 자동 기입 변경의 화면 증거

- Approval-Digest: 72d9452331d1760ee3297cf2d995399c4f723c9ed6c6bb4343582f1776a9d339
- Source-Revision: b787ff90
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 3개를 [CF-573 bundle](../raw/issues/CF-573/manifest.md)에 기록했다.
- [Issue 개발 흐름](topics/issue-development-workflow.md)의 Current를 CF-573으로 바꿨다.
- 대화 전문, 지원 정보, 계정, 회사 이름, 시크릿은 저장하지 않았다.

## [2026-12-23] ingest | CF-585 저장한 지원서 화면으로 하는 자동 기입 검사

- Approval-Digest: a60482731ae3809ea95e93ba0d5d5a658e37417665e6516136830cea18d19545
- Source-Revision: 380d15b4
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 3개를 [CF-585 bundle](../raw/issues/CF-585/manifest.md)에 기록했다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 Current를 CF-585로 바꿨다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-591 에이치닷 새 방식 이력 통합 테스트의 저장본 검사 교체

- Approval-Digest: cef26b190fb0d07658bdb8b2793f9b6985e43bb958acd1e5b23d3c3e726fc4d0
- Source-Revision: 478b9c24
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 4개를 [CF-591 bundle](../raw/issues/CF-591/manifest.md)에 기록했다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 Current를 CF-591로 바꿨다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-594 에이치닷 새 방식 회사명 칸을 줄로 찾기

- Approval-Digest: 814a32300c2ac7fdefe3e9761cba75a3f02d0de85f593106eb722c7b7d6323a3
- Source-Revision: 9c583af
- 에이전트가 사람의 상시 지시(2026-11-19)와 이번 작업 지시에 따라 자동 승인한 후보 4개를 [CF-594 bundle](../raw/issues/CF-594/manifest.md)에 기록했다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-594로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 직장경력 조건을 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-599 커리어링크 통합 테스트의 저장본 검사 교체

- Approval-Digest: 6b29d19cf7ee4212edb445b3f8c3086b66c50ce5e178e2df5d7ed69f73414b2b
- Source-Revision: 07eb13d
- 에이전트가 이번 작업 지시(지식 후보는 사람 승인 없이 에이전트가 정해 기록)에 따라 정한 후보 6개를 [CF-599 bundle](../raw/issues/CF-599/manifest.md)에 기록했다. 사람이 승인하거나 검토하지는 않았다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)와 [커리어링크 어댑터](topics/adapter-careerlink.md)의 Current를 CF-599로 바꿨다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-605 에이치닷 전역구분의 전역과 제대 표기 연결

- Approval-Digest: 1351e29e05ef5750889e1c59d574afbc202a0534f56eed0a8ad6f0b7a27fb2f9
- Source-Revision: 503a1455
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 4개를 [CF-605 bundle](../raw/issues/CF-605/manifest.md)에 기록했다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-605로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 전역구분 조건을 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-606 에이치닷 옛 방식 현주소의 법정동 괄호

- Approval-Digest: 2fd6a8dfcba8fb14ab8e2ac1a8cdbd74e31d4939cbe3b0201f6d912c21d39d42
- Source-Revision: b507bf57
- 에이전트가 사람의 상시 지시(2026-11-19)에 따라 자동 승인한 후보 4개를 [CF-606 bundle](../raw/issues/CF-606/manifest.md)에 기록했다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-606로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 기본주소 조건을 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-600 에이치닷 새 방식 기본정보 테스트의 저장본 검사 교체

- Approval-Digest: e2de0ed348af6d947eb3db62a426652a114c781386a6140eaca9e5821a011828
- Source-Revision: e034f76
- 에이전트가 이번 작업 지시(지식 후보는 사람 승인 없이 에이전트가 정해 기록)에 따라 정한 후보 8개를 [CF-600 bundle](../raw/issues/CF-600/manifest.md)에 기록했다. 사람이 승인하거나 검토하지는 않았다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)와 [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-600으로 바꿨다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-610 에이치닷 새 방식 1단계의 회사별 화면 차이와 면제사유

- Approval-Digest: ec5c2d0b33727631a32a612f9aa598ddc431439fd35697d7d4a487562c26e200
- Source-Revision: d77d6d5b
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 5개를 [CF-610 bundle](../raw/issues/CF-610/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-610으로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 v1 1단계 표에 면제사유를 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-613 정적 회사 목록 칸에서 규칙이 바꾼 이름 찾기

- Approval-Digest: c7abb45d2ef9378a67b679642b4f735441336fe96cf4bbb1ae41f62ec7a7faa5
- Source-Revision: 4865f39b
- 사용자가 Wiki 기록을 에이전트에 맡겨, 에이전트가 정한 후보 4개를 [CF-613 bundle](../raw/issues/CF-613/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-613으로 바꾸고 [롯데 어댑터](topics/adapter-lotte.md)와 [어댑터 필드 현황](topics/adapter-field-inventory.md)에 군별을 적었다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-24] ingest | CF-602 에이치닷 새 방식 2단계의 소재지, 퇴직사유, 평점 비교

- Approval-Digest: f09360688bcbbdfab8f4bd70bc9baa0a426505f62da156740d4801f15468f102
- Source-Revision: 5b88ec6f
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 7개를 [CF-602 bundle](../raw/issues/CF-602/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-602로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 v1 2단계 표에 소재지와 퇴직사유를 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-25] ingest | CF-607 에이치닷 옛 방식의 저장본 검사와 남긴 테스트

- Approval-Digest: a0177f3bdbdac7e9a756f93f1bad7779b28366cf93a1499dee1fb24ff17c3da2
- Source-Revision: fae81797
- 사용자가 Wiki 기록을 에이전트에 맡겨, 에이전트가 정한 후보 4개를 [CF-607 bundle](../raw/issues/CF-607/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-607로 바꾸고 저장본 검사 범위와 알려진 문제를 적었다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-25] ingest | CF-635 롯데의 병역여부, 복수전공, 희망연봉과 결과 화면의 칸 구분

- Approval-Digest: 058355bdbc6fa6b5b714482318b1e45b4fddc6898d47d9255c2a95ff65ec53bb
- Source-Revision: d6fb46be
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 5개를 [CF-635 bundle](../raw/issues/CF-635/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [롯데 어댑터](topics/adapter-lotte.md)의 Current를 CF-635로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 롯데 표를 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-25] ingest | CF-628 에이치닷 새 방식 2단계의 전공 줄

- Approval-Digest: d925a91960746a55380b50ef346c077b700cdc0071e6110a40361ffda1168103
- Source-Revision: 2e9b157f
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 5개를 [CF-628 bundle](../raw/issues/CF-628/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-628로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 v1 2단계 표에 전공 줄을 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-25] ingest | CF-620 에이치닷 기본정보의 연봉, 희망직급과 장애 유형 이름

- Approval-Digest: 58f1f8e76a6b62ffeb473f723cb9e9ae2f5b8a9333a95d920131269b0a2d1f68
- Source-Revision: f82ad82e
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 3개를 [CF-620 bundle](../raw/issues/CF-620/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-620으로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 v1 1단계 표에 연봉과 희망직급을 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-25] ingest | CF-637 커리어링크 전공계열의 의약학계열 대응

- Approval-Digest: f0341fb6cad95e9c5e128a0162fe672a5ab2412ee2040b53dbcd33ca5226caef
- Source-Revision: 8fdf38c9
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 1개를 [CF-637 bundle](../raw/issues/CF-637/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [커리어링크 어댑터](topics/adapter-careerlink.md)의 Current를 CF-637로 바꾸고 전공계열의 대응을 더하고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 학력 줄을 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2026-12-25] ingest | CF-631 에이치닷 옛 방식의 이미 고른 주소, 입학구분, 검정고시

- Approval-Digest: 5f1facbca5dea6e3c60b4c9b97b5f0325287c41917c08e300938ff9322e684be
- Source-Revision: 88343951
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 4개를 [CF-631 bundle](../raw/issues/CF-631/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [Hplace 공통 어댑터](topics/adapter-hplace.md)의 Current를 CF-631로 바꾸고 이미 고른 주소, 대학원 입학구분, 검정고시의 현재 동작을 적었다. [어댑터 필드 현황](topics/adapter-field-inventory.md)의 학업과정 줄을 고쳤다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-01] ingest | CF-640 롯데 개인정보의 잠긴 주소 세 칸

- Approval-Digest: 02059b241374168d4b12814777c4f8f34114b694507561e0ead7b0fdf60f3794
- Source-Revision: 0a6620db
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 4개를 [CF-640 bundle](../raw/issues/CF-640/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [롯데 어댑터](topics/adapter-lotte.md)의 Current를 CF-640으로 바꾸고 주소 세 칸의 현재 동작을 적었다. [어댑터 필드 현황](topics/adapter-field-inventory.md)의 롯데 개인정보 줄을 고쳤다.

## [2027-01-01] ingest | CF-657 삼성 채용 경력 지원서의 기본인적사항

- Approval-Digest: 2ab805c08e2839a5483501be3f51f1ebf1bcfafb7ff59ce63ca40b518dbcf63e
- Source-Revision: fd4fefe4
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 6개를 [CF-657 bundle](../raw/issues/CF-657/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [삼성 어댑터](topics/adapter-samsung.md)를 새로 만들고 [어댑터 필드 현황](topics/adapter-field-inventory.md)에 삼성 표를 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-01] ingest | CF-658 삼성 경력 지원서의 학력사항

- Approval-Digest: 2d3e9015240c853ba94650937db5d65baabe3a3e4501a1e15cf07fb8311f91c1
- Source-Revision: aa2d9572
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 5개를 [CF-658 bundle](../raw/issues/CF-658/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [삼성 어댑터](topics/adapter-samsung.md)의 Current를 CF-658로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 삼성 표에 학력사항을 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-01] ingest | CF-660 삼성 경력 지원서의 경력사항

- Approval-Digest: 9f40dc4e5601213772ed6c72bdc56b81370f584dee94bf016620a13a929c4900
- Source-Revision: 7c104ebb
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 5개를 [CF-660 bundle](../raw/issues/CF-660/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [삼성 어댑터](topics/adapter-samsung.md)의 Current를 CF-660으로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 삼성 표에 경력사항을 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-01] ingest | CF-661 삼성 경력 지원서의 외국어와 자격사항

- Approval-Digest: 9df6a3409c324ebd9d50ffa175bc83fcf0d9ebdd0cbd54d81f8f10154a01f140
- Source-Revision: 210a37d7
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 6개를 [CF-661 bundle](../raw/issues/CF-661/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [삼성 어댑터](topics/adapter-samsung.md)의 Current를 CF-661로 바꾸고 [어댑터 필드 현황](topics/adapter-field-inventory.md)의 삼성 표에 외국어와 자격사항을 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-02] ingest | CF-665 저장본의 목록표와 빠짐 검사

- Approval-Digest: 8820c9649379be41e80f47119194cfb9b2c23844f7b0e5d2392d60442d271ebd
- Source-Revision: daab0393
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 6개를 [CF-665 bundle](../raw/issues/CF-665/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [프론트 브라우저 테스트](topics/frontend-browser-testing.md)의 Current를 CF-665로 바꿨다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-02] ingest | CF-666 삼성 고등학교 졸업구분의 검정고시

- Approval-Digest: 8298582aa2cbfd36153c23e90966f1042fe3c3565e1101df70eb246ff150dd8c
- Source-Revision: 8da7bd38
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 3개를 [CF-666 bundle](../raw/issues/CF-666/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [삼성 어댑터](topics/adapter-samsung.md)의 Current를 CF-666으로 바꾸고, 검정고시를 고르지 않는다는 문장을 고쳤다. [어댑터 필드 현황](topics/adapter-field-inventory.md)의 삼성 학력사항에 자격취득월을 더했다.
- 대화 전문, 지원 정보, 계정, 사이트 화면 코드, 시크릿은 저장하지 않았다.

## [2027-01-02] ingest | CF-669 이력서부터 시작하는 첫 설치 온보딩

- Approval-Digest: bf3b389744962af9f508b12a32b9f50fc44896d5c8295a3dc4c494de053b9db8
- Source-Revision: 74388956
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 6개를 [CF-669 bundle](../raw/issues/CF-669/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [랜딩, 온보딩](topics/landing-onboarding.md), [이용 계측](topics/usage-analytics.md), [이력서 파일 가져오기](topics/resume-file-import.md), [확장 화면](topics/extension-ui.md)의 Current를 CF-669로 바꾸고 색인을 갱신했다.
- 대화 전문, 지원 정보, 계정, 세션, 시크릿은 저장하지 않았다.

## [2027-01-02] ingest | CF-672 소개 사이트의 검색 노출과 홍보 링크 출처

- Approval-Digest: 45d23b84ba03361ae9d243a4647f9132a58e73989164813eebf8122616654b38
- Source-Revision: 759c5ed1
- 사용자가 지식 후보의 판단을 에이전트에 맡겨, 에이전트가 정한 후보 4개를 [CF-672 bundle](../raw/issues/CF-672/manifest.md)에 기록했다. 사람이 후보를 검토하지는 않았다.
- [랜딩·온보딩 웹 페이지](topics/landing-onboarding.md)의 Current를 CF-672로 바꿨다.
- 대화 전문, 지원 정보, 계정, 시크릿은 저장하지 않았다.
