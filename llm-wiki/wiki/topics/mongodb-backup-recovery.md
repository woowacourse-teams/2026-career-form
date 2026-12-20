# MongoDB 백업과 복구

> Topic: mongodb-backup-recovery
> Status: Current
> Current: [CF-558 새 계정의 MongoDB 백업과 커널 조건](../../raw/issues/CF-558/documents/mongodb-backup-recovery.md)
> History: [CF-440 MongoDB 백업과 복구 운영 기준](../../raw/issues/CF-440/documents/mongodb-backup-recovery.md); [CF-558 새 계정의 MongoDB 백업과 커널 조건](../../raw/issues/CF-558/documents/mongodb-backup-recovery.md)
> Updated: 2026-12-20

## 현재 상태

DB 호스트의 systemd timer가 매일 04·10·16·22시 KST에 prod DB 전체와 dev의 `evaluation_*` 컬렉션을 mongodump archive로 덤프하고 age로 암호화한다. 호스트에 7일, 팀 버킷 `career-form-backups-<AWS 계정 번호>`의 `career-form/mongodb-backups/`에 30일 둔다. 원격에는 manifest까지 암호화한 파일만 올린다. 공개 차단, 30일 만료, 읽고 쓰는 역할 `ec2-project`는 `infra/cloudformation/career-form-base.yaml` 한 곳에 있다([CF-558 근거](../../raw/issues/CF-558/documents/mongodb-backup-recovery.md)). 백업 계정은 `backup`, `readAnyDatabase`만 갖고 RPO는 6시간이다.

복구는 네트워크 없는 임시 컨테이너 리허설로 건수, `dbHash`, prod 확인값의 정합을 확인한 뒤 검증한 데이터 폴더를 새 볼륨으로 교체하고 계정을 다시 만든다. 새 DB 서버에 복구하면 모니터링 계정, 백업 계정과 함께 앱 계정도 다시 만들어야 하고, 비밀번호는 GitHub Environment의 `SPRING_MONGODB_URI`에 든 값과 같아야 한다. 2026-12-18에 새 DB 서버에서 옛 서버의 백업본으로 한 리허설은 확인 38건을 모두 통과했고 합계 7.7초였다. 새 서버가 만든 백업으로 하는 리허설은 사람이 한다. 설치와 복구 명령의 정본은 `infra/mongodb/BACKUP.md`이고, 누락 알림은 [공용 모니터링 시스템](monitoring-system.md)을 따른다.

고정 이미지 8.0.26은 커널 6.19 이상에서 기동을 거부한다(SERVER-121912). 2026-12의 Ubuntu 24.04 이미지는 커널이 7.0이어서 DB 서버는 `linux-aws-lts-24.04`(6.8)로 바꿨다. `GLIBC_TUNABLES=glibc.pthread.rseq=1`이면 성능 경고와 함께 뜨며, 리허설 스크립트의 `--kernel-compat`와 백업 통합 시험이 이 우회를 쓴다. 모니터링 실기동 시험(`test_mongodb_monitoring_runtime.py`)은 우회하지 않아, 커널이 7.0인 Docker Desktop에서는 `MONGODB_RUNTIME_IMAGE=mongo:8.0-noble`을 주고 실행한다.

## 변경 이유

CF-440 전에는 저장소와 DB 호스트 어디에도 백업과 복구 수단이 없었다. 스프린트 4 백엔드 요구사항 "데이터 백업과 복구"로 무인 주기 백업과 복구 1회 기록이 필요해 논리 덤프 방식을 골랐다. EBS 스냅샷, 데이터 폴더 복사, replica set 시점 복구, 관리형 서비스를 대안으로 검토했으며 근거는 Current 문서가 연결한 ADR과 근거 기록을 따른다. 우테코 공용 AWS라 팀 전용 버킷과 역할을 만들 수 없어 공용 버킷의 팀 경로와 공용 역할을 쓰고, 버킷이 공개 읽기라 원격 파일을 모두 암호화한다. CF-558에서 새 AWS 계정의 팀 버킷으로 옮겨 정책과 수명 주기 JSON을 지웠고, 암호화는 그대로 유지한다.
