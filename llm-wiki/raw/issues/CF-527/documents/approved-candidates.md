# CF-527 승인 후보 스냅샷

> Issue: [CF-527](https://github.com/woowacourse-teams/2026-career-form/issues/527)
> Collected: 2026-12-02
> Approval-Digest: b5ded5a77ec695b549b13bbc64d5c7217d66e96c87181def07c1e09a69d5245c

worktree 체크포인트에 기록한 후보 세 개의 원문이다. 사람이 2026-12-02 "후보 승인"으로 확정했다.

1. 결정: 백엔드 배포 컨테이너의 재시작 정책은 unless-stopped이고 infra/compose.deploy.yaml(배포 overlay)에만 둔다. 루트 compose.yaml은 scripts/local.py의 로컬 개발 조합도 쓰므로 넣지 않는다. infra/tests/test_compose_contract.py가 배포 조합의 unless-stopped와 로컬 조합(compose.yaml + compose.local.yaml)의 restart 부재를 함께 고정한다.
2. 변경 이유: 2026-12-02 nginx 취약점 조치로 앱 서버를 재부팅했을 때 백엔드 컨테이너 3개(development, staging, production)가 Docker 기본값 no 정책이라 꺼진 채 남아 사람이 docker start로 켰다. 같은 서버의 Alloy(unless-stopped)는 스스로 다시 떴다. on-failure는 데몬 재시작 때 컨테이너를 되살리지 않아 재부팅 문제를 풀지 못하고, always는 장애 대응 중 일부러 멈춘 컨테이너도 재부팅 뒤 다시 띄우므로, 저장소의 다른 상주 서비스(모니터링, 앱 서버 Alloy, MongoDB)와 같은 unless-stopped를 골랐다.
3. 운영 주의: 점검 중 사람이 docker stop으로 멈춘 백엔드는 unless-stopped 때문에 재부팅 뒤에도 꺼져 있으므로 점검을 마치면 docker start가 필요하다. 정책은 환경마다 다음 배포에서 deploy.sh의 compose up이 컨테이너를 다시 만들 때 적용된다(develop 머지 시 development 자동 배포, staging은 다음 release/** 배포, production은 다음 main 병합 배포). 즉시 적용하려면 사람이 docker update --restart unless-stopped <컨테이너>를 실행하고, docker inspect의 HostConfig.RestartPolicy.Name으로 확인한다.
