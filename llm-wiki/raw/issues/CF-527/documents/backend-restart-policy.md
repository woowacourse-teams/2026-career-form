# 백엔드 배포 컨테이너 재시작 정책

> Issue: [CF-527](https://github.com/woowacourse-teams/2026-career-form/issues/527)
> Collected: 2026-12-02
> Approval-Digest: b5ded5a77ec695b549b13bbc64d5c7217d66e96c87181def07c1e09a69d5245c
> Source-Revision: b33deb8d

`deploy.sh`로 만든 백엔드 컨테이너가 서버 재부팅 뒤 스스로 다시 뜨도록 재시작 정책을 정한 결정이다. [승인 후보 스냅샷](approved-candidates.md)의 후보 세 개를 적는다. 릴리스 절차, 점검표, 정책 활성 버전, 운영 알림 토글은 CF-350과 그 이전 근거가 그대로 유효하다. 앱 서버 접속 경로와 메모리 2GB 서버의 dnf 업데이트 순서는 CF-526 근거가 그대로 유효하고, CF-526의 "재시작 정책이 `no`라 재부팅 뒤 `docker start`가 필요하다"는 서술만 이 문서가 대체한다.

## 결정 (후보 1)

- 백엔드 배포 컨테이너의 재시작 정책은 `unless-stopped`다.
- 정책은 배포 overlay `infra/compose.deploy.yaml`에만 둔다. 루트 `compose.yaml`은 `scripts/local.py`의 로컬 개발 조합(`compose.yaml` + `compose.local.yaml`)도 쓰므로 넣지 않는다.
- `infra/tests/test_compose_contract.py`가 배포 조합의 `restart: unless-stopped`와 로컬 조합에 `restart`가 없음을 함께 고정한다.

## 변경 이유 (후보 2)

- 2026-12-02 nginx 취약점 조치로 앱 서버를 재부팅했을 때 백엔드 컨테이너 세 개(development, staging, production)가 Docker 기본값 `no` 정책이라 꺼진 채 남았고, 사람이 `docker start`로 켰다. 같은 서버의 Alloy(`unless-stopped`)는 스스로 다시 떴다.
- `on-failure`는 Docker 데몬이 다시 시작될 때 컨테이너를 되살리지 않아 재부팅 문제를 풀지 못한다.
- `always`는 장애 대응 중 사람이 일부러 멈춘 컨테이너도 재부팅 뒤 다시 띄운다.
- 그래서 저장소의 다른 상주 서비스(모니터링, 앱 서버 Alloy, MongoDB)와 같은 `unless-stopped`를 골랐다.

## 운영 주의 (후보 3)

- 점검 중 사람이 `docker stop`으로 멈춘 백엔드는 `unless-stopped` 때문에 재부팅 뒤에도 꺼져 있다. 점검을 마치면 `docker start`가 필요하다.
- 정책은 환경마다 다음 배포에서 `deploy.sh`의 `docker compose up`이 컨테이너를 다시 만들 때 적용된다. development는 develop 병합 시 자동 배포, staging은 다음 `release/**` 배포, production은 다음 main 병합 배포에서 적용된다.
- 즉시 적용하려면 사람이 `docker update --restart unless-stopped <컨테이너>`를 실행하고, `docker inspect`의 `HostConfig.RestartPolicy.Name`으로 확인한다.
