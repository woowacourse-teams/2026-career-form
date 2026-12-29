# 스테이징 서버 없는 배포 흐름

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

[승인 후보 스냅샷](approved-candidates.md)의 후보 1~3이다. 결정과 검토한 대안은 [ADR 558](adr/558-release-without-staging.md)을 따른다. 배포의 정본은 `.github/workflows/`와 `infra/scripts/`의 구현이다. 아래에 없는 내용(정책 활성 버전, 알림 토글, 컨테이너 재시작 정책, 공급자 코드 지문)은 바뀌지 않았고 이전 근거를 따른다.

## 운영에 내보내는 순서 (후보 1)

1. release를 만들기 전에 GitHub의 개발 배포 기록에서 가장 최근에 배포된 커밋을 본다. `backend/`, Compose 파일, `deploy.sh`를 마지막으로 바꾼 커밋이거나 그 뒤의 커밋이어야 한다. 아니면 `개발 환경 배포`를 손으로 실행한다.
2. 개발 서버에서 동작을 확인한다.
3. `릴리스 시작`을 실행한다. `release/<버전>`과 Draft PR이 생기고 `릴리스 이미지 준비`(`release-image.yml`)가 백엔드를 검증해 이미지를 release 커밋 태그로 Docker Hub에 올린다. 서버에는 배포하지 않는다.
4. 고칠 것이 있으면 release 브랜치가 아니라 `develop`에서 고쳐 1번부터 다시 한다. release PR을 닫고 release 브랜치를 지운 뒤 같은 버전으로 `릴리스 시작`을 다시 실행한다.
5. PR 검사와 `릴리스 이미지 준비`가 끝나면 승인받고 Merge Commit으로 `main`에 병합한다. 운영 배포는 release 커밋 태그로 digest를 찾아 새로 빌드하지 않고 쓴다.

운영에 나가는 이미지는 운영 서버에서 처음 실행된다. 개발 서버에서 확인한 이미지와는 따로 빌드한 것이다.

## 손으로 실행 (후보 2)

| 워크플로 | 브랜치 | 배포하는 것 |
|---|---|---|
| `개발 환경 배포` | `develop` | 지금 `develop`을 새로 빌드한 이미지 |
| `운영 환경 배포` | `main` | 마지막 병합이 release면 그때 올린 이미지, hotfix나 되돌림이면 새로 빌드한 이미지 |

- 운영을 손으로 실행하면 되돌리는 PR, 버전 태그와 release 정리, hotfix 동기화 PR, 되돌림 확인 job을 건너뛴다(`github.event_name == 'push'` 조건). 건너뛰지 않으면 손 실행이 실패했을 때 `main`의 마지막 병합을 되돌리는 PR이 생긴다.
- 손 실행 이벤트에는 병합 커밋(`after`)이 없어 `classify-main-merge.py`가 실행한 커밋을 인자로 받는다.
- 서버만 직전 버전으로 되돌린 뒤에는 손으로 실행하지 않는다. 지금 `main`, 곧 되돌린 버전이 다시 나간다.
- 직전 버전으로 되돌릴 때는 직전 `운영 환경 배포` 실행의 `deploy` job만 다시 실행한다. GitHub에서 지난 실행을 다시 돌리는 것은 30일까지만 된다. 넘겼으면 되돌리는 변경을 `hotfix/CF-*`로 낸다.

## 동기화 PR (후보 3)

hotfix 뒤의 동기화 PR은 대상 브랜치에 없는 커밋이 있을 때만 만든다. GitHub 비교 API(`compare/<대상 브랜치>...main`)의 `ahead_by`가 0이면 만들지 않고 성공으로 끝낸다. 2026-12-19에 배포를 다시 실행했을 때 합칠 커밋이 없는데 PR을 만들려다 실패한 것이 이유다.

## 확인한 것과 남은 것

조건과 건너뛰는 job은 `infra/tests/test_workflow_contract.py`, `test_release_metadata.py`, `test_release_sync.py`가 확인한다. 실제 release 이미지 준비, 운영 배포와 손 실행은 2026-12-20 기준으로 아직 하지 않았고, 첫 운영 반영에서 사람이 확인한다.
