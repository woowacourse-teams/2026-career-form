# 배포 Runbook

> Topic: deployment-runbook
> Status: Current
> Current: [CF-551 명시적 폴백과 서킷 브레이커](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)
> History: [근거 1](../../raw/issues/CF-41/documents/docs/operations/deployment-runbook.md); [CF-327 운영 배포 파이프라인 근거](../../raw/issues/CF-327/documents/deployment-pipeline.md); [CF-323 릴리스 시작 기준 커밋 선택](../../raw/issues/CF-323/documents/start-release-base-commit.md); [CF-333 정책 활성 버전과 배포 뒤 전환](../../raw/issues/CF-333/documents/policy-active-version-and-deploy.md); [CF-337 정책 활성 버전은 배포 커밋의 seed를 따른다](../../raw/issues/CF-337/documents/policy-active-version-follows-seed.md); [CF-350 릴리스 점검표의 운영 알림 토글 결정](../../raw/issues/CF-350/documents/release-checklist-notification-toggle.md); [CF-527 백엔드 배포 컨테이너 재시작 정책](../../raw/issues/CF-527/documents/backend-restart-policy.md); [CF-537 AI 호출 모듈과 자동 구성 스타터](../../raw/issues/CF-537/documents/ai-module-split.md); [CF-558 스테이징 서버 없는 배포 흐름](../../raw/issues/CF-558/documents/release-without-staging.md); [CF-551 명시적 폴백과 서킷 브레이커](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)
> Updated: 2026-12-20

## 현재 상태

스테이징 서버 없이 `release/*` 브랜치로 운영에 내보낸다. 결정과 대안은 [ADR 558](../../raw/issues/CF-558/documents/adr/558-release-without-staging.md), 순서와 조건은 [CF-558 근거](../../raw/issues/CF-558/documents/release-without-staging.md)를 따르고, 나머지 파이프라인은 [CF-327 근거](../../raw/issues/CF-327/documents/deployment-pipeline.md)를 따른다. 운영 배포의 정본은 `.github/workflows/deploy-production.yml`과 `infra/scripts/*`의 구현이다. main push는 head ref로 분류한다. `release/<ver>`는 PR head tree와 main merge tree가 같아야 하고 `릴리스 이미지 준비`(`release-image.yml`)가 push한 `<image>:<head sha>`의 digest를 재빌드 없이 재사용하며, 그 tag가 없으면 실패한다. 성공하면 annotated `v<ver>` tag를 만들고 release head가 develop 조상이 아니면 `[Release] <ver> 개발선 동기화` PR을 만든다. `hotfix/CF-*`는 main sha로 새 ARM64 이미지를 빌드해 직접 배포하고 main→develop(활성 release가 있으면 main→release) PR을 만들며 tag는 만들지 않는다. 대상 브랜치에 합칠 커밋이 없으면 PR을 만들지 않고 성공으로 끝낸다. `revert/*` 병합은 image·deploy를 skip해 재배포하지 않는다. `deploy.sh`는 current-digest로 자동 rollback한 뒤에도 exit 1이라 `revert/<main-sha>` Draft PR이 생성되고, rollback 실패는 로그 문자열로만 구분된다.

`개발 환경 배포`와 `운영 환경 배포`는 손으로도 실행할 수 있고 각각 지금 `develop`과 `main`을 배포한다. 운영을 손으로 실행하면 마지막 병합이 되돌림이어도 빌드하고 배포하며, 되돌리는 PR, tag, release 정리, 동기화 PR을 만들지 않는다. 직전 버전으로 되돌릴 때는 직전 운영 배포 실행의 `deploy` job만 다시 실행한다(30일까지). 되돌린 뒤에는 손으로 실행하지 않는다. 지금 `main`, 곧 되돌린 버전이 다시 나간다.

Start release는 선택 입력 `ref`를 비우면 `develop` HEAD를, 채우면 `develop` 이력 안의 커밋 SHA를 release 기준으로 사용하고 기준 출처와 전체 SHA를 릴리스 Draft PR 본문에 기록한다. develop 조상이 아닌 커밋, 모호한 짧은 SHA, SHA가 아닌 값은 브랜치 생성 전에 거부한다. QA가 끝난 뒤 develop이 앞서 나가도 QA를 거친 커밋으로 release 후보를 고정할 수 있다([CF-323 근거](../../raw/issues/CF-323/documents/start-release-base-commit.md)).

릴리스 절차는 개발 서버에서 확인 → 릴리스 시작 workflow → Draft PR과 이미지 준비 → Ready·승인·Merge Commit → digest 확인 → tag·동기화 PR 순서다. 확인은 release를 만들기 전에 개발 서버에서 하고, 고칠 것은 release 브랜치가 아니라 `develop`에서 고쳐 release를 다시 만든다. 병합 전에 개발 서버에 배포된 커밋이 backend, Compose 파일, `deploy.sh`의 마지막 변경을 담고 있는지, `릴리스 이미지 준비`가 성공했는지, `origin/main`의 모든 커밋이 release에 포함됐는지, 서버 4대의 설정이 저장소와 같은지([공용 모니터링 시스템](monitoring-system.md)의 비교 명령), 운영 설정에 새 필수값이 없는지와 알림 토글을 켤지, 확장 보급이 끝났는지 확인한다. 병합은 Merge Commit만 쓴다. 병합 후에는 digest 일치, `v<ver>` tag, 동기화 PR Merge Commit, 스토어 확장으로 운영 스모크를 확인한다. 최초 배포, 진단 명령, DB host 점검은 CF-41 근거를 따른다.

확장 프로그램 릴리스는 [확장 프로그램 릴리스](extension-release.md), 확장과 백엔드의 배포 순서는 [확장·백엔드 호환 배포](release-compatibility.md), 설정 레버는 [CI/CD 설정](cicd-setup.md)을 따른다. 배포, 확장 게시, revert 승인과 수동 복구는 사람이 수행한다.

## 정책 활성 버전은 배포 커밋의 seed를 따른다 (2026-10-24)

정책 활성 버전은 회사 문서의 `activePolicyVersion`에 있고, 정본은 DB가 아니라 배포 커밋의 seed다. CF-337부터 기동 seeder는 정책 문서를 insert-only로 먼저 넣은 뒤 회사 문서의 활성 버전을 seed 값과 같게 맞춘다(올림·내림 모두, 같으면 쓰기 없음, 프로필 무관). 배포 워크플로우가 develop→개발, main→운영으로 나뉘어 있으므로 각 환경은 자기 배포 커밋의 버전을 주고, develop이 앞서 가도 운영은 다음 릴리스까지 머물며, 롤백 재배포 시 함께 되돌아간다. 운영 배포 승인이 전환 승인이고 수동 Mongo 전환 절차는 폐기한다. 사람이 DB에서 바꾼 값은 다음 기동에서 되돌아간다. 릴리스 점검의 4값 대조(배포 커밋, seed 버전, DB 버전, API 응답) 중 seed·DB 버전은 `GET /api/v1/policy-versions`의 `inSync`로 읽고, `inSync: false`가 남으면 기동 로그의 `POLICY_ACTIVE_VERSION … missing-policy`를 찾는다. 정책 내용을 바꾸면 버전 번호를 올리고 seed에는 활성 버전의 정책 문서를 항상 포함한다. CF-333까지의 수동 전환 경위는 [CF-333 근거](../../raw/issues/CF-333/documents/policy-active-version-and-deploy.md)에 있다. 근거는 [CF-337 정책 활성 버전은 배포 커밋의 seed를 따른다](../../raw/issues/CF-337/documents/policy-active-version-follows-seed.md)를 따른다.

## 릴리스 점검표의 운영 알림 토글 결정 (2026-10-26)

병합 전 점검의 "운영 설정에 새 필수값이 없는지"와 함께 "이번 릴리스에서 운영 알림 토글(`CAREER_FORM_NOTIFICATION_ENABLED`)을 켤지, 켠다면 production 시크릿 3개(`CAREER_FORM_PUSH_VAPID_PUBLIC_KEY`, `CAREER_FORM_PUSH_VAPID_PRIVATE_KEY`, `CAREER_FORM_PUSH_VAPID_SUBJECT`) 등록과 개발 서버의 종단 확인을 마쳤는지"를 확인한다. 개발 서버의 확인 순서는 시크릿 등록 → 개발 배포 → health → `CAREER_FORM_NOTIFICATION_ENABLED=true`로 바꿔 재배포 → 개발 서버용으로 빌드한 확장의 종단 확인이다. 알림 항목은 `deploy.sh` 필수값이 아니고 compose 기본값이 있어 등록하지 않아도 배포는 종전과 같다. 운영 토글은 릴리스 승인 시 사람이 결정하며, Environment 값은 배포 시점에 읽히므로 main 병합 배포가 있어야 컨테이너에 전달된다. VAPID 키 회전은 기존 구독 전부를 무효로 만들어 확장이 재구독해야 하므로 유출 의심 시에만 공지 뒤 수행한다. 절차의 Wiki 밖 정본은 [Web Push VAPID 키와 알림 기능 배포 설정](../../../infra/WEB_PUSH_VAPID.md)이고 근거는 [CF-350 릴리스 점검표의 운영 알림 토글 결정](../../raw/issues/CF-350/documents/release-checklist-notification-toggle.md)을 따른다.

## 백엔드 배포 컨테이너 재시작 정책 (2026-12-02)

`deploy.sh`로 만든 백엔드 컨테이너의 재시작 정책은 `unless-stopped`이고 배포 overlay `infra/compose.deploy.yaml`에만 둔다. 루트 `compose.yaml`은 로컬 개발 조합(`scripts/local.py`)도 쓰므로 넣지 않으며, `infra/tests/test_compose_contract.py`가 배포 조합의 값과 로컬 조합의 부재를 함께 고정한다. `on-failure`는 데몬 재시작 때 컨테이너를 되살리지 않고 `always`는 일부러 멈춘 컨테이너도 재부팅 뒤 다시 띄우므로, 다른 상주 서비스(모니터링, 앱 서버 Alloy, MongoDB)와 같은 값을 골랐다. 점검 중 `docker stop`으로 멈춘 백엔드는 재부팅 뒤에도 꺼져 있으니 점검 뒤 `docker start`가 필요하다. 정책은 환경마다 다음 배포에서 컨테이너가 다시 만들어질 때 적용되고(development는 develop 병합, production은 main 병합, 또는 손 실행), 즉시 적용은 사람이 `docker update --restart unless-stopped <컨테이너>`로 하고 `docker inspect`의 `HostConfig.RestartPolicy.Name`으로 확인한다. 근거는 [CF-527 백엔드 배포 컨테이너 재시작 정책](../../raw/issues/CF-527/documents/backend-restart-policy.md)을 따른다.

## 개발 배포의 공급자 코드 지문 (2026-12-07)

개발 배포 workflow는 `CAREER_FORM_ADAPTER_DIGEST`를 `git rev-parse HEAD:backend/src/main/java/com/careerform/ai`(AI 호출 코드 트리 해시)로 채우고, 값이 비면 배포를 실패시킨다. 자동 평가 기록의 공급자 지문이 이 값이다. #530 이후 지문 경로가 사라져 빈 값으로 배포되던 것을 CF-537에서 고쳤고, CF-551에서 코드 위치를 따라 경로를 바꿨다. AI 호출 코드를 옮기면 이 경로도 함께 고친다. 서킷과 폴백 조립은 `formanalysis/ai`에 있어 이 지문에 들어가지 않는다([CF-537 근거](../../raw/issues/CF-537/documents/ai-module-split.md), [CF-551 근거](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)).

## 폴백 스위치 (2026-12-16)

JEV 장애 때 Perplexity Decider로 넘기는 폴백은 GitHub Environment 변수 `CAREER_FORM_ANALYSIS_FALLBACK_ENABLED`로 켠다. 개발 배포만 이 값을 전달하고, 값이 없으면 꺼진다. 켜려면 `PERPLEXITY_API_KEY`가 있어야 하고 없으면 기동하지 않는다. 운영은 Perplexity의 데이터 보관·학습 정책을 사람이 확인하기 전까지 전달하지 않는다. 끄려면 변수를 끄고 배포 워크플로를 다시 실행한다. 응답 제한 2초, 재시도, JEV 서킷은 스위치와 상관없이 모든 환경에 적용된다.

응답 제한, 시도 횟수, 느린 호출 기준, 서킷 최소 건수, 전체 시한 세 개는 두 배포 워크플로(개발, 운영)가 GitHub Environment 변수로 전달한다. 평소에는 등록하지 않고 기본값을 쓰며, 다르게 할 환경에만 등록하고 다시 배포한다. JEV 응답 제한을 이전 값 8초로 되돌릴 때는 전체 시한도 함께 올린다. 폴백을 끈 환경은 8초 이상, 켠 환경은 11초 이상이 아니면 서버가 뜨지 않는다. 변수 이름과 기본값은 `backend/docs/analysis-providers.md`에 있다([CF-551 근거](../../raw/issues/CF-551/documents/adr/551-explicit-provider-fallback.md)).

## 변경 이유

CF-41 Runbook은 workflow가 완성되기 전 설계 기준으로 쓰여 hotfix 무태그, revert 무배포, staging digest 조회 실패 조건, tree 일치 검사의 전제(main⊆release)가 빠져 있었고 2026-08-22 이후 갱신되지 않았다. 1.4.0 릴리스 준비에서 workflow 11개와 스크립트를 대조해 구현 기준으로 정정하고 릴리스 점검표를 추가했다. CF-323에서 Start release에 기준 커밋 선택을 추가했고 기본값은 develop HEAD로 유지했다. CF-337에서 seeder가 활성 버전을 배포 커밋의 seed에 맞추게 되어 운영 수동 전환 절차를 폐기했다. CF-350에서 Web Push 알림 토글과 VAPID 시크릿이 배포 설정에 추가되어 운영 활성화 결정을 점검표에 넣었다. CF-527에서 2026-12-02 재부팅 때 백엔드 컨테이너가 재시작 정책 `no`로 꺼진 채 남아 수동 기동한 일을 계기로 배포 overlay에 `unless-stopped`를 넣었다. CF-558에서 2026-12-19 서버 이전 때 스테이징 서버를 만들지 않아 확인 장소를 개발 서버로 바꾸고, 새 서버에 바로 배포할 수 있게 손 실행을 더했다.

## 관련 지식

- [확장 프로그램 릴리스](extension-release.md)
- [확장·백엔드 호환 배포](release-compatibility.md)
- [CI/CD 설정](cicd-setup.md)
- [릴리스 브랜치 유지와 정리](release-branch-lifecycle.md)
- [앱 서버 접속과 OS 보안 업데이트](app-host-maintenance.md)
- [시스템 PR 공유 파일 검사와 릴리스 본문 계약](release-pr-contract.md)
- Wiki 밖 정본: [브랜치와 환경](../../../harness/policies/environments.md), [GitHub Ruleset](../../../harness/policies/github-ruleset.md), [GitHub 설정 체크리스트](../../../harness/policies/github-setup.md), [릴리스 브랜치 유지와 정리 운영 안내](../../../infra/RELEASE.md), [서버를 다시 만드는 순서](../../../infra/REBUILD.md), [Web Push VAPID 키와 알림 기능 배포 설정](../../../infra/WEB_PUSH_VAPID.md). 서술이 workflow와 다르면 workflow가 정본이며 파일 수정은 해당 보호 영역의 별도 Issue로 다룬다.
