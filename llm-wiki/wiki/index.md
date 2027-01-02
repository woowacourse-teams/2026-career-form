# Knowledge Base Index

## business

제품 의도와 사용자 보호 원칙을 정리한다.

| Article | Summary | Updated |
| --- | --- | --- |
| [제품 안전 원칙](business/product-safety.md) | 사용자 승인, 기존 값 보호와 제출 금지 경계 | 2026-08-18 |

## technical

Issue와 하네스의 협업 흐름을 정리한다.

| Article | Summary | Updated |
| --- | --- | --- |
| [Issue 기반 개발 하네스 흐름](technical/harness-workflow.md) | Issue, 브랜치, Draft PR과 상태 전환 | 2026-08-18 |

## conventions

안전한 구현과 검증의 공통 규칙을 정리한다.

| Article | Summary | Updated |
| --- | --- | --- |
| [개발 컨벤션](conventions/development-rules.md) | 검증, 개인정보 보호와 커밋 규칙 | 2026-08-18 |

## topics

Issue raw를 주제별 현재 상태와 이력으로 연결한다.

| Article | Summary | Updated |
| --- | --- | --- |
| [기존 docs baseline](topics/docs-baseline.md) | 기존 docs 65개와 자산의 CF-41 현재본 | 2026-08-22 |
| [제품 기준](topics/product-concept.md) | 사용자 통제, 제출 금지와 로컬 우선 | 2026-08-22 |
| [프로필 필드](topics/profile-fields.md) | 지원 정보 구조와 필드 계약, 자격증 등록번호 라벨, 장애·보훈·병역 상태에 따른 입력 잠금 | 2026-11-21 |
| [이력서 글자 프로필 초안 API](topics/resume-profile-import.md) | 이력서 글자를 프로필 초안으로 바꾸는 API 계약, 키·형식·원문 근거 검증과 YYYY-MM 날짜, 로컬 전용 값 트레이스 | 2026-12-20 |
| [프로필 카탈로그 선택과 식별 연결](topics/profile-catalog-identity.md) | 학교, 자격, 시험명의 오프라인 카탈로그 선택과 식별자 저장, 자격증 발급기관 정규명 고정과 사이트 표기 차이 일치(ADR 501), TOEIC Speaking, 한국폴리텍 번호 표기 대조 | 2026-11-21 |
| [프로필 JSON 전송](topics/profile-json-transfer.md) | 로컬 프로필의 versioned JSON 백업,전체 복원 계약 | 2026-09-07 |
| [Greeting 지원서에서 프로필 가져오기](topics/greeting-profile-import.md) | 합성 fixture의 읽기 전용 후보 생성, 한 화면 검토와 확인 카드, 병합과 실사이트 검증 경계, CF-479에서 기능 제거 | 2026-11-18 |
| [이력서 파일로 프로필 가져오기](topics/resume-file-import.md) | 패널의 출처 고르기와 온보딩 진입, 확장 안 PDF·MD·TXT 글자 추출과 거절, 전송 안내, 연월 날짜 1일 채움 표시, pdf.js와 CMap 포함 방식, 값 없는 Console 기록, CF-480의 PDF 조건 안내와 전송 안내 단계 제거, 실패 화면 통일, CF-669 온보딩의 글 붙여넣기와 빈칸 입력 | 2027-01-02 |
| [프로필 입력과 안전한 어학 선택](topics/profile-input-and-language-matching.md) | 자유 텍스트 어학, 등급표 시험 10종의 등급 표준값 선택(ADR 500)과 유일 후보만 허용하는 회사 옵션 선택 | 2026-11-21 |
| [확장 프로그램 프로필,지원서 패널 UI](topics/extension-ui.md) | 프로필,패널 탐색과 하늘색 중심 UI 계층, 선택형 값 라벨 표시·복사, 반복 항목 소제목, 패널 열기 단축키, CF-669 주 동작 색 | 2027-01-02 |
| [지원서 패널 안 자동 기입 흐름](topics/autofill-panel-workflow.md) | 단일 패널 실행,범용 실제 값 판정과 드롭다운 값 보존 | 2026-10-02 |
| [미지원 지원서 페이지 안내](topics/unsupported-application-pages.md) | 미지원 준비 분석의 중단과 수동 복사 유지 | 2026-10-02 |
| [선택적 이용 계측](topics/usage-analytics.md) | 24시간 첫 클릭률, Greeting과 이력서 파일 가져오기 계측, 공고 알림 이벤트와 posting_id·answer·trigger·delay_ms, 받을 직무 저장 role_count, 최초 저장 중복 방지와 개인정보 경계, Greeting 가져오기 이벤트 제거, CF-669 온보딩 단계 이름과 완료의 뜻 | 2027-01-02 |
| [범용 결과 화면 분류](topics/generic-result-classification.md) | 확인 필요 범위, 회색 묶음, 빨간 테두리와 수집 제외, 줄에 넣지 못한 프로필 항목의 확인 필요 표시 | 2026-12-22 |
| [범용 버튼 드롭다운 안전성](topics/generic-button-dropdown-safety.md) | 입력 범위,목록 소유 관계,옵션 분석 전달과 실행 직전 재검증 | 2026-10-02 |
| [범용 드롭다운의 구조 클릭 허용 경계](topics/generic-dropdown-click-gate.md) | accessible label 금지 판정 유지와 수집기의 클릭 정책 적용 | 2026-10-17 |
| [범용 섹션 분석 캐시: 확장 쪽과 서버 쪽](topics/generic-section-analysis-cache.md) | 확장의 실행·URL 캐시와 서버의 섹션 결과 캐시(키, 저장 조건, Caffeine을 고르고 Redis를 쓰지 않은 까닭), 2026-11-17 실측과 같은 플랫폼 공유 기대의 정정 | 2026-11-17 |
| [범용 영역 분류의 토큰 한도 분할 재질문](topics/generic-section-classification-token-limit.md) | 영역마다 질문을 만드는 분류의 토큰 한도 초과 시 반씩 나눠 다시 묻기, 끝내 넘는 영역만 ABSTAIN, 쓰지 않은 대안, 수정 전후 실측과 화면 결과로 확인할 교훈 | 2026-12-21 |
| [범용 frame 안 지원서 자동 기입](topics/generic-frame-scoped-autofill.md) | 같은 출처 frame 담당 선택, runtime 메시지 위임과 realm 안전 판정, 지원 범위 한계 | 2026-12-20 |
| [범용 수집의 페이지 이름 제외](topics/generic-page-title-exclusion.md) | 공고 제목 같은 페이지 이름을 섹션 제목과 섹션 머리 라벨에서 빼는 규칙, 보호 조건과 한계 | 2026-11-17 |
| [범용 endpoint 부재의 frontend 오류 전달](topics/generic-endpoint-unavailable.md) | 범용 분석 404의 ENDPOINT_UNAVAILABLE 전달과 공유 오류 계약 보존 | 2026-10-17 |
| [범용 칸 매칭 응답의 합성 값 표현](topics/generic-synthetic-binding-response.md) | schemaVersion 3 binding, 이름 레시피와 코드 확정 날짜 부분 | 2026-10-18 |
| [범용 합성 값 표현의 frontend 검증 경계](topics/generic-binding-frontend-validation.md) | v3 binding 검증, 이름 레시피·날짜 부분 select 소비와 등급, BE·FE 동시 배포 | 2026-10-18 |
| [범용 검색 실패의 후속 보류 범위와 팝업 정리](topics/generic-search-failure-isolation.md) | 같은 행으로 제한한 보류, 팝업 닫기와 실사이트 분기 미확인 경계 | 2026-10-18 |
| [검색 표면 닫기 판정과 실패 사유 타입](topics/generic-search-surface-close-safety.md) | 순수 닫기의 금지 패턴 제외, 닫기 사유 특성화와 공유 타입 | 2026-10-18 |
| [범용 전체 날짜 텍스트 칸 JEV 매칭 조사](topics/generic-date-text-matching-investigation.md) | 전체 날짜 TEXT의 DIRECT·DATE_PART 경로 추적, BE 결함 미재현과 실사이트 미확인 범위 | 2026-10-19 |
| [검토된 DOM 스냅샷 fixture의 공백 정규화](topics/dom-snapshot-fixture-whitespace.md) | pre-commit 공백 검사 통과를 위한 승인된 공백만 정규화 기록 | 2026-10-18 |
| [입력 위치 표시와 설치 안내](topics/autofill-follow-and-install.md) | 기본 필드 추적, 확인 필요 결과와 첫 설치 안내 | 2026-09-22 |
| [프로젝트 컨벤션](topics/project-conventions.md) | 공통, Git과 스택별 규약 | 2026-08-22 |
| [백엔드 코드 컨벤션](topics/backend-code-conventions.md) | 백엔드 Java 형식 규칙과 record 판정 메서드 이름의 직렬화 함정 | 2026-12-01 |
| [백엔드 패키지 구조와 책임 경계](topics/backend-package-structure.md) | formanalysis 기능별 패키지와 기능 안 네 계층, 저장 타입 `_class` 별칭 이동, 그 밖의 모듈 계층형, AI 호출 코드는 앱의 ai 패키지(모듈 분리 철회)와 Groovy DSL | 2026-12-16 |
| [프론트 브라우저 테스트](topics/frontend-browser-testing.md) | 저장본의 목록표와 빠짐 검사, 전체 목록으로 답하는 검색, 저장한 지원서 화면의 자동 기입 검사, 고장 시험 뒤 통합 테스트를 저장본으로 바꾸는 방법과 에이치닷 새 방식 이력·기본정보와 커리어링크의 결과, 제한 시간 테스트의 가짜 시계, jsdom/Chromium 계층, 합성 상호작용 검증과 CI shard 병합 검증 경계, frontend 변경에만 도는 CI 경로 필터와 2026-11 실행 시간 측정, 2026-11 느린 fixture 통합 테스트 38개 삭제와 잃은 회귀 범위, 단위 파일 실행 명령과 확장 옵션 페이지 수동 확인, develop에서도 실패하는 native-form 정책 테스트 두 파일 | 2027-01-02 |
| [프론트 정적 검사 범위](topics/frontend-static-checks.md) | lint의 TS 소스 제외, 기존 typecheck 실패와 CI·verify.py 미실행 관찰 | 2026-10-29 |
| [Issue 개발 흐름](topics/issue-development-workflow.md) | Issue, schema 4 체크포인트 순서, 결과 확인과 사람 승인 경계, 자동 기입 화면 증거, 기존 작업 보호 | 2026-12-23 |
| [ADR 작성 규약](topics/adr-authoring.md) | ADR 판단과 Issue raw 기록 | 2026-08-22 |
| [기존 아키텍처 결정](topics/architecture-decisions.md) | CF-41 이전 ADR 현재본 | 2026-08-22 |
| [확장 프로그램 설계](topics/extension-design.md) | UI 흐름과 검토 자산 | 2026-08-22 |
| [CI/CD 설정](topics/cicd-setup.md) | 배포 변수 14개·시크릿 12개 전체와 development 평가 설정, deploy.sh 계약, 알림 토글과 VAPID 시크릿 전달·compose 기본값, 직무 필터 전환 변수 제거와 재유입 방지 검사, 운영 LLM 비활성 이력, 배포 workflow 두 개와 손 실행 | 2026-12-20 |
| [배포 Runbook](topics/deployment-runbook.md) | 릴리스 기준 커밋 선택, main 병합 분류, digest 재사용, tag·동기화 PR, 자동 rollback, 릴리스 점검표, 정책 활성 버전은 배포 커밋의 seed를 따름, 4값 대조와 policy-versions API, 운영 알림 토글 결정 점검 항목, 백엔드 배포 컨테이너 재시작 정책, 개발 배포의 공급자 코드 지문, 스테이징 없는 릴리스 순서와 손 실행, 직전 버전으로 되돌리기, 폴백 스위치 | 2026-12-20 |
| [확장 프로그램 릴리스](topics/extension-release.md) | 수동 ZIP 빌드, origin 주입, 버전 상향, Web Store 게시와 보급 확인, 개발 서버용 확인 빌드 | 2026-12-20 |
| [서버 HTTPS 도메인과 인증서](topics/https-domains.md) | 운영·개발 HTTPS 도메인, 인증서와 저장소의 Nginx 설정, HTTPS 전환 배포 때 할 일 | 2026-12-20 |
| [앱 서버 접속과 OS 보안 업데이트](topics/app-host-maintenance.md) | 새 AWS 계정의 서버 4대, Session Manager 접속, 메모리 2GB 서버의 업데이트 순서, 재부팅 뒤 백엔드 기동(unless-stopped, 직접 멈춘 경우만 수동 기동) | 2026-12-20 |
| [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md) | 조용한 구독 수명주기와 상태·재시도, 푸시 검증과 중복 억제, 알림 클릭·저장 연결, 공지함과 push-api.ts 계약 정본, 알림 표시 자가 진단, 미확인 배지, 열기 자동 저장, 직무 선택 입력, 표시 지연 계측, 받을 직무 선택기와 분류 캐시, 직무별 새 공고·알림 거르기, 사이드 패널 마감 공고 탭 안내와 패널 발신자 허용, 안내 목록 접기, 직무 미선택 시 전체 수신과 서버 정책 일치 | 2026-11-07 |
| [확장 Web Push 구독과 공고 알림](topics/extension-push-notifications.md) | 조용한 구독 수명주기와 상태·재시도, 푸시 검증과 중복 억제, 알림 클릭·저장 연결, 공지함과 push-api.ts 계약 정본, 알림 표시 자가 진단, 미확인 배지, 버튼으로만 저장(열기 자동 저장 제거), 직무 선택 입력, 표시 지연 계측, 받을 직무 선택기와 분류 캐시, 직무별 새 공고·알림 거르기, 사이드 패널 마감 공고 탭 안내와 패널 발신자 허용, 안내 목록 접기, 직무 미선택 시 전체 수신과 서버 정책 일치 | 2026-11-16 |
| [확장 저장 공고와 마감 알림](topics/saved-job-postings.md) | 마감 지난 지원 예정 공고의 자동 삭제와 시점, 마감 시각 점검 예약, 지원 완료 유지와 되돌리기 제한, 새 공고 탭의 마감 행 숨김, 자동 삭제 안내를 두지 않기로 한 결정 | 2026-11-16 |
| [확장·백엔드 호환 배포](topics/release-compatibility.md) | 호환 장치, 응답 스키마 협상 규칙, 확장 먼저 게시 순서, 1.4.0 사례 | 2026-10-23 |
| [요청 묶음과 로그·메트릭·트레이스 연결](topics/request-trace-correlation.md) | fillId 묶음 조회, 로그의 trace ID, 메트릭 견본, 전량 수집과 내부 구간 계측 목록 | 2026-12-02 |
| [공용 모니터링 시스템](topics/monitoring-system.md) | 중앙 수집, 환경별 알림, 호스트 디스크 감시와 검증 경계, MongoDB 백업 누락 알림, 수집 Nginx 패치 이미지와 서버 실행 구성, 서버 설정 비교 명령, Grafana 규칙 삭제 방법 | 2026-12-20 |
| [MongoDB 백업과 복구](topics/mongodb-backup-recovery.md) | 6시간 주기 암호화 논리 덤프, 팀 버킷 30일 보관, 임시 컨테이너 복구 리허설과 정합 확인, 복구 뒤 계정 재생성, 8.0.26 커널 조건 | 2026-12-20 |
| [자동 입력 품질 관측과 사람 확인 요청](topics/autofill-quality-observation.md) | 실제 경로 및 버전별 지표, 사람 참고 분모와 평일 확인 요청 | 2026-10-07 |
| [사이트별 자동 입력 결과와 일별 그래프](topics/autofill-quality-dashboard.md) | 관측 표본 비율, 회사별 사이트와 KST 일별 공백 처리 | 2026-10-14 |
| [자동 기입 품질 report의 전송 시점](topics/quality-report-lifecycle.md) | 실행 중 누적, 종료 시 전송과 중복 방지 | 2026-10-13 |
| [기존 구현 계획](topics/implementation-plans.md) | 계획 이력과 신규 저장 경계 | 2026-08-22 |
| [페이지 분석 조사](topics/page-analysis-research.md) | 회사 페이지와 DOM 분석 근거 | 2026-08-22 |
| [저장소 스킬](topics/repository-skills.md) | 저장소 스킬 역할과 범위 | 2026-08-22 |
| [회사 어댑터 개발](topics/adapter-development.md) | 프론트 회사 어댑터와 백엔드 정책 경계, 테스트용 백엔드 응답의 실제 표본 사용 | 2026-12-20 |
| [Greeting 플랫폼 판정과 실행 어댑터](topics/greeting-platform-routing.md) | BE의 Greeting 판정과 FE 어댑터 지정,문맥 검증 | 2026-09-27 |
| [Greeting 공통 어댑터](topics/adapter-greeting.md) | 기업별 화면 차이와 안전한 필드 입력,검증 범위, 검색 서버 액션 요청 구조, v18 장애 정도 별칭, 열린 Ark UI 팝오버의 양식 전체 숨김 수집과 닫기, v19 직접 입력 선택지 범위와 검색 실패 사유 코드, 동명 고교 지역 동점 해소와 한국폴리텍 번호 표기 대조 | 2026-10-29 |
| [Hplace 공통 어댑터](topics/adapter-hplace.md) | MRS2 실행 정책, 127키 현황, step 1–3 실화면 검증, 칸 단위 인식·재실행 멱등성·저장 페이지 재로드 보고, 저장·조회·무저장 이동 요청 구조, 4단계 분석 예외와 패널 집계, 빈 단계 분석 생략, 배포 경계, 활성 정책 버전 설정값, v1 지원자 앱 1단계 정적 기입과 정책 분리, v1 1단계의 쓰기 직전 칸 확인과 회사별 화면 차이, 면제사유, v1 현주소 창 기입과 사진 등록 창 저장, v1 2단계 학력·경력 카드 추가와 기입, 대학교·대학원 소재지와 퇴직사유, 검색 등록하기와 경력기술서·포트폴리오 항목 추가, v1 3단계 자격증·외국어활용능력 하위 줄 기입과 공인외국어시험 제외, v1 두 번째 테넌트의 구역 구성·카드 종류·review-key 없는 화면·월 단위 날짜, v1 회사명 칸을 안내 문구 대신 줄로 찾기, 전역구분의 전역·제대 표기 연결, 옛 방식 현주소의 법정동 괄호 처리 | 2026-12-24 |
| [SK,현대 실시간 옵션 선택 보완](topics/adapter-live-option-selection.md) | 현재 회사 화면의 유일 옵션만 선택하는 어학 보완 | 2026-09-09 |
| [현대 어댑터](topics/adapter-hyundai.md) | 현대 주소,국적,학력 수집,입력과 검증 제한, 페이지의 Map·Set 재정의, 버튼형 선택지 코드의 읽기 전용 수집과 trigger 식별, 작성 화면 재진입 불가, 정책 v25 경력 날짜·종료사유·자격 등급, 검색 결과 창 바깥 클릭 핸들러와 학교명 소실 | 2026-10-25 |
| [SK 어댑터](topics/adapter-sk.md) | SK 조건부 입력과 검증 제한, R262309형 고교 행의 추가 버튼 재식별 실패, v38 재학 상태 select 기준 재식별과 장애구분 별칭 | 2026-10-22 |
| [롯데 어댑터](topics/adapter-lotte.md) | 롯데그룹 통합 채용 회사 전용 모듈, 단계별 코드 안 정책, 개인정보·대학교·어학·자격·경력·프로젝트 정적 기입, 검색 창 정확 일치, 롯데 전용 선택 훅으로 같은 행 값 읽기, 미구현 범위 | 2026-12-15 |
| [커리어링크 어댑터](topics/adapter-careerlink.md) | 커리어링크 플랫폼 전용 모듈, 기본정보·병역·주소 기입, 입력 창 저장과 줄 승인, 막힌 항목을 미루고 이어서 여는 규칙, 구조가 다르면 범용으로 보내는 호환 규칙, 결과 패널의 이름 규칙과 저장본 검사의 응답 | 2026-12-24 |
| [삼성 어댑터](topics/adapter-samsung.md) | 삼성 채용 경력 지원서 전용 모듈, 단계별 판별과 범용 호환, 선택 칸이 기억하는 코드, 현재 상태와 전화번호의 결정, 주소 검색 | 2027-01-01 |
| [어댑터 필드 현황](topics/adapter-field-inventory.md) | 회사별 구현과 자동,수동 검증 상태, 현대 v25 경력·종료사유·자격 등급, Greeting v19 직접 입력 지원 범위, Greeting 동명 고교·폴리텍 학교명 확정, Hplace v1 1단계 20칸·현주소 3칸·사진 현황, v1 2단계 학력·경력 카드와 경력기술서·포트폴리오 현황, v1 3단계 자격증·외국어활용능력 현황, v1 두 번째 테넌트 현황, 롯데그룹 통합 채용 개인정보·경력·프로젝트·대학교 현황, 커리어링크 지원 범위 | 2026-12-24 |
| [LLM Wiki 지식 모델](topics/llm-wiki-knowledge-model.md) | Issue raw, topic Wiki와 승인 digest | 2026-08-22 |
| [지원서 분석 API](topics/application-form-analysis-api.md) | schema v2와 검색 역할, OpenAI/Jev 단일 공급자 계약, 정책 없는 화면의 정적 분석 AI 제거 | 2026-12-05 |
| [AI 호출 계층과 공급자 요청 본문 비교](topics/ai-provider-call-layer.md) | 형식별 분석기·모델 포트·공급자 묶음, Spring AI 사용 범위, 키 순서를 무시한 요청 본문 비교, 앱의 ai 패키지와 자동 구성, 공식 한도만 상수로 두기, ModelCall 기록 순서, 공통 실패 분류, 재시도·서킷·명시적 폴백, 요청 전체 시한 | 2026-12-16 |
| [지원서 분석 데이터 경계](topics/application-form-analysis-data-boundary.md) | 비식별 공급자 투영과 로컬 DOM 실행 경계 | 2026-09-23 |
| [OpenAI 분석 예산과 안전 진단](topics/openai-analysis-budget-and-diagnostics.md) | 준비,필드/상호작용 시간 예산 분리와 비식별 실패 분류 | 2026-09-24 |
| [Jev,OpenAI 호출 추적](topics/provider-call-tracing.md) | LangSmith Java SDK, 비식별 투영과 관측 실패 격리 | 2026-10-01 |
| [범용 분할 이메일 보호](topics/generic-split-email-safety.md) | 아이디 칸의 전체 주소 입력 차단과 쓰기 직전 재검증, 도메인 select의 값도 판정 근거 | 2026-10-22 |
| [범용 자동 기입 평가 기준선](topics/generic-autofill-evaluation-baselines.md) | 계약 1.1 원인별 집계, 설치 revision 근거와 비교 보류 및 과거 기준선 | 2026-10-09 |
| [범용 폼 컨텍스트 수집](topics/generic-form-context.md) | 문서 회사 기준 수집 선택, 동기 읽기 캐시 경계와 혼합 전후 비교 | 2026-10-15 |
| [범용 칸 라벨 문맥과 형식 검사](topics/generic-field-context-safety.md) | 끊긴 라벨 복원, 문맥 없는 칸의 REVIEW와 로컬 형식 검사 | 2026-10-18 |
| [범용 등급의 다른 사람 대상 칸 차단](topics/generic-other-person-context.md) | 추천인·보증인 등 다른 사람 대상 칸에 본인 정보 키가 매칭되면 BLOCKED | 2026-10-18 |
| [범용 검토 화면의 3단계 표시](topics/generic-review-tiers.md) | 자동·확인 필요·입력 불가 표시, 연결 못한 칸 노출과 이유 문구 변환, 미리 승인한 새 칸의 2차 검토 없는 기입, 확인 필요 기본 포함과 넓힌 승인 범위 | 2026-10-29 |
| [DOM fixture 표시 텍스트 검토와 재현 경계](topics/dom-snapshot-review-boundaries.md) | v4 무변경 보존, 표시 텍스트 검토와 mock·실사이트 근거 구분 | 2026-10-18 |
| [실사이트 자동 입력 평가 워크플로우](topics/live-autofill-evaluation.md) | 사전 분모, DOM 검증, 후보 관측 일치, 설치본 snapshot과 가시 칸 두 시점 측정, 새로고침 원복·대화상자 자동 처리 함정, 원복 재키 대조와 표시 규칙의 한계, 재설치 뒤 탭 재진입과 응답 없는 탭, 테스트 계정 모드·설치본 잠금·채점 재사용, 합성 프로필 학교 검색 한계와 reset 위젯 잔여, 간헐 결함 반복 관찰 루프와 서비스 워커 API 관찰, 검색 정확 일치 없음 전수 조사와 로컬 스택 정책 검증 | 2026-10-25 |
| [범용 매칭 모델 평가](topics/generic-matching-model-evaluation.md) | 버전 고정 데이터셋(v4), F0.5 대표 점수, 자동 평가 조건, 준비 단계 채점 범위, 측정 범위와 개발 서버 비동기 실행 | 2026-10-30 |
| [오프라인 기입 정확도 측정](topics/offline-write-accuracy.md) | 결과 전 고정 정답, 제품 경로 판정, 보존식 집계와 스냅샷별 기준선 | 2026-10-21 |
| [범용 자동 기입 검색 표면](topics/generic-autofill-search.md) | 범용 자격증 반복 행, 검색, 후속 재검토, 혼합 학력 행, role 없는 레이어 검색, 공급자 중립 검색 결과 구조 해석과 기존 CJ 계약 및 실사이트 검증 경계, 세부 정보 없는 결과 목록의 카탈로그 학교명 단일 일치 선택, 직접입력 신호의 0건 인식과 행 저장 연쇄, 등급을 붙인 자격증 이름의 정확 일치와 카탈로그 경로, 0건 안내 문구 레이어의 직접 쓴 값 직접입력 | 2026-11-19 |
| [범용 날짜 형식 변환과 로컬 승인](topics/generic-date-format.md) | 날짜 DIRECT 변환, 로컬 승인 재검증과 자동/실사이트 검증 구분 | 2026-09-24 |
| [범용 연월 달력 선택과 로컬 실행 경계](topics/generic-calendar-selection.md) | DOM 소유권, 개별 승인, 역할 판별과 연월, 연월일 달력 실행의 안전 경계, 달력 기입의 최종 값 확인, 실행이 연 달력의 드롭다운 확인 제외, 다른 컨트롤이 연 층의 보류 판정 제외 | 2026-10-29 |
| [발표 디자인 시스템](topics/presentation-design-system.md) | 독립 레이아웃, 교체 슬롯과 정적 HTML/CSS 재현 규칙 | 2026-08-26 |
| [최종 발표 자료와 전시 패널](topics/final-presentation.md) | 최종 발표 PDF(20쪽)와 전시 패널 PDF(A3 4장) 원본, 쪽별 구성과 발표 수치의 측정 조건 | 2026-11-24 |
| [랜딩,온보딩 웹 페이지](topics/landing-onboarding.md) | 의사결정 AI(JEV)·마감 알림 장면의 단계별 끝까지 재생, 모바일 뷰와 공유하기 동선, 직접 체험 중심의 하늘색 랜딩, 확장 첫 설치 온보딩과 웹 경계, CF-669부터 이력서와 직접 입력 두 길의 온보딩과 건너뛰기, CF-479부터 다섯 단계와 제거된 단계의 저장 위치 처리, CF-554부터 정책 문서 확정본과 문의 이메일, 홈 링크 미리보기, CF-672부터 본문을 미리 넣은 HTML과 홍보 링크 출처 | 2027-01-02 |
| [로컬 검증 환경 주의점](topics/verification-environment.md) | 한글 worktree 경로의 compose 계약 테스트 실패와 COMPOSE_PROJECT_NAME 우회, infra 알림 규칙 테스트의 Docker 의존, compose 계약 테스트의 Docker Compose 버전 조건 | 2026-12-11 |
| [릴리스 브랜치 유지와 정리](topics/release-branch-lifecycle.md) | 배포,동기화 완료 후 정리와 SHA 보호, 관리자 설정 | 2026-10-03 |
| [작업 브랜치 정리](topics/branch-cleanup.md) | 병합된 CF·hotfix·revert 브랜치 자동 삭제 대상, 건너뜀·실패 조건과 사람 정리 범위 | 2026-10-23 |
| [확장 품질 보고의 fetch 호출 문맥](topics/extension-fetch-context.md) | 브라우저 전역 수신자, 보고 요청 계약과 검증 경계 | 2026-12-20 |
| [Wiki 검증 기준 브랜치](topics/wiki-validation-base.md) | PR, 로컬 작업과 pre-push의 기준 ref 선택 및 raw 보호 | 2026-10-12 |
| [품질 확인 사이트와 공개 지원서 링크](topics/quality-site-links.md) | 공고별 단일 확인, 공개 링크와 실행 분모 경계 | 2026-10-12 |
| [시스템 PR 공유 파일 검사와 릴리스 본문 계약](topics/release-pr-contract.md) | 중앙 시스템 PR 분류, 일반 및 hotfix 보호와 릴리스 생성 본문 검증 | 2026-10-12 |
| [품질 관측 호출의 인터럽트 처리](topics/quality-observation-interruption.md) | 제출 전 인터럽트 검사, 상태 보존과 실행 중 취소 회귀 | 2026-10-13 |
| [범용 지원서의 구조 행동 자동 실행](topics/generic-autonomous-structural-actions.md) | 구조 행동 자동 실행과 값 쓰기 승인 유지, 제안됨 ADR | 2026-10-16 |
| [범용 구조 반복 실행과 학력 행 격리](topics/generic-structure-loop.md) | 기본 수집 보존, 구조 반복 실행, 단계별 행 식별, 숨은 다른 단계 control 제외와 국소 보류, 줄 하나만 보이는 반복 영역의 행 추가, 여러 섹션으로 나뉜 반복 단위의 행 추가와 첫 줄 추가 버튼 | 2026-12-22 |
| [범용 고정 반복 줄 인식과 여러 표 충돌 판정](topics/generic-fixed-repeat-rows.md) | 추가 버튼 없이 미리 그려진 반복 줄을 name 번호로 묶는 조건, 남는 줄 비우기, 여러 표에 붙은 같은 항목의 선택지 일치 판정과 진단 로그, 한계와 저장본 실측, 식별 칸 우선의 묶음 단위 항목 배정과 빠진 칸의 등록된 정보 없음 분류 | 2026-12-22 |
| [범용 바깥 묶음 제목 문맥과 묶음 단위 항목 배정](topics/generic-block-heading-context.md) | 범용 칸 문맥의 바깥 묶음 제목 라벨, 묶음 제목을 담은 섹션 캐시 키, 연·월 날짜 대상과 step 없는 숫자 칸의 소수 입력(사용자 결정), 요청 변화 범위와 저장본 실측, 단계 라디오 연결의 불안정 | 2026-12-22 |
| [범용 분석 provider의 JEV 단일화](topics/jev-single-analysis-provider.md) | JEV 단일 provider 결정과 데이터 정책 미검증 위험, 제안됨 ADR | 2026-10-16 |
| [범용 분석 provider의 JEV 단일화](topics/jev-single-analysis-provider.md) | JEV 단일 provider 결정과 데이터 정책 미검증 위험, 제안됨 ADR, 장애 때의 명시적 폴백 | 2026-12-16 |
| [범용 전용 API 분리와 섹션 범주별 칸 매칭](topics/generic-api-section-category-matching.md) | 범용 API 분리와 섹션 분류 기반 범주별 매칭, 제안됨 ADR | 2026-10-16 |
| [범용 범주 안 JEV 매칭 누락 원인과 의미 근거 보강](topics/generic-category-semantic-matching.md) | 라벨 손실 보강, 등급·점수 계약 보존과 합성 반례 출처 | 2026-10-19 |
| [분석 응답과 품질 관측의 비동기 분리](topics/async-quality-observation.md) | 메모리 등록, 제한 큐, 약 1분 집계와 유실 허용 경계 | 2026-10-20 |
| [공고 구독 알림](topics/job-posting-notifications.md) | 접수 가능 시점 1회 Web Push, FCM 수락까지 재시도하는 선점 발송기, 큐를 두지 않은 근거와 재검토 조건, 직무 분류 정본과 공고 직무 필수, 구독별 받을 직무와 대상 발송·재검사, 미선택 구독 상시 발송과 전환 설정 제거, Mongo 계약 테스트 실행 조건, 같은 링크 재등록의 빠진 발송 채우기와 등록 복구 절차, 가상 스레드 잠금 규칙과 SQS 전환 보류 결정, 등록 완료 표시와 발송기 주기의 누락 자동 복구 | 2026-11-25 |
| [공고 알림 발송 시험](topics/push-dispatch-load-test.md) | SQS 전환 전후 비교 측정 방식, 시험 표지와 안전장치, 발송 경로의 endpoint 검사 범위, 전 구조의 재시작 동작, 팀 측정 계획 대비 조정, 고정 기록 확인과 공용 계정의 시험 자원 정리 절차 | 2026-12-20 |
| [도로명주소 검색 프록시](topics/road-address-proxy.md) | 승인키 서버 보관, 검색어 개인정보 처리와 POST 프록시, 제안됨 ADR | 2026-11-04 |
| [스킬 정본과 사본](topics/skill-source-and-mirror.md) | `.claude/skills` 정본, `.agents/skills` 동기화 사본, 동기화 명령과 검증 지점, 사본 전용 파일의 사람 정리 | 2026-12-09 |
| [작업 유형별 설계 단계](topics/design-stages-by-work-type.md) | 작업 유형 다섯 개, 유형별 설계 단계, PRD·HLD 확정과 LLD 확정, 사람 대기 지점 | 2026-12-10 |
| [설계 단계 계약](topics/design-stage-contract.md) | 단계 표와 검토 질문의 확정본 위치, 검토 질문의 출처와 판정, 해당 없음 규칙 | 2026-12-10 |
