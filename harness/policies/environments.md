# 브랜치와 환경

## 하네스 실행 환경

하네스, Git 훅, Codex 에이전트 검증은 WSL/Linux를 공식 실행 환경으로 사용한다. Windows 사용자는 WSL 내부 파일시스템의 `/home/...` clone에서 WSL `git`, `python3`, `.venv/bin/python`을 사용한다. Windows PowerShell 직접 실행과 Windows 파일시스템의 `/mnt/<drive>/...` clone은 지원 대상이 아니다.

Codex는 WSL 내부 Node.js로 설치한 실행기만 사용한다. `command -v codex`가 `/mnt/<drive>/...`를 가리키면 Windows 설치가 섞인 상태이므로 하네스 검증을 시작하지 않는다.

로컬과 Linux CI는 각각 `python3 harness/scripts/ensure-environment.py`와 `python3 harness/scripts/verify.py`를 같은 검증 진입점으로 사용한다.

| 기준 | 개발 서버 | 운영 서버 |
|---|---|---|
| 소스 | `develop` | `hotfix/CF-*`, `main` |
| 목적 | 작업·통합 검증, 운영에 내보내기 전 확인 | 사용자 서비스 |
| AI 배포 | 금지 | 금지 |

`release/<MAJOR.MINOR.PATCH>`는 서버에 배포하지 않는다. `릴리스 이미지 준비`가 운영에 쓸
이미지를 Docker Hub에 올리고, 확인하는 동안 `develop`에 들어온 변경이 함께 나가지 않게 막는다.

`릴리스 시작`은 활성 release 브랜치 하나를 만든다. 선택 입력 `ref`를 비우면 현재
`develop` HEAD를, 채우면 `develop` 이력 안의 커밋 SHA를 기준으로 하며 기준 전체 SHA를
릴리스 Draft PR 본문에 기록한다. 이후 `develop` 개발은 계속 진행한다. 승인된 release는
`main`과 `develop`에 Merge Commit으로 병합한다.

운영에 내보내는 순서:

1. release를 만들기 전에 GitHub의 개발 배포 기록에서 가장 최근에 배포된 커밋을 본다.
   `backend/`, Compose 파일, `deploy.sh`를 마지막으로 바꾼 커밋이거나 그 뒤의 커밋이어야
   한다. 아니면 `개발 환경 배포`를 손으로 실행한다.
2. 개발 서버에서 동작을 확인한다.
3. 고칠 것이 있으면 `develop`에서 고쳐 1번부터 다시 한다. release PR을 이미 만들었으면 닫고,
   release 브랜치를 지운 뒤 같은 버전으로 `릴리스 시작`을 다시 실행한다.
4. PR 검사와 `릴리스 이미지 준비`가 끝나면 Ready로 바꿔 승인받고 Merge Commit으로 병합한다.

운영 hotfix는 `main`에서 분기한 `hotfix/CF-*` → `main`으로 반영한 뒤 `main` → `develop`과
활성 `release/*`에 동기화한다. 이미 반영돼 있으면 동기화 PR을 만들지 않는다. 운영 배포 실패는 `revert/<main-merge-sha>` Draft
PR로 되돌린다.

하네스는 브랜치 경로와 PR 종류만 정적으로 검사한다. 활성 release 하나
유지, 서버 배포 workflow, 환경 변수, 배포 승인과 실제 되돌림은 별도 담당자가
구성하고 실행한다.
