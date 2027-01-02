# 개발 하네스

이 폴더는 팀의 작업 계약을 실행 가능한 검사로 연결한다. `policies/`는 사람이 읽는 정책이고, `lib/`와 `scripts/`는 Codex 훅, Git 훅, GitHub Actions가 호출하는 강제 장치다. `tests/`는 강제 장치의 동작을 검증한다.

## 공식 실행 환경

하네스, Git 훅, Codex 에이전트 검증의 공식 실행 환경은 WSL/Linux다. Windows PowerShell 직접 실행은 지원 대상이 아니다.

Windows 사용자는 Windows 파일시스템의 `/mnt/<drive>/...` clone 대신 WSL 내부 파일시스템의 `/home/<사용자>/...`에 새 clone을 만든다. WSL 터미널에서 `git`과 `python3`을 사용하고, VS Code는 Remote - WSL로 해당 `/home/...` clone을 연다.

Codex도 WSL 내부에 설치한 실행기를 사용해야 한다. `command -v codex` 결과가 `/mnt/<drive>/...`이면 Windows 설치를 참조하는 혼합 환경이므로, WSL의 Node.js를 준비한 뒤 WSL 터미널에서 `npm install --global @openai/codex@0.146.0`을 실행한다. `codex --version`으로 WSL 실행기를 확인한 뒤 하네스 명령을 실행한다.

사람이 새 clone을 직접 준비할 때 한 번 실행한다.

```bash
python3 harness/scripts/bootstrap.py
```

`bootstrap.py`는 `.venv`에 하네스 의존성을 설치하고 현재 저장소의 `core.hooksPath`만 `.githooks`로 설정한다. 사용자 전역 Git 설정은 바꾸지 않는다.

AI가 `cf-issue-workflow`로 작업할 때는 별도 수동 설치가 필요하지 않다. AI는 실제 작업 clone 또는 worktree에 들어온 직후 다음 진입점을 실행한다.

```bash
python3 harness/scripts/ensure-environment.py
```

`ensure-environment.py`는 먼저 `doctor.py`로 설치 상태를 확인한다. 준비되지 않았을 때만 `bootstrap.py`를 실행하고 `doctor.py`로 다시 검증한다. 자동 구성에 실패하면 AI는 파일 수정과 Issue 상태 변경 전에 멈추고 원인을 보고한다.

## 단일 검증 명령

```bash
.venv/bin/python harness/scripts/verify.py
```

이 명령은 하네스 테스트, 하네스 코드 커버리지 80%, Git 공백 오류를 검사한다. 애플리케이션 스택이 확정되면 포맷, 린트, 애플리케이션 테스트, 빌드 명령을 이 진입점에 추가한다.

### Wiki 검증 기준 브랜치

Wiki raw는 실제 PR 기준 브랜치에 이미 존재하는 파일을 보호한다. CI에서는
`GITHUB_BASE_REF`를 사용하고, develop/main push 검증에서는 해당 브랜치를 사용한다.
로컬 작업 브랜치는 확정한 Issue 계약의 기준을 브랜치별 Git 설정에 기록한다.
다음은 일반 개발과 릴리스 수정의 예시이며 해당 작업의 기준 하나만 설정한다.

```bash
git config "branch.$(git branch --show-current).career-form-base" origin/develop
git config "branch.$(git branch --show-current).career-form-base" origin/release/1.2.0
```

`verify.py`와 pre-push는 같은 설정을 사용한다. 직접 검사할 때는
`.venv/bin/python harness/scripts/verify.py --base-ref origin/release/1.2.0`처럼
기준을 명시할 수 있다. CLI, 브랜치 설정과 PR base가 충돌하거나 ref가 없으면 실패한다.
기준 ref가 없으면 원래 원격 브랜치를 fetch하며 기존 원격 ref를 다른 SHA로 바꾸지 않는다.
로컬 develop/main은 같은 이름의 origin ref, 운영 hotfix는 origin/main을 기본으로 쓴다.
그 밖의 작업 브랜치와 detached HEAD는 기준이 없으면 추측하지 않는다.

## 범용 자동 입력 기준선 평가

`evaluate-generic-autofill.py`는 비식별 정답 목록과 단계별 관측을 검증하고 사이트별 및 전체 지표를 JSON으로 만든다. 실사이트 관측인 `LIVE_SITE`와 자동 회귀 입력인 `FIXTURE`는 독립된 구획으로 집계한다. fixture 성공은 실사이트 성공에 합산하지 않는다.

정답 목록은 페이지의 모든 대상 필드를 `AUTOFILLABLE`, `CONDITIONAL`, `PROFILE_VALUE_MISSING`, `FORBIDDEN`, `CREATED_AFTER_ACTION` 중 하나로 분류한다. 발견하지 못한 `AUTOFILLABLE` 필드도 매핑 재현율과 정답 입력률의 분모에 남는다. 관측 candidate는 `DISCOVERED`, `MAPPED`, `BOUND`, `WRITTEN`, `RETAINED` 순서의 prefix와 `DEFERRED` 또는 `FAILED` 종결 결과를 기록한다.

실행할 수 없는 사이트는 성공값 대신 `INCONCLUSIVE`와 유한 사유를 기록한다. 비용을 관측하지 못했으면 `cost_usd`를 `null`로 둔다. 실제 지원서 값, 전체 HTML, URL과 query, selector, 프롬프트와 응답 원문, 계정과 세션 정보는 입력 및 artifact에 포함하지 않는다.

```bash
.venv/bin/python harness/scripts/evaluate-generic-autofill.py \
  --ground-truth harness/fixtures/generic-autofill/ground-truth-v1.1.json \
  --observations harness/fixtures/generic-autofill/observations-v1.1.json \
  --output /tmp/generic-autofill-baseline.json
```

합성 대형 페이지(`pages/large-generic-form.html`)의 JEV·OpenAI 기준선 관측과 소요 시간은
[범용 기준선 측정 드라이버](../frontend/fixtures/generic-baseline/README.md)로 만든 뒤 위 명령으로
평가한다. 커밋된 기준선 result는 측정 뒤 정답의 대학 `전공`·`학점`(f035, f036)을 `AUTOFILLABLE`로
보정하고(Issue #242, 분모 67) provider를 다시 호출하지 않은 채 다시 채점한 값이다. 관측은 미매핑
f035/f036의 `reason_code`만 드라이버 판정 규칙으로 다시 계산했다. 측정 원본은 Issue #236 시점의
Git 이력에 있고, 보정 기록은 `timing-generic-baseline-v1.json`의 `rescore`에 있다.

계약 `1.1`의 예제는 `alpha`와 `beta`라는 합성 사이트를 사용한다. 예제의 SHA와
`LIVE_SITE` 구획은 parser 검증용이며 실제 설치본 검증이나 실사이트 실행 근거가 아니다.
기존 `*-v1.json`과 병합된 raw는 당시 기록으로 보존한다. 현재 CLI는 이전 계약 입력과
서로 다른 계약 버전의 비교를 거부하며 과거 기록을 추측으로 변환하지 않는다.

`reason_counts`는 `FAILED`와 `DEFERRED` 각각의 원인별 개수다. 0건 코드도 포함하며
각 구획의 합은 동일한 종결 결과의 `stage_counts`와 같다. `reason_evidence`는 정렬된
`site_id`, `candidate_id`, `field_id`, `terminal_result`, `reason_code`만 담는다.
성공 후보는 원인 집계에 포함하지 않는다. `undiscovered_autofillable_count`는 정답 목록의
`AUTOFILLABLE` 중 관측되지 않은 필드 수이며 실패 원인으로 추정하지 않는다.
`MEASURED`인데 후보가 하나도 없으면 전체 분모가 미발견이다. `INCONCLUSIVE` 사이트의
원인 집계와 미발견 수는 0이 아니라 `null`이며 source 전체는 측정한 사이트만 집계한다.

각 run의 `revision`, `revision_status`, `revision_evidence`는 함께 검증한다.
설치본에서 조회한 `build-info.json` 스키마는 `schema_version: "1.0"`,
`revision: 전체 commit SHA 또는 null`, `source_state: CLEAN/DIRTY/UNKNOWN`이다.
근거의 `metadata_sha256`은 이 세 키 순서의 공백 없는 JSON과 마지막 개행을
UTF-8로 직렬화한 SHA-256이다. 이는 메타데이터 식별자이지 ZIP 무결성 서명이 아니다.

- `LIVE_SITE`의 확인 방법은 `INSTALLED_BUILD_METADATA`, `FIXTURE`는
  `FIXTURE_SOURCE_METADATA`이며 서로 대신 사용할 수 없다.
- CLEAN 메타데이터와 SHA, digest가 일치할 때만 `VERIFIED`이며 해당 SHA를 기록한다.
- DIRTY/UNKNOWN은 `revision: "UNVERIFIED"` 및 `revision_status: "UNVERIFIED"`로
  기록하고 `unverified_reason`을 `DIRTY_SOURCE`/`UNKNOWN_SOURCE`로 둔다.
- 조회할 수 없거나 메타데이터가 누락, 손상됐으면 `method: "UNAVAILABLE"`,
  `metadata: null`, `metadata_sha256: null`과 `INSTALLATION_UNAVAILABLE`,
  `METADATA_MISSING`, `METADATA_INVALID` 중 실제 사유를 기록한다. 잘못된 원문은 보관하지 않는다.
- 설치본의 조회 절차는 `cf-live-autofill-evaluation` 스킬을 따른다. HEAD, 버전 문자열,
  로컬 경로를 설치본 확인 근거로 대체하지 않는다.

재측정은 새 observations 파일을 입력하고 기존 artifact를 `--compare-to`로 전달한다.
평가 계약, 합성 프로필 version과 site 집합이 같을 때만 비교한다. 수치 차이는
metric별 numerator, denominator와 rate delta로 유지한다. source의 모든 비교 사이트가
양쪽 모두 측정됐고 서로 다른 VERIFIED revision일 때만 `revision_comparison.status`가
`COMPARABLE`이며 오입력률, 기존 값 훼손 증가 및 품질 하락을 `regressions`에 분리한다.
미확인 revision, 같은 revision 재실행 또는 미확정 사이트는 `HELD`와 정형 사유를
남기고 revision 기반 회귀를 확정하지 않는다. COMPARABLE도 인과관계 증명은 아니다.

```bash
.venv/bin/python harness/scripts/evaluate-generic-autofill.py \
  --ground-truth harness/fixtures/generic-autofill/ground-truth-v1.1.json \
  --observations /tmp/generic-autofill-observations.json \
  --compare-to /tmp/generic-autofill-baseline.json
```

## 지원서 사이트 저장

사이트 전체를 비공개 저장소에 저장할 때는
[`cf-site-snapshot-capture`](../.claude/skills/cf-site-snapshot-capture/SKILL.md) 스킬을 쓴다. 예:
`Aside에 띄운 지원서를 site-snapshots에 저장해줘.` 목록의 모든 값을 저장하고 빠짐 검사를 통과해야
끝난다.

## 실패 페이지 DOM 픽스처 수집

전용 [`cf-dom-snapshot-collection`](../.claude/skills/cf-dom-snapshot-collection/SKILL.md)
스킬로 시작한다. 예: `cf-dom-snapshot-collection으로 네이버 지원서의 자격증
취득일 실패 영역을 비식별 픽스처로 수집해줘.` 사람이 준비한 페이지와 지정한
최소 영역만 대상으로 하며, 실제 값이나 지원서 URL을 요청에 붙이지 않는다.

[비식별 DOM 스냅샷 수집 정책](policies/dom-snapshot-fixtures.md)은 사람이 지정한
실패 영역의 구조를 첫 출력 전에 정제하고, 공통 양식 텍스트 검토와 오프라인
재현을 거쳐 테스트 자산으로 등록하는 절차다. [검토 양식](templates/dom-snapshot-review.md)에
출처, 설치 revision 확인 여부, 제거·치환 종류, 구조 보존, 사람 검토와 재현 한계를 기록한다.

실사이트 평가 요청은 수집 승인이 아니다. 원본 DOM·실제 값·세션 정보는 임시
파일에도 보관하지 않는다. 실제 수집 자료와 합성 재현물을 구분하고, 샘플의
통과를 실사이트 성공률로 합산하지 않는다. 이 절차와 빈 양식 자체는 실제
샘플 수집 완료나 개인정보 검토 완료의 근거가 아니다.

## 스킬 정본과 사본

저장소 스킬의 정본은 `.claude/skills/`이고 Claude Code가 이 경로를 읽는다.
`.agents/skills/`는 Codex가 읽는 사본이며 정본과 상대 경로, 파일 내용이 모두 같아야
한다. 스킬은 정본에서만 고치고 아래 명령으로 사본에 반영한다.

```bash
.venv/bin/python harness/scripts/sync-skills.py
.venv/bin/python harness/scripts/validate-skill-mirror.py
```

`sync-skills.py`는 사본에 없거나 내용이 다른 파일만 정본에서 복사한다. 사본에만
있는 파일과 심볼릭 링크는 건드리지 않고 목록을 출력한 뒤 실패하므로 사람이
정리한다. `validate-skill-mirror.py`는 비교만 하며 `verify.py`가 함께 실행한다.
스킬 구조 검증과 라우팅 eval 검증은 정본을 검사한다.

## Project Issue 기획

`cf-project-issue-planning` 스킬은 사람이 만든 Project draft 하나의 제목을 `[영역] 작업명`으로 보정하고 repository Issue로 승격한 뒤 `status:planning`과 같은 item의 `In Progress`를 함께 적용한다. `[AI]`는 제품의 LLM, 모델, 프롬프트, 에이전트 기능 작업에 사용하고 `[Harness]`는 개발 하네스와 워크플로우 변경에 사용한다. `[Plan]`은 조사, 요구사항 정리, 문서 기획처럼 구현에 선행하는 작업에 사용한다. 기본값은 기획 산출물만 다루는 것이지만 처음 승인한 범위에 구현이 명시되어 있으면 같은 Issue에서 함께 진행할 수 있다. draft가 없으면 AI가 만들지 않고 사람 생성에서 멈춘다.

기획 중 대안을 비교한 장기 결정이 제품, 아키텍처, 보안, 데이터 또는 공용 워크플로우에 영향을 주면 ADR 대상으로 판단한다. Issue 계약에는 전체 ADR 초안과 예상 Issue raw 경로를 제안하고, `cf-issue-workflow`가 작업 중 지식 후보에 보존한다. raw 작성 직전 사람 승인 뒤 `llm-wiki/raw/issues/CF-<번호>/documents/adr/`에 기록해 같은 PR에 포함한다. 일반 조사 결과나 쉽게 되돌릴 수 있는 선택에는 ADR을 강제하지 않는다. 상태 전이를 재개할 때는 선택한 Python으로 `harness/scripts/plan-project-issue.py <snapshot 파일>`을 실행해 첫 미완료 action을 확인한다.

기획은 작업 유형에 맞는 설계 단계를 거친다. 작업 유형은 서버·데이터, 제품 기능, 하네스·워크플로, 버그 수정, 문서·조사이며 사람이 지정하지 않으면 AI가 분류한다. 유형별 단계, 필수 정보, 검토 질문, 사람 대기 지점은 `harness/policies/design-stages.md`가 확정본이고 `harness/lib/design_stages.py`가 같은 표를 코드로 둔다. 단계별 작성 기준은 `cf-design-stages` 스킬의 참고 문서에 있고, 단계 검토는 `cf-design-stage-review` 스킬이 한다.

서버·데이터, 제품 기능, 하네스·워크플로는 1~6단계를 게시한 뒤 PRD·HLD 확정을, LLD와 배포 전 정할 것을 게시한 뒤 LLD 확정을 받는다. 버그 수정과 문서·조사는 LLD 확정 한 번이다. 승인 digest는 선택한 Python으로 `harness/scripts/digest-issue-contract.py --scope design|contract <Issue JSON>`을 실행해 계산한다.

AI가 Issue 계약 초안을 GitHub에 게시하면 사람이 원격 제목과 본문을 수정하고 재개할 때까지 planning 상태로 멈춘다. 재개하면 사용자 변경을 덮어쓰지 않고 원격 계약을 검증한다. 사용자가 승인한 원격 본문의 SHA-256 digest와 ready 직전 최신 digest가 같은 경우에만 `status:ready`로 전환한다. 확정된 Issue 구현은 `cf-issue-workflow` 스킬이 이어받는다. 이 스킬은 검증과 코드 리뷰를 마치면 사람을 기다리지 않고 Draft PR을 게시하고, 결과 확인에서 한 번 멈춘다. 사람이 지식 후보를 승인하고 코드 이해 질문에 답하거나 skip하면 지식을 반영하고, 원격 PR을 검증한 경우에만 review 상태로 전환한다. Issue label과 Project Status의 대응, 브랜치와 PR 연결 계약은 `llm-wiki/wiki/topics/issue-development-workflow.md`에서 확인한다.

전체 흐름은 `cf-issue-lifecycle`이 기획, 구현, 결과 확인 대기, 사람 머지 대기와 `cf-post-merge-cleanup`을 연결한다. 재개할 때는 GitHub Issue와 PR 상태, worktree 체크포인트를 실제 Git 상태와 대조하고 첫 미완료 단계부터 진행한다. 공용 흐름은 Orca와 개인 플러그인에 의존하지 않는다.

Issue와 PR 본문은 각각 선택한 `.github/ISSUE_TEMPLATE/*.yml`과 `.github/pull_request_template.md`를 원본으로 `render-template-body.py`가 OS 임시 UTF-8 Markdown 파일에 만든다. PR 템플릿의 HTML 주석 안내와 접힌 검증 기록은 유지하고 답변 표식만 실제 내용으로 바꾼다. 검증 기록에는 자동 검증, 수동 검증과 함께 인수 조건별 근거, LLD와 달라진 점, 배포 전 정할 것을 적는다. 뒤의 세 항목은 `harness/lib/design_stages.py`의 기준 번호보다 큰 Issue의 PR에만 요구하고, 기준 번호 이하 Issue는 렌더러가 해당 없음으로 채운다. GitHub CLI에는 `--body-file`로 전달하고 원격 본문을 다시 읽어 독립 계약 검증기로 확인한다. Draft PR 생성 시 연결 Issue의 `type:*`, `frontend-change`, `backend-change`, `infra-change`, `harness-change`만 PR에 적용하고 `status:*`는 제외한다. 생성된 원격 PR에서 기대 라벨을 다시 검증한 뒤에만 Draft PR 완료 근거를 기록한다.

## worktree 워크플로우 체크포인트

`cf-issue-workflow`는 계획 확인, 구현, 검증, Draft PR 생성, 결과 확인, 지식 반영 전에 상태와 시작 HEAD를 기록한다. 새 체크포인트는 schema 4이고 단계 순서는 `plan`, `implementation`, `verification`, `draft_pr`, `result_check`, `knowledge`다. 이미 진행 중이던 schema 3 체크포인트는 기존 순서 `plan`, `implementation`, `knowledge`, `verification`, `understanding`, `draft_pr`로 끝낸다. 저장 위치는 다음 명령이 반환하는 worktree 전용 Git 디렉터리이며 Git 추적 파일이 아니다.

```bash
git rev-parse --git-path cf-workflow/checkpoint.json
git rev-parse --git-path cf-workflow/plan.md
```

새 작업은 체크포인트를 초기화하고, 각 단계는 시작 전에 `resume`, 완료 뒤 실제 근거와 함께 `complete`를 호출한다.

```bash
.venv/bin/python harness/scripts/manage-workflow-checkpoint.py --cwd . init 34
.venv/bin/python harness/scripts/manage-workflow-checkpoint.py --cwd . resume implementation
.venv/bin/python harness/scripts/manage-workflow-checkpoint.py --cwd . complete implementation --evidence commit=<현재 HEAD>
.venv/bin/python harness/scripts/manage-workflow-checkpoint.py --cwd . complete verification --evidence command=<전체 검증 명령> --evidence result=passed --evidence code_review=passed --evidence backend_convention=not_applicable
.venv/bin/python harness/scripts/manage-workflow-checkpoint.py --cwd . replace-candidates --candidate '<확정 후보>'
.venv/bin/python harness/scripts/manage-workflow-checkpoint.py --cwd . approve-knowledge <후보 digest>
```

재개 시에는 GitHub에서 확인한 Issue 번호, Draft PR 번호와 head OID를 OS 임시 JSON snapshot에 넣고 다음 명령으로 첫 미완료 단계를 확인한다.

```bash
.venv/bin/python harness/scripts/plan-issue-delivery.py --cwd . <snapshot 파일>
```

체크포인트가 없거나 손상됐거나 현재 Issue와 브랜치가 다르면 자동으로 진행하지 않는다. schema 4의 검증 완료 근거에는 `code_review`(`passed`, `reported`)와 `backend_convention`(`passed`, `reported`, `not_applicable`)이 필요하다. 기준 브랜치 이후 `backend/` 아래 Java 파일이 바뀌었는데 `backend_convention=not_applicable`이면 planner가 검증으로 되돌린다. 현재 HEAD의 검증 완료 근거가 없거나 worktree가 깨끗하지 않으면 PreToolUse 훅이 `gh pr create`를 차단한다.

Draft PR 뒤의 결과 확인에서 후보 전체 또는 `No reusable knowledge`를 사람에게 한 번에 제시하고 승인 digest를 기록해야 한다. 후보가 바뀌면 승인이 무효화된다. 승인이 없거나 현재 HEAD가 검증한 HEAD와 다르면 `result_check`를 완료할 수 없다. `knowledge`는 결과 확인에서 승인한 후보의 digest로만 완료할 수 있고, 지식 커밋 뒤에는 전체 검증을 다시 실행한 근거가 필요하다. 결과 확인 뒤 `llm-wiki/` 밖의 파일이 바뀌면 planner가 검증으로 되돌린다. schema 3 체크포인트는 지식 판정과 코드 이해 확인이 끝나야 훅이 PR 생성을 허용한다. 다른 질문과 읽기 작업은 차단하지 않으며, 환경변수와 `MEMORY.md`는 완료 상태의 기준으로 사용하지 않는다.

## 강제 지점

| 지점 | 검사 |
|---|---|
| Codex `PreToolUse` | 삭제, 시크릿, 마이그레이션, 배포, 장기 브랜치 수정, 검증되지 않은 HEAD의 PR 생성 차단. schema 3 체크포인트는 지식 미확정과 이해 미확인도 차단 |
| `commit-msg` | 커밋 type, 한글 설명, scope 미사용, Breaking Change |
| `pre-commit` | 빠른 하네스 테스트, 스테이지된 공백 오류 |
| `pre-push` | 전체 하네스 검증 |
| GitHub Actions | Issue, PR, 브랜치, 공유 파일, 품질 계약 |
| GitHub Ruleset | PR 필수화, 필수 검사, 사람 승인, force push 금지 |

로컬 훅은 우회할 수 있으므로 최종 강제 경계는 GitHub Actions와 Ruleset이다.

## 문제 해결

- 선택한 Python으로 `harness/scripts/doctor.py`를 실행해 필수 명령, 파일, Git 훅 경로를 확인한다.
- 선택한 Python으로 `harness/scripts/diagnose-project-access.py`를 실행해 GitHub CLI 인증과 Project 접근을 안전하게 진단한다. Project 좌표는 `harness/project.json`에서 관리한다.
- Codex 훅이 실행되지 않으면 프로젝트를 신뢰했는지 확인하고 `/hooks`에서 훅을 검토한다.
- 일반 작업과 hotfix에서 공유 하네스 파일을 바꾸면 PR의 `harness-change` 라벨과 같은 라벨을 가진 연결 Issue, 다른 팀원 리뷰가 필요하다.
- 브랜치 계약이 허용하는 릴리스, main 동기화, revert 시스템 PR은 공유 파일 검사에서 Issue 연결을 요구하지 않는다. 실제 head/base 정보가 없거나 브랜치 흐름이 잘못되면 검사를 통과할 수 없다.
- 릴리스 생성 본문도 현재 PR 템플릿의 여섯 섹션과 접힌 검증 기록을 따른다. 시스템 PR에는 Issue 종료 참조를 넣지 않고, 아직 수행하지 않은 검증은 미완료로 기록한다.
- 서버 설정은 `policies/github-setup.md`와 `policies/github-ruleset.md`의 체크리스트를 따른다.
