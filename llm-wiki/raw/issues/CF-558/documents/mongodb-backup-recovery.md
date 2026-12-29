# 새 계정의 MongoDB 백업과 커널 조건

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

[승인 후보 스냅샷](approved-candidates.md)의 후보 5, 6이다. 설치, 확인, 복구 명령의 정본은 `infra/mongodb/BACKUP.md`다. 주기, 대상, 암호화, 리허설 방법은 CF-440에서 바뀌지 않았다.

## 백업 버킷 (후보 6)

- 팀 버킷 `career-form-backups-<AWS 계정 번호>`의 `career-form/mongodb-backups/`에 올린다. 우리 팀만 쓰고 공개를 막아 두어 읽기를 막는 정책을 따로 두지 않는다.
- 공개 차단 4개, 30일 만료, 기본 암호화, 읽고 쓰는 역할 `ec2-project`는 `infra/cloudformation/career-form-base.yaml`에 있다. 버전 관리를 켜지 않아 지운 파일은 남지 않는다. 스택을 지워도 버킷은 남는다.
- 옛 공용 버킷에 붙이던 정책과 수명 주기 JSON 2개는 저장소에서 지웠다.

## 복구 뒤 계정 (후보 6)

새 DB 서버에 복구하면 모니터링 계정, 백업 계정과 함께 앱 계정도 다시 만든다. 앱 계정은 자기 DB 안에 있고 그 DB만 읽고 쓴다. 비밀번호는 GitHub Environment의 `SPRING_MONGODB_URI`에 든 값과 같아야 한다. GitHub은 저장한 값을 다시 보여 주지 않으므로, 따로 보관한 값이 없으면 새로 정하고 시크릿도 바꾼다.

## MongoDB 8.0.26과 커널 (후보 5)

- 고정한 8.0.26은 Linux 커널 6.19 이상에서 시작을 거부한다(SERVER-121912).
- 2026-12에 받은 Ubuntu 24.04 이미지의 커널은 7.0이었다. DB 서버는 `linux-aws-lts-24.04`를 설치해 6.8로 바꿨다.
- 커널이 7.0인 Docker Desktop에서는 `infra/tests/test_mongodb_monitoring_runtime.py`가 준비 단계에서 실패한다. `MONGODB_RUNTIME_IMAGE=mongo:8.0-noble`을 주면 통과한다(2026-12-20, 8.0.32).

## 남은 확인

새 서버가 만든 백업으로 하는 복구 리허설은 2026-12-20 기준으로 사람이 해야 한다. 2026-12-18에는 옛 서버의 백업본으로 새 DB 서버에서 리허설해 확인 38건이 모두 통과했다.
