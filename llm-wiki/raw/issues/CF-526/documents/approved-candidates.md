# CF-526 승인 후보

> Issue: [CF-526](https://github.com/woowacourse-teams/2026-career-form/issues/526)
> Collected: 2026-12-02
> Approval-Digest: 3bb593e82fdcd972aed75fc8b6af1a8cda5782c7480dd9ec3b3e51d1974b9f2c

worktree 체크포인트에 기록한 후보 여섯 개이며 사람이 2026-12-02 "승인"으로 확정했다.

1. [monitoring-system] 2026-12-02 운영진 nginx 취약점 공지(Docker nginx 1.30.4~1.30.6)에 따라 중앙 모니터링 ingest를 nginx:1.30.8-alpine(digest 고정)으로 바꿨다. 서버는 2026-12-02 18:16(KST)에 ingest만 다시 만들었고 포트 80/3100/4318/9090 유지, nginx 경유 Grafana 200, 지표·로그·트레이스 수집과 활성 알림 0건을 확인했다. 저장소 compose 계약 테스트는 명시적 패치 버전과 1.30.8 이상을 요구한다.
2. [monitoring-system] 모니터링 서버는 README의 단일 compose.yaml이 아니라 옛 compose.yaml + compose.tracing.yaml(ingest 4318 추가) + loadtest-scp/compose.loadtest.yaml 조합과 /etc/career-form-monitoring/config.env로 실행 중이다(2026-12-02 컨테이너 라벨 확인). 두 추가 파일은 저장소에 없다. 서비스 하나를 다시 만들 때는 com.docker.compose.project.config_files 라벨로 조합을 확인해 같은 조합을 쓴다. 서버를 저장소 구성으로 맞추는 일은 별도 작업이다.
3. [monitoring-system] 이미지는 태그와 digest로 고정하므로 docker compose pull만으로는 바뀌지 않는다. compose의 이미지 줄을 바꾼 뒤 pull, nginx -t, 해당 서비스만 up -d --no-deps 순서로 교체한다(모니터링 README 고정 이미지 교체 절).
4. [app-host-maintenance 신규] 앱 서버(dev-staging 공용, prod)와 모니터링 서버는 Amazon Linux 2023, t4g.small(메모리 약 1.8GiB)이다. 2026-12-02 기준 접속은 AWS 콘솔 EC2의 Session Manager(ssm-user)로 한다. 예전 로컬 ssh 별칭이 쓰던 Cloudflare 터널 호스트는 DNS에서 사라졌고 팀 IAM 권한으로는 EC2 Instance Connect와 Run Command를 쓸 수 없다. 부하 시험 runner는 Session Manager 세션 플러그인 오류로 접속되지 않았다.
5. [app-host-maintenance 신규] 2026-12-02 앱 서버 호스트 nginx를 dnf upgrade --releasever=latest 전체 업그레이드와 재부팅으로 1.30.7(커널 6.1.190)로 올렸다. dev-staging에서 백엔드 두 개를 켠 채 dnf를 실행하자 저장소 메타데이터 처리 중 메모리가 바닥나 서버 전체(SSM 포함)가 응답하지 않았고 dev와 staging이 약 36분 중단돼 콘솔 재부팅으로 복구했다. prod는 백엔드를 먼저 멈추고 업그레이드와 재부팅을 해 약 6분 중단으로 끝냈다. 메모리 2GB 서버에서 dnf는 백엔드를 멈춘 상태에서 실행한다.
6. [app-host-maintenance 신규] 백엔드 컨테이너는 compose에 restart 설정이 없어 재시작 정책이 no다. 서버를 재부팅하면 백엔드가 자동으로 켜지지 않아 docker start로 직접 켜야 한다(Alloy 수집기는 unless-stopped). 재시작 정책 추가는 별도 Issue에서 다룬다.
