# 앱 서버 접속과 OS 보안 업데이트 운영

> Issue: [CF-526](https://github.com/woowacourse-teams/2026-career-form/issues/526)
> Collected: 2026-12-02
> Approval-Digest: 3bb593e82fdcd972aed75fc8b6af1a8cda5782c7480dd9ec3b3e51d1974b9f2c
> Source-Revision: 34fd67a8dca31a99f61b9b216c6d31665c5c022a

[승인 후보 스냅샷](approved-candidates.md)의 후보 4~6이다. 2026-12-02 nginx 취약점 조치에서 확인한 서버 접속 경로, OS 패키지 업데이트 순서, 재부팅 뒤 기동 방법이다.

- 앱 서버(dev-staging 공용, prod)와 모니터링 서버는 Amazon Linux 2023, t4g.small(메모리 약 1.8GiB)이다. 2026-12-02 기준 접속은 AWS 콘솔 EC2의 Session Manager(`ssm-user`)로 한다. 예전 로컬 ssh 별칭이 쓰던 Cloudflare 터널 호스트는 DNS에서 사라졌고 팀 IAM 권한으로는 EC2 Instance Connect와 Run Command를 쓸 수 없다. 부하 시험 runner는 Session Manager 세션 플러그인 오류로 접속되지 않았다.
- 2026-12-02 앱 서버 호스트 nginx를 `dnf upgrade --releasever=latest` 전체 업그레이드와 재부팅으로 1.30.7(커널 6.1.190)로 올렸다. dev-staging에서 백엔드 두 개를 켠 채 dnf를 실행하자 저장소 메타데이터 처리 중 메모리가 바닥나 서버 전체(SSM 포함)가 응답하지 않았고 dev와 staging이 약 36분 중단돼 콘솔 재부팅으로 복구했다. prod는 백엔드를 먼저 멈추고 업그레이드와 재부팅을 해 약 6분 중단으로 끝냈다. 메모리 2GB 서버에서 dnf는 백엔드를 멈춘 상태에서 실행한다.
- 백엔드 컨테이너는 compose에 `restart` 설정이 없어 재시작 정책이 `no`다. 서버를 재부팅하면 백엔드가 자동으로 켜지지 않아 `docker start`로 직접 켜야 한다(Alloy 수집기는 `unless-stopped`). 재시작 정책 추가는 별도 Issue에서 다룬다.
