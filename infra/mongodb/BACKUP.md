# MongoDB 백업과 복구 runbook

DB 호스트의 MongoDB(standalone 컨테이너 하나, `infra/mongodb/compose.yaml`)를 6시간마다 암호화 덤프로 남기고, 그 덤프로 복구하는 방법이다. 설계 결정은 Issue #440과 ADR(`llm-wiki/raw/issues/CF-440/`)에 있다. 이 문서의 명령은 모두 사람이 실행한다. 실제 계정, 키, 구독 값은 이 문서와 저장소 어디에도 적지 않는다.

## 주기, 위치, 보관

| 항목 | 값 |
|---|---|
| 주기 | 매일 04, 10, 16, 22시(Asia/Seoul). `mongodb-backup.timer`가 `Persistent=true`로 깨워, 꺼져 있던 동안 놓친 회차는 켜진 뒤 바로 한 번 돈다 |
| 호스트 위치 | `/var/lib/career-form/mongodb-backups/<UTC 시각>/`(0700). 파일은 `prod.archive.gz.age`, `dev.archive.gz.age`, `manifest.json`, `manifest.json.age`(모두 0600) |
| 원격 위치 | 팀 버킷 `s3://career-form-backups-<AWS 계정 번호>/career-form/mongodb-backups/<UTC 시각>/`. 암호화한 세 파일만 올리고 평문 `manifest.json`은 호스트에만 둔다 |
| 호스트 보관 | 7일. 성공한 실행 뒤에 백업 루트 바로 아래의 시각 형식 폴더만 지우고, 마지막 성공 실행은 남긴다 |
| 원격 보관 | 30일. 버킷의 수명 주기 규칙이 지운다. 버전 관리를 켜지 않아 지운 파일은 남지 않는다. 스크립트는 원격 파일을 지우지 않는다 |
| 결과 지표 | `/var/lib/career-form/mongodb-observation/mongodb-backup.prom`의 `career_mongo_backup_*`. Grafana `Career Form MongoDB` 대시보드의 "MongoDB 백업 상태" 패널과 `rules-mongodb-backup.json` 알림 |

한 회차는 업로드까지 20초 안팎이고, 올라가는 파일은 2026-12-18 기준 합계 약 2.4MB다. 호스트 7일 보관분은 기존 데이터 디스크 알림과 DB별 용량 패널로 본다.

## 백업 범위와 이유

| 대상 | 범위 | 이유 |
|---|---|---|
| prod(`career_form_production`) | DB 전체 | 팀이 등록한 공고, 사람이 확인·선정한 품질 기록, 사용자 기기에서만 다시 얻는 푸시 구독과 발송 이력이 seed로 되살릴 수 있는 데이터와 같은 컬렉션, 같은 ID 참조 안에 섞여 있어 골라 담을 수 없다 |
| dev(`career_form_development`) | `evaluation_`으로 시작하는 컬렉션만 | 저장소에 없는 평가 실행·점수·메모다. 다시 만들려면 모델 호출 비용이 들고 결과도 같지 않다. 나머지 dev 컬렉션은 재배포 seed와 재등록으로 다시 만든다 |

dev는 덤프 직전에 컬렉션 목록을 읽어 `evaluation_`이 아닌 컬렉션을 `--excludeCollection`으로 뺀다. 목록을 읽은 뒤 생긴 평가 외 컬렉션이 덤프 보고에 나오면 그 회차는 실패로 끝난다. dev에 평가 외의 지킬 데이터가 생기면 `evaluation_` 접두사를 따르거나 범위를 다시 정한다.

## 계정과 권한

백업은 admin DB의 전용 계정으로 하고 root 계정(`career_form_admin`)은 쓰지 않는다.

```bash
sudo docker exec -it mongodb-mongodb-1 mongosh --host 127.0.0.1 \
  --authenticationDatabase admin --username career_form_admin --password
```

운영 컨테이너 이름은 `mongodb-mongodb-1`이다(2026-11-10 호스트에서 확인). compose 프로젝트 `mongodb`로 떠 있어서, 호스트의 도우미 `/usr/local/sbin/career-form-mongodb`(`infra/scripts/mongodb-compose.sh`)가 기본으로 쓰는 프로젝트 이름 `career-form-mongodb`와 다르다. 도우미를 쓸 때는 `MONGODB_PROJECT_NAME=mongodb`를 준다. 주지 않고 `--up`을 하면 이름이 다른 컨테이너를 새로 만들고, 모니터링과 백업 설정이 가리키는 이름과 어긋난다. 그래서 이 문서는 `docker` 명령을 직접 쓴다.

```javascript
db.getSiblingDB("admin").createUser({
  user: "career_form_backup",
  pwd: passwordPrompt(),
  roles: [{ role: "backup", db: "admin" }, { role: "readAnyDatabase", db: "admin" }]
})
```

- `backup`은 mongodump에 필요한 읽기 권한을 준다.
- `readAnyDatabase`는 모든 DB의 `read` 역할이고, 정합 확인에 쓰는 `dbHash`, `listCollections`, `countDocuments`가 여기에 들어 있다.
- 앱 DB에 쓰는 권한은 없다. MongoDB 8.0.26에서 `backup` 역할의 쓰기 권한은 `config.settings` 컬렉션의 insert, update뿐이다.

## 복구에 필요한 키와 비밀값

보관 위치와 책임자만 적고 값은 적지 않는다. 위치나 책임자가 바뀌면 이 표를 고친다. 이 문서에서 팀 비밀 저장소는 팀 전용 Notion을 가리킨다.

| 이름 | 쓰임 | 보관 위치 | 보관 책임자 |
|---|---|---|---|
| age identity(복호화 키) | 모든 백업 파일 복호화. 잃으면 어떤 백업도 읽을 수 없다 | 팀 전용 Notion 참조. DB 호스트에 두지 않는다 | picetea44 |
| age 수신자 공개키 | 백업 암호화. 공개값이다 | DB 호스트 `/etc/career-form/mongodb-backup-recipients.txt`. 잃으면 복호화 키에서 `age-keygen -y`로 다시 뽑는다 | picetea44 |
| 백업 계정 비밀번호 | 덤프 | DB 호스트 `/etc/career-form/mongodb-backup.env`(0600)에만 둔다. 잃으면 root 계정으로 비밀번호를 다시 정하고 이 파일을 고친다 | picetea44 |
| root 계정 비밀번호 | 복구 뒤 계정 재생성, 운영 접속 | DB 호스트 `/etc/career-form/mongodb.env`(0600) | 기존 운영 담당 |
| 모니터링 계정 URI | 복구 뒤 계정 재생성 | DB 호스트 `/etc/career-form-monitoring-db/secrets/mongodb-uri` | 기존 운영 담당 |
| 앱 계정 비밀번호 | 복구 뒤 계정 재생성 | GitHub Environment `production`, `development`의 `SPRING_MONGODB_URI` 안. GitHub은 저장한 값을 다시 보여 주지 않으므로, 따로 보관한 값이 없으면 새로 정하고 이 시크릿도 바꾼다 | 기존 운영 담당 |
| VAPID 키 | 푸시 발송 서명 | GitHub Environment 시크릿(`infra/WEB_PUSH_VAPID.md`). DB에 없다 | 기존 운영 담당 |

## 호스트 설치

사람이 DB 호스트(Ubuntu 24.04 arm64)에서 한다. 서버를 처음부터 다시 만들 때는 [서버를 다시 만드는 순서](../REBUILD.md)의 "DB 서버"를 먼저 따른다. 버킷과 역할(다음 절)이 있어야 한다.

1. 도구를 설치한다. `sudo env NEEDRESTART_SUSPEND=1 apt-get install -y age unzip`(설치 중 서비스 자동 재시작을 막는다), AWS CLI v2는 AWS 공식 설치 파일(arm64)로 설치한다.
2. age 키 쌍은 DB 호스트 밖에서 만든다. `age-keygen -o mongodb-backup-identity.txt`로 만들고 `age-keygen -y mongodb-backup-identity.txt > mongodb-backup-recipients.txt`로 공개키를 뽑는다. identity는 팀 비밀 저장소에 넣은 뒤 로컬 사본을 지운다. 공개키 파일만 호스트로 옮긴다.
3. 위 "계정과 권한"의 명령으로 백업 계정을 만든다.
4. 파일과 폴더를 둔다. 명령은 서버에 받아 둔 저장소 폴더(`/opt/career-form/source`, 받는 방법은 "서버를 다시 만드는 순서"의 "먼저 할 일")에서 실행한다.

   ```bash
   sudo install -d -m 0755 /opt/career-form/mongodb-backup
   sudo install -m 0644 infra/scripts/mongodb-backup.py infra/scripts/mongodb-restore-rehearsal.py /opt/career-form/mongodb-backup/
   sudo install -d -m 0700 /var/lib/career-form/mongodb-backups
   sudo install -m 0644 mongodb-backup-recipients.txt /etc/career-form/mongodb-backup-recipients.txt
   sudo install -m 0600 /dev/null /etc/career-form/mongodb-backup.env
   sudoedit /etc/career-form/mongodb-backup.env
   ```

5. env 파일에 다음을 채운다. 비밀번호에 URI 예약 문자가 있으면 퍼센트 인코딩한다. 백업 도구 컨테이너는 운영 컨테이너의 네트워크를 함께 써서 `127.0.0.1:27017`로 붙으므로 호스트 포트나 내부 IP를 쓰지 않는다.

   ```bash
   MONGODB_BACKUP_URI=mongodb://career_form_backup:<비밀번호>@127.0.0.1:27017/?authSource=admin
   MONGODB_BACKUP_CONTAINER=mongodb-mongodb-1
   MONGODB_BACKUP_PROD_DATABASE=career_form_production
   MONGODB_BACKUP_DEV_DATABASE=career_form_development
   MONGODB_BACKUP_RECIPIENTS_FILE=/etc/career-form/mongodb-backup-recipients.txt
   MONGODB_BACKUP_ROOT=/var/lib/career-form/mongodb-backups
   MONGODB_BACKUP_S3_URI=s3://career-form-backups-<AWS 계정 번호>/career-form/mongodb-backups
   MONGODB_BACKUP_S3_REGION=ap-northeast-2
   MONGODB_BACKUP_RETENTION_DAYS=7
   MONGODB_STATE_DIR=/var/lib/career-form/mongodb-observation
   ```

6. 점검하고 단위를 켠다. `--check`가 모두 `ok`여야 한다. env 파일 권한이 0600이 아니면 백업은 덤프하지 않고 실패로 기록한다.

   ```bash
   sudo python3 /opt/career-form/mongodb-backup/mongodb-backup.py --check
   sudo install -m 0644 infra/mongodb/mongodb-backup.service infra/mongodb/mongodb-backup.timer /etc/systemd/system/
   sudo systemctl daemon-reload
   sudo systemctl start mongodb-backup.service
   sudo journalctl -u mongodb-backup.service -n 50
   sudo systemctl enable --now mongodb-backup.timer
   systemctl list-timers mongodb-backup.timer
   ```

7. 첫 실행이 성공한 뒤 모니터링 서버에 `rules-mongodb-backup.json`과 대시보드를 반영한다. 메트릭이 한 번도 없으면 규칙이 기대 시작 시각부터 누락으로 세므로, 먼저 반영하면 바로 누락 알림이 간다. 규칙을 내릴 때는 파일만 지워서는 Grafana(13.2.3)에 규칙이 남는다. 지울 규칙의 uid를 `deleteRules`에 적은 파일을 같은 폴더에 두고 Grafana를 재시작한 뒤 그 파일을 치운다.
8. 사람 손을 대지 않은 자동 실행이 두 번 이상 끝나면 확인한다.

   ```bash
   sudo ls -l /var/lib/career-form/mongodb-backups/
   sudo aws s3 ls s3://career-form-backups-<AWS 계정 번호>/career-form/mongodb-backups/ --region ap-northeast-2
   curl -s -o /dev/null -w '%{http_code}\n' https://career-form-backups-<AWS 계정 번호>.s3.ap-northeast-2.amazonaws.com/career-form/mongodb-backups/<UTC 시각>/manifest.json.age
   ```

   마지막 익명 요청은 403이어야 한다. Grafana 패널에서 마지막 성공 시각, 첫 실행 소요 시간, 파일 크기를 보고, 업무 시간 회차의 DB 명령 P95가 크게 늘지 않았는지 본다.

지금 서버: 2026-12-18에 1~6을 적용했고 타이머는 그날 저녁부터 돈다. 아래 두 문단은 2026-12-19까지 쓰던 옛 DB 서버의 기록이다.

옛 서버 적용 기록: 2026-11-10에 1~7을 적용했다. 첫 실행은 11:57 KST에 성공했고(20.4초, prod 1.27MB, dev 83KB, 익명 요청 403), timer는 11:59 KST에 켰다. 알림 규칙과 대시보드 패널은 12:00 KST에 모니터링 서버에 반영했다. 14:05 KST에는 기준을 60초로 낮춘 시험 규칙으로 알림이 팀 Discord에 도착하는 것을 확인하고 시험 규칙을 지웠다. 누가 무엇을 했는지는 PR #443의 "호스트 설치와 Grafana 반영 기록" 댓글에 있다.

옛 서버 8단계 확인(2026-11-11): 사람 손을 대지 않은 자동 실행이 11-10 16:00과 22:00, 11-11 04:00과 10:00 KST에 네 번 모두 성공했다. 소요는 20.1~21.5초였고, 회차마다 호스트에 실행 폴더가 생기고 원격에 암호화 파일 3개(합계 약 1.36MB)가 올라갔다. 네 회차의 manifest와 22:00 회차의 prod archive는 익명 요청에 403을 돌려줬다. 실행 전 10분과 실행 뒤 5분의 prod DB 명령 P95는 네 회차 모두 7ms 아래였고 크게 늘지 않았다.

재부팅 직후의 따라잡기 실행은 운영 컨테이너가 healthy가 될 때까지 최대 2분 기다린 뒤 덤프한다. 그 안에 healthy가 되지 않으면 그 회차는 `inspect` 단계 실패로 남는다.

## 버킷과 역할

버킷 `career-form-backups-<AWS 계정 번호>`와 DB 서버 역할 `ec2-project`는 CloudFormation 스택 `career-form-base`가 만든다. 정의는 [템플릿](../cloudformation/career-form-base.yaml)에 있고, 콘솔에서 직접 고치지 않는다. 바꿀 때는 템플릿을 고쳐 스택에 반영한다.

| 항목 | 값 |
|---|---|
| 공개 차단 | 4개 항목 모두 켬. 공개 정책이나 ACL을 붙일 수 없다 |
| 암호화 | 버킷 기본 암호화(AES256). 파일은 그 전에 age로도 암호화한다 |
| 만료 | `career-form/mongodb-backups/` 30일, `migration/` 3일(서버를 옮길 때 쓴 경로) |
| 읽고 쓰는 역할 | `ec2-project`. 위 두 경로의 파일만 다룬다 |
| 스택을 지울 때 | 버킷은 남는다(`Retain`) |

확인 방법:

```bash
aws cloudformation detect-stack-drift --stack-name career-form-base --region ap-northeast-2
aws cloudformation describe-stacks --stack-name career-form-base --region ap-northeast-2 \
  --query 'Stacks[0].DriftInformation.StackDriftStatus' --output text
```

첫 명령이 끝나고 잠시 뒤 두 번째 명령이 `IN_SYNC`를 돌려줘야 한다. 로그인하지 않은 요청이 막히는지는 "호스트 설치" 8단계의 마지막 명령으로 본다.

백업을 멈추려면 `sudo systemctl disable --now mongodb-backup.timer`를 실행한다. 이미 올린 파일은 30일 뒤 지워진다.

원격 백업본은 `ec2-project`가 붙은 EC2와 AWS 계정 관리자만 받을 수 있다. DB 호스트를 잃었으면 같은 역할을 붙인 새 EC2에서 받는다.

## 복구가 필요한 상황

| 상황 | 판단 | 할 일 |
|---|---|---|
| 컨테이너만 멈춤, 데이터 폴더 정상 | 복구하지 않는다 | `sudo docker start mongodb-mongodb-1`, host-state 알림 확인 |
| 잘못된 수동 작업이나 코드 변경으로 일부 문서가 바뀌거나 지워짐 | 운영 DB 전체를 되돌리면 그 뒤의 쓰기를 잃는다. 사람이 정한다 | 최신 백업을 리허설로 임시 컨테이너에 복원해 차이를 확인한다. 컬렉션 단위 부분 복구 도구는 없다 |
| dev 평가 기록만 잃음 | dev 대상만 다룬다 | 임시 컨테이너에 복원해 확인한 뒤, 사람이 `mongorestore --nsInclude 'career_form_development.evaluation_*'`로 빠진 문서만 다시 넣을지 정한다. `--drop`은 쓰지 않는다 |
| 데이터 폴더나 볼륨 손상, 디스크 고장, 볼륨 삭제 | 전체 복구 | 아래 "운영 복구 절차" |
| DB 호스트를 잃음 | 전체 복구 | [서버를 다시 만드는 순서](../REBUILD.md)의 "DB 서버"로 새 호스트를 만든 뒤 원격 백업본으로 "운영 복구 절차" |

## 운영 복구 절차

판단과 실행은 사람이 한다. 기존 데이터 폴더는 지우지 않는다.

1. 복구를 정하고 팀에 알린다. 운영과 개발 백엔드를 멈춰 복구 중의 쓰기를 막는다.
2. 마지막 성공 실행을 고른다(Grafana 패널, 호스트 폴더 목록, 원격 목록).
3. 리허설 스크립트로 운영 데이터 폴더와 같은 파일시스템의 새 폴더에 복원하고 정합을 확인한다. 결과가 `success`여야 다음으로 간다.

   ```bash
   sudo python3 /opt/career-form/mongodb-backup/mongodb-restore-rehearsal.py \
     --source /var/lib/career-form/mongodb-backups/<UTC 시각> \
     --identity /root/mongodb-backup-identity.txt \
     --work-dir /var/lib/career-form/restore-<KST 시각> --memory 384m
   ```

   호스트에 남은 백업이 없으면 `--source`에 원격 주소(`s3://career-form-backups-<AWS 계정 번호>/career-form/mongodb-backups/<UTC 시각>`)를 준다.

4. 운영 컨테이너를 멈추고 기존 폴더는 이름만 바꿔 보존한 뒤, 검증한 데이터 폴더를 그 자리로 옮긴다. 리허설 컨테이너는 스크립트가 끝에서 이미 멈춰 둔다.

   ```bash
   sudo docker stop mongodb-mongodb-1
   sudo mv /var/lib/career-form/mongodb /var/lib/career-form/mongodb.before-restore-<KST 시각>
   sudo mv /var/lib/career-form/restore-<KST 시각>/data /var/lib/career-form/mongodb
   sudo docker start mongodb-mongodb-1
   ```

5. 계정을 다시 만든다. admin DB와 계정은 백업하지 않으므로 복원한 폴더에는 사용자가 없다. 그래서 healthcheck가 실패해 `unhealthy`로 보이지만 컨테이너는 떠 있다. 사용자가 없을 때만 열리는 localhost 예외로 root 계정부터 만든다. 비밀번호는 `/etc/career-form/mongodb.env`의 값을 쓴다.

   ```bash
   sudo docker exec -it mongodb-mongodb-1 mongosh --quiet
   ```

   ```javascript
   db.getSiblingDB("admin").createUser({ user: "career_form_admin", pwd: passwordPrompt(), roles: ["root"] })
   ```

   그다음 위 "계정과 권한"의 명령으로 root 접속해 모니터링 계정과 백업 계정을 이전 비밀번호 그대로 다시 만든다. 비밀번호는 각각 모니터링 URI 파일과 백업 env 파일에 있다. 모니터링 계정에는 admin의 `clusterMonitor`와 local의 `read`를 준다(`infra/monitoring/mongodb/README.md`). 백업 계정은 위 "계정과 권한"대로 만든다.

   앱 계정도 다시 만든다. 계정은 자기 DB 안에 있고 그 DB만 읽고 쓴다. 비밀번호는 `SPRING_MONGODB_URI`에 든 값과 같아야 한다.

   ```javascript
   db.getSiblingDB("career_form_production").createUser({
     user: "career_form_production", pwd: passwordPrompt(),
     roles: [{ role: "readWrite", db: "career_form_production" }]
   })
   db.getSiblingDB("career_form_development").createUser({
     user: "career_form_development", pwd: passwordPrompt(),
     roles: [{ role: "readWrite", db: "career_form_development" }]
   })
   ```

   끝나면 healthcheck가 healthy가 되는지 본다.
6. 백엔드를 다시 띄우고 API 상태, 공고 목록, 관리 화면, 발송 로그를 확인한다.
7. `sudo systemctl start mongodb-backup.service`로 복구 직후의 기준 백업을 남긴다.
8. 보존한 이전 폴더와 리허설 작업 폴더(`--teardown`)는 원인 확인이 끝난 뒤 사람이 정리한다.

## 정합 확인

`mongodb-restore-rehearsal.py`가 단계마다 하는 일이다. 하나라도 `fail`이면 실패로 끝난다.

| 단계 | 확인 |
|---|---|
| fetch(받기) | 원격이면 새 폴더로 받는다. 암호화 manifest를 복호화하고 대상 파일의 크기와 sha256을 manifest와 대조한다. 다르면 임시 컨테이너를 띄우지 않는다 |
| start(기동) | manifest의 고정 이미지로 `--network none`, 새 데이터 폴더, 메모리 제한, WiredTiger 캐시 0.25GB, `ttlMonitorEnabled=false`인 임시 mongod를 띄운다. 운영 컨테이너, 운영 데이터 폴더와 그 하위, 스크립트가 만들지 않은 컨테이너와 폴더는 거부한다 |
| restore(복원) | 복호화 출력을 바로 `mongorestore --archive --gzip --stopOnError`에 넘긴다. `--drop`은 없다 |
| verify(확인) | 컬렉션별 건수가 mongodump 보고값과 같고 manifest에 없는 컬렉션이 없다. "덤프 중 변경"이 아닌 컬렉션은 `dbHash`가 덤프 전 값과 같다. prod는 회사별 활성 정책 버전, 그 정책 문서의 존재, 구독 수, `expiresAt`이 없는 품질 기록 수가 같다 |

덤프 전후 `dbHash`가 다른 컬렉션은 "덤프 중 변경"으로 표시되고 건수로만 확인한다. 정책 버전과 구독 수 같은 prod 확인값이 덤프 전후에 달라졌으면 같은 이유로 건너뛴다. 정책 문서의 존재는 늘 확인한다. 스크립트는 결과를 표와 JSON으로 출력하고 작업 폴더의 `report.json`(0600)에도 남긴다. 끝나면 `--teardown --work-dir <폴더>`가 스크립트가 만든 임시 컨테이너와 폴더만 지운다.

DB 호스트에서 리허설할 때:

- 임시 mongod가 운영 mongod와 메모리, 디스크를 나눠 쓴다. DB 호스트는 t4g.small(메모리 2GB)이다. `free -m`의 available이 400MB 이상일 때 `--memory 384m`으로 띄운다. 모자라면 `ec2-project`를 붙인 임시 EC2에서 원격 백업본으로 한다.
- `--memory`는 임시 컨테이너의 상한이고 swap을 쓰지 못하게 고정한다. 상한 안에서 mongod와 `mongorestore`가 함께 돌고, 넘으면 임시 컨테이너 안의 프로세스만 종료된다. 256m에서는 `mongorestore`가 상한에 걸려 restore 단계가 실패했고 384m에서 성공했다(2026-11-10). 메모리가 906MB이던 옛 서버에서 384m로 돌린 약 14초 동안 호스트의 available은 439MB에서 185MB까지 내려갔다.
- 백업 회차(04, 10, 16, 22시)와 부하 시험을 피하고 Grafana 가용 메모리 알림을 본다.
- identity는 팀 비밀 저장소에서 `/root` 아래로 0600으로 잠시 가져오고, 끝나면 `shred -u`로 지운다.
- 호스트 커널이 6.19 이상이면 고정 이미지 mongod가 기동을 거부한다(SERVER-121912). 리허설은 `--kernel-compat`로 glibc rseq를 켜 띄울 수 있다. 할당기 성능은 떨어지지만 확인에는 충분하다. 운영 mongod도 같은 영향을 받으므로 커널을 올리기 전에 `uname -r`과 MongoDB의 수정 버전을 확인한다.

## RPO와 RTO

- RPO: 최대 6시간. 회차 사이에 쓴 데이터를 잃을 수 있다. 백업이 실패하면 그만큼 늘어나므로 마지막 성공 8시간 초과 warning, 14시간 초과 critical, 마지막 시도 실패 warning으로 알린다.
- RTO: 복구 판단과 백엔드 정지를 뺀 기술 시간. 리허설 합계(받기, 기동, 복원, 확인)에 폴더 교체, 계정 재생성, 백엔드 재시작 시간을 더한다. 목표값은 운영 리허설 측정값으로 정한다.

| 측정 | 일시 | 데이터 | 받기 | 기동 | 복원 | 확인 | 합계 |
|---|---|---|---|---|---|---|---|
| 합성 리허설(AI, 로컬 Docker, 고정 이미지 8.0.26) | 2026-11-09 | 합성 DB 세 개 중 prod 126건, dev 평가 컬렉션 28건 | 0.008초 | 1.53초 | 0.379초 | 1.235초 | 3.152초 |
| 운영 리허설(옛 DB 호스트, picetea44의 지시로 AI가 실행) | 2026-11-10 12:24 KST | 같은 날 11:57 KST 운영 백업본. prod 684건, dev 평가 컬렉션 373건 | 0.045초 | 3.15초 | 3.008초 | 7.253초 | 13.456초 |
| 서버 이전 리허설(지금 DB 호스트, picetea44의 지시로 AI가 실행) | 2026-12-18 KST | 같은 날 16시 옛 서버 백업본. 확인 38건 모두 통과(prod 23, dev 15) | 기록 없음 | 기록 없음 | 기록 없음 | 기록 없음 | 7.7초 |

합성 리허설은 `RUN_MONGODB_INTEGRATION=1 .venv/bin/python -m unittest infra.tests.test_mongodb_backup_runtime`의 결과다. 로컬 Docker 커널이 6.19 이상이라 `--kernel-compat`를 썼다.

## 복구 기록 양식

운영 백업본으로 한 복구 리허설을 여기에 적는다. `report.json`의 값을 옮긴다. 아래는 옛 DB 서버에서 한 기록이다.

| 항목 | 값 |
|---|---|
| 일시(KST), 수행자 | 2026-11-10 12:24. picetea44가 결정하고 복호화 키를 호스트에 올렸고, 명령은 그 지시로 AI가 실행했다 |
| 원본 실행 폴더와 위치(호스트 폴더 또는 원격) | `20261110T025708Z`(2026-11-10 11:57 KST 회차), 호스트 폴더 `/var/lib/career-form/mongodb-backups/` |
| 명령 | `sudo python3 /opt/career-form/mongodb-backup/mongodb-restore-rehearsal.py --source /var/lib/career-form/mongodb-backups/20261110T025708Z --identity /root/mongodb-backup-identity.txt --work-dir /var/lib/career-form/restore-20261110-1224 --memory 384m` |
| fetch 시작, 종료, 소요 | 03:24:29Z, 03:24:29Z, 0.045초 |
| start 시작, 종료, 소요 | 03:24:29Z, 03:24:32Z, 3.15초 |
| restore 시작, 종료, 소요 | 03:24:32Z, 03:24:35Z, 3.008초 |
| verify 시작, 종료, 소요 | 03:24:35Z, 03:24:42Z, 7.253초 |
| 합계 | 13.456초 |
| 확인 결과(확인, 실패, 건너뜀 건수와 건너뛴 이유) | 확인 38건, 실패 0건, 건너뜀 0건. prod 23건: 파일 크기와 sha256, 컬렉션 8개의 건수와 `dbHash`, 예상 밖 컬렉션 없음, 활성 정책 버전, 활성 정책 문서, 구독 수, 만료 없는 품질 기록 수. dev 15건: 파일 크기와 sha256, 평가 컬렉션 6개의 건수와 `dbHash`, 예상 밖 컬렉션 없음. 복원된 문서는 prod 684건, dev 373건이고 실패는 없었다 |
| 리허설 중 가용 메모리 최저값, DB 명령 P95 | available은 시작 전 439MB, 최저 185MB(0.2초 간격으로 `/proc/meminfo` 측정). swap 사용은 316MB에서 377MB로 늘었다. prod DB 명령 P95는 4.5~4.6ms로 직전 14분(3.7~4.7ms)과 같았다. 운영 컨테이너는 계속 healthy였다 |
| 문제와 조치 | 12:05의 1차 시도(`--memory 256m`)는 restore 단계에서 실패했다. 임시 컨테이너 안의 `mongorestore`가 메모리 상한에 걸려 종료됐고(커널 로그의 cgroup OOM), 운영 컨테이너에는 영향이 없었다. `--teardown`으로 임시 자원을 지우고 384m로 다시 실행해 성공했다. 스크립트는 이 경우를 종료 코드와 함께 알리도록 고쳤다. 끝난 뒤 호스트의 identity 사본은 `shred -u`로 지웠고 임시 컨테이너와 작업 폴더도 `--teardown`으로 지웠다 |
| `report.json` 보관 위치 | DB 호스트 `/var/lib/career-form/mongodb-rehearsals/20261110-1224-report.json`(0600). 실패한 1차 시도는 같은 폴더의 `20261110-1205-failed-report.json` |

## 완료 조건 근거

| 완료 조건 | 근거 위치 |
|---|---|
| 사람 손 없이 주기적으로 DB 백업이 떠지고, 주기, 저장 위치, 보관 기간이 문서에 있다 | 이 문서 "주기, 위치, 보관", `infra/mongodb/mongodb-backup.timer`, "호스트 설치" 8단계의 자동 실행 두 번 확인 결과, Grafana "MongoDB 백업 상태" 패널 |
| 백업본으로 복구를 1회 해보고, 걸린 시간과 데이터가 맞는지 확인한 방법을 기록했다 | 이 문서 "복구 기록 양식"의 운영 리허설 기록과 `report.json`, 확인 방법은 "정합 확인" |

## 주의 사항

- VAPID 키는 GitHub Environment 시크릿에 있고 DB에 없다. 키가 바뀌었으면 구독을 복원해도 발송에 쓸 수 없고, 확장이 새 키로 다시 등록한다.
- 사용자의 지원서 값은 서버에 없어 백업 대상이 아니다.
- admin DB와 계정은 백업하지 않는다. 복구 뒤 계정을 다시 만든다.
- standalone이라 컬렉션 사이의 시점이 완전히 같지 않다. 공고는 있는데 발송 문서가 빠진 상태가 생길 수 있다. 복원 뒤 그런 공고가 있으면 같은 내용으로 다시 등록해 빠진 대기 발송을 채운다(`backend/docs/job-posting-notifications.md`의 "같은 링크 재등록과 등록 복구"). 삭제 후 재등록은 이미 받은 구독에 한 번 더 보내므로 쓰지 않는다.
- 평일 09:20(KST) 품질 선정 전에 복원을 끝내지 못하면 선정 Discord 메시지가 다시 갈 수 있다.
- 복원된 PENDING 발송은 열린 공고에 한해 다시 나갈 수 있다.
- 백업 파일에는 푸시 구독 endpoint와 키, 품질 기록이 들어 있다. 평문을 호스트 밖으로 옮기지 않는다.
- 발송 구조가 SQS로 바뀌면 이 문서의 복원 주의 사항을 그 작업에서 갱신한다.
