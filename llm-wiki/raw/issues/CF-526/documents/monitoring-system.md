# 공용 모니터링 Nginx 취약점 수정 이미지와 서버 실행 구성

> Issue: [CF-526](https://github.com/woowacourse-teams/2026-career-form/issues/526)
> Collected: 2026-12-02
> Approval-Digest: 3bb593e82fdcd972aed75fc8b6af1a8cda5782c7480dd9ec3b3e51d1974b9f2c
> Source-Revision: 34fd67a8dca31a99f61b9b216c6d31665c5c022a

[승인 후보 스냅샷](approved-candidates.md)의 후보 1~3이다. CF-440까지의 수집, 알림, 백업 알림 기준은 그대로 유효하고 이 문서는 수집 진입 Nginx 이미지와 서버 실행 구성만 더한다.

- 2026-12-02 운영진 공지가 Docker로 띄운 nginx 1.30.4~1.30.6을 취약 버전으로 지정했다. 중앙 모니터링 `ingest`는 `nginx:1.30-alpine` digest(1.30.5)였고 `nginx:1.30.8-alpine` digest로 바꿨다. 서버는 2026-12-02 18:16(KST)에 `ingest`만 다시 만들었고 포트 80/3100/4318/9090 유지, nginx 경유 Grafana 200, 앱 호스트 지표·로그·트레이스 수집과 활성 알림 0건을 확인했다. 저장소 compose 계약 테스트는 명시적 패치 버전과 1.30.8 이상을 요구한다.
- 모니터링 서버는 README의 단일 `compose.yaml`이 아니라 옛 `compose.yaml`, `compose.tracing.yaml`(`ingest`에 4318 추가), `loadtest-scp/compose.loadtest.yaml` 조합과 `/etc/career-form-monitoring/config.env`로 실행 중이다(2026-12-02 컨테이너 라벨 확인). 두 추가 파일은 저장소에 없다. 서비스 하나를 다시 만들 때는 `com.docker.compose.project.config_files` 라벨로 조합을 확인해 같은 조합을 쓴다. 서버를 저장소 구성으로 맞추는 일은 별도 작업이다.
- 이미지는 태그와 digest로 고정하므로 `docker compose pull`만으로는 바뀌지 않는다. compose의 이미지 줄을 바꾼 뒤 `pull`, `nginx -t`, 해당 서비스만 `up -d --no-deps` 순서로 교체한다. 명령은 모니터링 README의 고정 이미지 교체 절을 따른다.
