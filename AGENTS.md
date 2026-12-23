# 프로젝트 작업 지침

## 작업 시작

- 모든 개발 작업은 사람이 `status:ready`로 확정한 GitHub Issue에서 시작한다.
- Issue 본문을 작업 범위와 완료 기준의 정본으로 사용한다.
- Issue는 작업 유형(서버·데이터, 제품 기능, 하네스·워크플로, 버그 수정, 문서·조사)에 맞는 설계 단계를 거쳐 확정한다. 앞의 세 유형은 PRD·HLD 확정과 LLD 확정 두 번, 뒤의 두 유형은 LLD 확정 한 번이며 LLD 확정이 `status:ready`다. 유형별 단계와 검토 질문은 `harness/policies/design-stages.md`를 따른다.
- LLD 확정 뒤 AI는 Draft PR을 만들고 결과 확인을 제시할 때까지 사람을 기다리지 않는다. 인수 조건, HLD, API, 작업 유형을 바꿔야 하거나 사람 담당 위험 작업이 필요할 때만 멈춘다.
- 하나의 Issue는 하나의 작업 브랜치와 하나의 PR로 완료한다. Sub-issue는 만들지 않는다.
- 일반, 릴리스 수정 작업 브랜치는 `CF-<Issue 번호>`, 운영 hotfix 작업 브랜치는
  `hotfix/CF-<Issue 번호>` 형식으로 만든다.
- AI는 새 clone 또는 worktree에서 파일을 수정하기 전에 운영체제에 맞는 Python으로 `harness/scripts/ensure-environment.py`를 실행해 작업 환경을 자동 구성한다. 자동 구성에 실패하면 수정하지 않고 원인을 보고한다.
- 하네스, Git 훅, 에이전트 검증의 공식 실행 환경은 WSL/Linux다. Windows 사용자는 WSL 내부 파일시스템의 `/home/...` 아래에 저장소를 clone하고 WSL의 `git`, `python3`, 가상환경으로 검증한다. Windows PowerShell 직접 실행은 지원 대상이 아니다.
- 작업 계획은 `git rev-parse --git-path cf-workflow/plan.md`가 반환하는 worktree별
  Git 메타데이터 경로에 기록한다.
- 공용 `HANDOFF.md`를 작업 상태 기록에 사용하지 않는다.

## 구현과 검증

프로젝트의 기획, 설계, 구현과 검토를 시작하기 전에 작업과 관련된 범위에서 다음
기준 문서를 읽는다.

1. `llm-wiki/wiki/topics/product-concept.md`
2. `llm-wiki/wiki/topics/profile-fields.md`

- 관련 없는 사용자 변경을 보존하고 현재 Issue 범위만 수정한다.
- 동작을 바꾸기 전에 실패하는 테스트를 만들고, 변경 뒤 관련 테스트와 전체 검증을 실행한다.
- 완료 전 운영체제에 맞는 가상환경 Python으로 `harness/scripts/verify.py`를 실행하고 최신 결과를 PR에 기록한다.
- 자동 기입 결과가 화면에서 달라지면 `harness/policies/autofill-visual-evidence.md`에 따라 입력이 끝난
  전체 화면 사진과 빈 필수 칸 목록을 PR에 넣는다.
- 컨벤션과 Git 계약은 `llm-wiki/wiki/topics/project-conventions.md`를 따른다.
- 개별 커밋과 PR 제목은 서로 다른 형식을 사용한다.

## 범위와 승인

- Issue 범위를 넘는 작업은 현재 작업에 섞지 않는다. 독립 기능이나 FE, BE, Infra 영역으로 나눌 필요가 있으면 GitHub Project의 별도 draft 후보로 제안한다.
- 실제 채용 지원서 제출, 임시저장, 페이지 이동, 미리보기는 사용자가 수행한다.
  예외는 아래 두 가지뿐이다.
  - 실사이트 QA 하네스의 테스트 계정 `reset`: `~/.career-form-live-eval/test-accounts.json`에 사람이 적은
    호스트의 지원서에서만 빈 양식을 임시저장하며, 제출·동의·본인 인증은 테스트 계정에서도 하지 않는다.
  - 로그인 유지: `harness/policies/job-site-login-keepalive.md`에 따라 지원서 페이지를 새로고침하고, Aside
    vault로 로그인하고, 접속에 꼭 필요한 동의를 누른다. 제출, 임시저장, 본인 인증은 하지 않는다.
- 시크릿 접근, 파괴적 명령, 데이터 마이그레이션, 배포는 AI가 실행하지 않는다.
- PR 최종 승인과 머지는 사람이 수행한다.
- 공유 보호 영역은 별도 하네스 Issue와 `harness-change` 라벨로 변경한다.

## 개인정보

- 실제 지원서 입력값, 계정 정보, 브라우저 세션 상태를 개인정보로 취급한다.
- 문서, Issue, PR, 로그에는 비식별 처리한 구조와 검증 결과만 기록한다.

## LLM Wiki

- 현재 Issue 본문은 작업 범위와 완료 기준의 정본이고, 위치 의존적인 하네스 정책은
  해당 파일의 현재본이 우선한다. 그 밖의 제품 기준, ADR, 기술과 컨벤션 지식은
  topic Wiki에서 현재 상태를 찾고 연결된 불변 raw를 근거로 사용한다.
- 작업 중 발견한 비즈니스, 기술, 컨벤션 맥락은 worktree 체크포인트의 지식 후보로
  보존한다. Draft PR 뒤의 결과 확인에서 후보 전체 또는 `No reusable knowledge`를 한 번에
  제시하고 사람 승인 digest를 받은 뒤에만 Issue raw와 topic Wiki에 반영한다.
- 신규 raw는 `llm-wiki/raw/issues/CF-<번호>/`에 추가하고 병합된 raw는 수정, 삭제,
  rename하지 않는다.
- 대화 전문, 실제 지원 정보, 계정, 세션 정보와 시크릿은 `llm-wiki/`에 기록하지 않는다.
- 저장된 지식을 근거로 답할 때는 `cf-llm-wiki-query`를 사용한다. 수집, 갱신과 점검에는
  `cf-karpathy-llm-wiki`를 사용하고, 구조 검증은
  `harness/scripts/validate-llm-wiki.py`로 실행한다.

## 스킬

- 저장소 스킬의 정본은 `.claude/skills/`다. 스킬은 이곳에서만 추가하고 수정한다.
- `.agents/skills/`는 정본과 내용이 같은 사본이다. 정본을 바꾼 뒤 가상환경 Python으로
  `harness/scripts/sync-skills.py`를 실행해 사본에 반영하고 두 폴더를 같은 커밋에 담는다.
- 동기화는 사본에만 남은 파일을 지우지 않는다. 해당 파일은 사람이 정리한다.

## 회사 어댑터

회사 어댑터를 만들거나 수정하기 전에 아래 문서를 순서대로 읽는다.

1. `llm-wiki/wiki/topics/adapter-development.md`
2. `llm-wiki/wiki/topics/adapter-<company>.md`
3. `llm-wiki/wiki/topics/adapter-field-inventory.md`

어댑터 동작을 바꾸면 코드, 자동화 테스트, 대상 회사 문서, 지원 현황표를 함께 갱신한다. 페이지 구조가 달라져 안전한 매핑을 검증할 수 없으면 범용 매처로 우회하지 않고 해당 필드를 입력 불가로 표시한다.
