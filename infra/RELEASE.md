# 릴리스·작업 브랜치 유지와 정리

`release/*`는 main 병합 이후에도 운영 배포와 develop 동기화가 끝날 때까지 유지한다.
release → main과 release → develop은 기존 규약대로 **Merge Commit**을 사용한다.

## 관리자가 적용할 설정

Settings → General → Pull Requests에서 **Automatically delete head branches**를
해제한다. 저장소 전체 설정이므로 GitHub는 어떤 head 브랜치도 자동 삭제하지 않는다.
병합된 작업 브랜치는 아래 [작업 브랜치 정리](#작업-브랜치-정리)의 워크플로가 삭제한다.

읽기 전용 확인:

```sh
gh api repos/woowacourse-teams/2026-career-form --jq .delete_branch_on_merge
```

결과가 `false`여야 한다. 이 문서를 추가하는 PR만으로 원격 설정이 바뀌지는 않는다.
설정 해제는 다음 release → main 병합 전에 적용한다.

main/develop 삭제 금지와 기존 PR 보호는 유지한다. release 또는 작업 브랜치 삭제를
차단하는 Ruleset이 있다면 관리자가 두 정리 워크플로의 삭제 권한을 함께 확인한다. 삭제 거절을 숨기거나
이 작업에서 보호 규칙을 일괄 해제하지 않는다.

## 두 Actions 실행 경계

1. 사람이 release → main PR을 병합하면 `deploy-production.yml`이 실행된다.
2. 운영 배포 성공 후 `release-success`가 버전 태그를 처리하고 원래 release SHA를
   최신 develop 이력과 비교한다.
   - 미반영 커밋이 있으면 release → develop PR을 만든 뒤 실행을 끝낸다.
     동일한 열린 PR이 있으면 중복 생성하지 않는다.
   - 이미 반영됐다면 PR을 만들지 않고 release를 자동 삭제한 뒤 끝낸다.
3. 동기화 PR이 생성된 경우, 사람이 이를 병합하면 별도 실행인
   `complete-release-sync.yml`이 release를 자동 삭제한다.
   병합 없이 닫힌 PR, main 대상 PR, 외부 저장소의 head는 정리하지 않는다.

두 삭제 경로는 현재 원격 SHA가 검증한 SHA와 같을 때만 동작한다. Git의 명시적
`--force-with-lease=<ref>:<sha>` 조건을 **삭제 refspec**과 함께 사용하므로,
확인 이후 새 커밋이 올라와도 서버가 삭제를 거절한다. 브랜치 이력을 덮어쓰지 않는다.

## 작업 브랜치 정리

`cleanup-merged-branch.yml`은 같은 저장소의 PR이 **병합**됐을 때만 head 브랜치를 삭제한다.

| head | base |
|---|---|
| `CF-<번호>` | `develop` 또는 `release/<MAJOR.MINOR.PATCH>` |
| `hotfix/CF-<번호>` | `main` |
| `revert/<7~40자리 소문자 SHA>` | `main` |

- `main`, `develop`, `release/*` head는 어떤 경우에도 삭제하지 않는다. release 정리는 위 두 경로가 담당한다.
- 병합 없이 닫힌 PR, fork head, 표에 없는 쌍은 `skipped`로 끝나며 사람이 정리한다.
- 같은 head로 열린 PR이 있으면 `skipped`로 끝난다. 열린 PR 조회에 실패하면 삭제하지 않고 실패한다.
- 삭제는 release와 같은 SHA 확인과 명시적 lease를 사용한다. 병합 뒤 push된 커밋은 보존하고 실패한다.
- 병합된 PR의 head는 PR 페이지의 **Restore branch**로 복원할 수 있다.

## 오류와 재실행

- 배포 실패·취소·건너뜀: 배포 후 정리를 실행하지 않는다.
- 미반영 커밋이 있는데 release가 없음: 자동 삭제 설정과 원래 release SHA를 안내하고
  실패한다. 새 브랜치를 임의로 만들지 않는다.
- 원격 release SHA가 달라짐: 새 변경을 보존하고 실패한다. 운영자가 추가 커밋의
  배포·동기화 필요 여부를 확인한다.
- 이미 삭제됨: 동기화 PR 완료 경로는 성공한다. 배포 후 경로는 해당 SHA가 develop에
  포함된 사실까지 확인해야 성공한다.
- 원격 접근, fetch, 권한, push 오류: 실패로 드러낸다. 브랜치 부재로 간주하지 않는다.

내용만 같은 squash/cherry-pick은 커밋 포함 관계로 판정하지 않는다. 동기화는 Merge
Commit 규약을 따른다. 버전 태그와 운영 배포 결과는 동기화 PR 생성 실패와 구분한다.

## 지금 버전을 다시 배포하기

서버를 새로 만들었거나 배포 순서가 뒤집혔을 때 Actions에서 **Run workflow**로 실행한다.
코드를 바꾸지 않으며, 버전 태그, 동기화 PR, 되돌리는 PR을 만들지 않는다.

| 워크플로 | 브랜치 | 배포하는 것 |
|---|---|---|
| `개발 환경 배포` | `develop` | 지금 `develop`을 새로 빌드한 이미지 |
| `운영 환경 배포` | `main` | 지금 `main`. 마지막 병합이 release면 그때 올린 이미지, 아니면 새로 빌드한 이미지 |

다른 브랜치를 고르면 배포하지 않는다. 배포하다 실패하면 서버는 이전 이미지로 돌아간다.

`운영 환경 배포`를 손으로 실행하지 않는 경우:

- **서버만 직전 버전으로 되돌린 뒤.** 지금 `main`, 곧 방금 되돌린 버전이 다시 나간다. 고친
  버전을 `main`에 병합하면 풀린다.
- **배포에 실패한 변경이 `main`에 남아 있을 때.** 그 변경을 다시 배포하게 된다. 새로 만든
  서버에는 돌아갈 이미지도 없다. 되돌리는 PR을 먼저 병합한다.

## 운영을 직전 버전으로 되돌리기

배포는 성공했지만 동작이 잘못됐을 때, 직전 `운영 환경 배포` 실행을 열어 `deploy` job만 다시
실행한다. GitHub에서 지난 실행을 다시 돌리는 것은 30일까지만 된다. 30일을 넘겼으면 되돌리는
변경을 `hotfix/CF-*`로 낸다. `v<버전>` 태그는 남으므로 고친 버전은 다음 번호를 쓴다.

## 과거 실패 건과 적용 확인

실행 `36817879399`의 운영 배포와 `v1.0.0` 생성은 성공했다. 운영자는 PR #136의 원래
release head SHA와 최신 develop을 비교해 동기화 필요 여부를 판단한다. 필요한 경우에만
그 SHA에서 release 브랜치를 복원하고 동기화 PR을 처리한다. 배포 재실행을 기본 복구로
사용하지 않는다. 기존 실행을 재실행하면 당시 워크플로가 사용되므로 이번 코드가
자동으로 적용되지 않는다.

운영자가 다음 릴리스에서 main 병합 후 release 유지, 필요한 동기화 PR 생성,
develop 병합 후 삭제 또는 이미 반영된 경우 PR 없는 삭제를 확인한다.
실제 설정 변경·배포·승인·병합·수동 복구는 사람이 수행한다.
