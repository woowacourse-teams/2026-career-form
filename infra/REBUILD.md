# 서버를 다시 만드는 순서

서버를 잃었을 때 저장소만 보고 같은 서버를 다시 만드는 방법이다. 2026-12-19에 서버 4대를 실제로 만든 순서를 옮겼다. 앱 서버와 모니터링 서버는 이 문서대로 다시 만들어 본 적이 없고, 걸리는 시간도 재지 않았다. DB는 [백업과 복구 문서](mongodb/BACKUP.md)로 복구 리허설을 했다.

모든 단계를 사람이 실행한다. 비밀값, AWS 계정 번호, 서버의 공인 IP는 이 문서에 적지 않는다.

## 서버 4대

| 서버 | 인스턴스 이름 | 사설 IP | 서브넷 | 보안 그룹 |
|---|---|---|---|---|
| 운영 앱 | `career-form-prod` | 10.0.0.22 | `career-form-app` | `career-form-app` |
| 개발 앱 | `career-form-dev` | 10.0.0.250 | `career-form-app` | `career-form-app` |
| DB | `career-form-db` | 10.0.100.13 | `career-form-db` | `career-form-db` |
| 모니터링 | `career-form-monitoring` | 10.0.0.35 | `career-form-app` | `career-form-monitoring` |

사설 IP는 인스턴스를 만들 때 직접 적는다. 다른 서버의 설정, 수집 허용 목록, DB 접속 주소가 이 값을 쓰므로 바뀌면 그 서버를 쓰는 곳이 모두 끊긴다.

여러 대를 잃었으면 DB → 모니터링 → 앱 순서로 만든다. 앱은 DB가 있어야 시작하고, 앱의 지표는 모니터링 서버가 있어야 남는다.

## 먼저 할 일

1. **네트워크, 보안 그룹, 역할, 백업 버킷**: 서버만 잃었으면 그대로 남아 있으니 건너뛴다. 없을 때만 저장소의 템플릿으로 만든다.

   ```bash
   aws cloudformation deploy --stack-name career-form-base \
     --template-file infra/cloudformation/career-form-base.yaml \
     --capabilities CAPABILITY_NAMED_IAM --region ap-northeast-2
   ```

   백업 버킷은 스택을 지워도 남는다. 스택만 사라지고 버킷이 남아 있으면 이름이 겹쳐 만들기가 실패한다. 이때는 버킷을 지우지 말고 CloudFormation의 "리소스 가져오기"로 스택에 넣는다.

2. **인스턴스**: EC2 콘솔에서 서버별 `1. 사양`과 `2. 디스크`대로 만든다. 잃은 서버를 아직 지우지 않았다면 사설 IP가 겹치므로, 먼저 인스턴스를 종료해 주소를 비운다. 데이터가 남아 있을 수 있는 디스크는 지우지 않는다.
3. **공인 주소**: 앱과 모니터링 서버에는 원래 쓰던 탄력적 IP를 다시 연결한다. 주소가 그대로라 도메인은 고치지 않는다.
4. **접속**: EC2 콘솔 → 연결 → Session Manager로 들어간다. SSH 포트와 키 페어는 만들지 않는다.
5. **설정 받기**: 서버에서 반영할 커밋을 정해 저장소를 받는다. 아래 명령은 모두 이 폴더에서 실행한다. 공개 저장소라 로그인이 필요 없다.

   ```bash
   commit=<커밋 40자리>
   sudo install -d -m 0755 /opt/career-form/source
   curl -fsSL "https://github.com/woowacourse-teams/2026-career-form/archive/$commit.tar.gz" \
     | sudo tar -xz -C /opt/career-form/source --strip-components=1
   cd /opt/career-form/source
   ```

## 앱 서버

운영과 개발의 순서가 같다. 다른 값은 표로 적는다.

| 항목 | 운영 | 개발 |
|---|---|---|
| Nginx 설정 | `infra/nginx/production/` | `infra/nginx/development/` |
| 도메인 | `career-form.duckdns.org` | `career-form-dev.duckdns.org` |
| 트레이스 설정 파일 | `prod.env` | `dev.env` |
| 수집기의 `HOST_INSTANCE` | `career-prod` | `career-dev-staging` |
| 러너 이름과 추가 라벨 | `career-form-prod`, `prod,production` | `career-form-dev`, `development,nonprod` |
| 배포 워크플로 | `운영 환경 배포` | `개발 환경 배포` |

개발의 `HOST_INSTANCE`에 `staging`이 들어 있는 것은 지난 지표와 이어지게 하려고 옛 이름을 그대로 쓰기 때문이다.

### 1. 사양

`t4g.small`, Ubuntu 24.04 LTS arm64. 사설 IP를 직접 적고, IMDSv2를 필수로, 종료 보호를 켬으로 둔다. 키 페어는 고르지 않는다.

### 2. 디스크

루트 gp3 16GB, 암호화. 스왑 2GB는 설치 스크립트가 만든다.

### 3. 역할

`career-form-app`. Session Manager 접속에만 쓴다.

### 4. 설치 스크립트

```bash
sudo env BOOTSTRAP_CONFIRM=APPLY_APP_HOST bash infra/scripts/bootstrap-app-host.sh --apply
sudo useradd --create-home --shell /bin/bash --groups docker github-runner
```

수집기는 폴더만 준비하고, 5번의 파일을 넣은 뒤 시작한다.

```bash
sudo install -d -m 0755 /opt/career-form/monitoring-alloy
sudo cp infra/monitoring/alloy/* /opt/career-form/monitoring-alloy/
sudo install -d -m 0700 /var/lib/career-form/alloy /etc/career-form-monitoring/secrets
sudo install -d -m 0750 -g docker /etc/career-form/otel
```

### 5. 비밀값 파일

| 파일 | 권한 | 내용 |
|---|---|---|
| `/etc/career-form/otel/prod.env`(개발은 `dev.env`) | root:docker 0640 | 트레이스를 보낼 주소와 인증 헤더. 이름은 [트레이스 운영](monitoring/tempo/README.md)에 있다. 운영은 GC 로그를 켜는 `JAVA_TOOL_OPTIONS`도 있다 |
| `/etc/career-form-monitoring/secrets/ingest-password` | 0600 | 수집 인증 암호. 모니터링 서버의 같은 파일과 값이 같아야 한다 |
| `/etc/career-form-monitoring/alloy.env` | 0600 | 비밀값은 아니다. `MONITORING_PRIVATE_IP=10.0.0.35`와 위 표의 `HOST_INSTANCE` |

DB 접속 주소와 API 키는 서버에 두지 않는다. GitHub Environment에 있고 배포할 때 들어온다.

```bash
sudo docker compose -p career-form-alloy --env-file /etc/career-form-monitoring/alloy.env \
  -f /opt/career-form/monitoring-alloy/compose.yaml up -d
```

### 6. 인증서

저장소의 Nginx 설정에는 certbot이 넣은 인증서 줄이 있어서, 인증서를 받기 전에는 Nginx가 설정을 거절한다. 그 줄을 빼고 시작해 인증서를 받은 뒤 저장소의 설정으로 바꾼다. 아래 `role`과 `domain`은 위 표의 값이다.

```bash
role=production; domain=career-form.duckdns.org
sudo rm -f /etc/nginx/sites-enabled/default
for file in infra/nginx/"$role"/*.conf; do
  sed '/# managed by Certbot/d' "$file" | sudo tee "/etc/nginx/conf.d/$(basename "$file")" >/dev/null
done
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d "$domain" --no-redirect
sudo cp infra/nginx/"$role"/*.conf /etc/nginx/conf.d/
sudo nginx -t && sudo systemctl reload nginx
sudo certbot renew --dry-run
```

도메인이 이 서버의 탄력적 IP를 가리켜야 인증서를 받을 수 있다. HTTP 주소로 관리 화면을 쓰는 사람이 있어 HTTPS로 넘기지 않는다(`--no-redirect`).

### 7. 러너

1. 저장소 설정 → Actions → Runners → New self-hosted runner에서 Linux ARM64를 고르고, 화면에 나온 내려받기와 해시 확인 명령을 `github-runner` 계정의 `/home/github-runner/actions-runner`에서 실행한다.
2. `./config.sh`에 화면의 등록 토큰과 위 표의 이름, 라벨을 넣는다. 같은 이름이 남아 있으면 `--replace`를 붙인다.
3. 서비스로 켠다: `sudo ./svc.sh install github-runner && sudo ./svc.sh start`
4. GitHub의 Runners 화면에 `Idle`로 보이면 위 표의 배포 워크플로를 손으로 실행한다. 방법은 [릴리스 운영 절차](RELEASE.md)에 있다.

### 8. 확인 명령

```bash
sudo bash infra/scripts/bootstrap-app-host.sh --check
sudo docker ps --format '{{.Names}} {{.Status}}'
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:18080/actuator/health
curl -s -o /dev/null -w '%{http_code}\n' https://career-form.duckdns.org/api/v1/notifications/vapid-public-key
sudo python3 infra/scripts/compare-server-config.py --role production --commit "$commit"
```

두 요청이 200이고 마지막 명령이 종료 코드 0이면 끝이다. 개발은 주소를 `https://career-form-dev.duckdns.org/actuator/health`로, 마지막 명령을 `--role development`로 바꾼다. Grafana에서 이 서버의 지표와 로그가 들어오는지도 확인한다.

## DB 서버

### 1. 사양

`t4g.small`, Ubuntu 24.04 LTS arm64. 사설 IP를 직접 적고, IMDSv2를 필수로, 종료 보호를 켬으로 둔다. 키 페어는 고르지 않는다. 패키지를 받고 백업을 올리려면 밖으로 나가는 통신이 필요해서 퍼블릭 IP 자동 할당을 켠다. 들어오는 통신은 보안 그룹이 앱 서버의 27017만 허용한다.

### 2. 디스크

루트 gp3 16GB, 암호화. 스왑 1GB는 직접 만든다.

```bash
sudo fallocate -l 1G /swapfile-cf && sudo chmod 600 /swapfile-cf
sudo mkswap /swapfile-cf && sudo swapon /swapfile-cf
echo '/swapfile-cf none swap sw 0 0' | sudo tee -a /etc/fstab
```

### 3. 역할

`ec2-project`. 백업 버킷을 읽고 쓰며, 백업 스크립트의 `--check`가 이 이름을 확인한다.

### 4. 설치 스크립트

먼저 커널을 바꾼다. 고정한 MongoDB 8.0.26은 커널 6.19 이상에서 시작하지 않는데, 2026-12에 받은 Ubuntu 이미지의 커널은 7.0이었다.

```bash
uname -r
sudo apt-get update && sudo apt-get install -y linux-aws-lts-24.04
dpkg -l 'linux-image-*' | awk '/^ii/ {print $2}'
```

목록에 나온 6.19 이상 커널 패키지를 지우고 재부팅한 뒤, `uname -r`이 6.8로 시작하는지 본다. 그다음 설치한다.

```bash
sudo env BOOTSTRAP_CONFIRM=APPLY_MONGODB_HOST bash infra/scripts/bootstrap-mongodb-host.sh --apply
sudo cp infra/mongodb/compose.yaml /opt/career-form/mongodb/compose.yaml
sudo install -m 0755 infra/scripts/mongodb-compose.sh /usr/local/sbin/career-form-mongodb
sudo install -d -m 0755 /opt/career-form/mongodb-observation /opt/career-form/monitoring-db
sudo cp infra/scripts/mongodb-host-state.py /opt/career-form/mongodb-observation/
sudo cp infra/monitoring/mongodb/compose.yaml infra/monitoring/mongodb/config.alloy /opt/career-form/monitoring-db/
sudo install -d -m 0700 /var/lib/career-form/alloy-db /var/lib/career-form/mongodb-observation /etc/career-form-monitoring-db/secrets
sudo cp infra/monitoring/mongodb/host-state.service infra/monitoring/mongodb/host-state.timer /etc/systemd/system/
```

백업 도구와 타이머는 [백업과 복구 문서](mongodb/BACKUP.md)의 "호스트 설치"로 넣는다. 타이머는 데이터를 복구한 뒤에 켠다.

### 5. 비밀값 파일

| 파일 | 권한 | 내용 |
|---|---|---|
| `/etc/career-form/mongodb.env` | 0600 | root 계정 이름과 비밀번호(`MONGO_INITDB_ROOT_USERNAME`, `MONGO_INITDB_ROOT_PASSWORD`) |
| `/etc/career-form/mongodb-backup.env` | 0600 | 백업 계정과 버킷. 채울 항목은 백업과 복구 문서에 있다 |
| `/etc/career-form/mongodb-backup-recipients.txt` | 0644 | 비밀값은 아니다. 백업을 암호화하는 공개키 |
| `/etc/career-form-monitoring-db/secrets/mongodb-uri` | 0600 | 모니터링 전용 계정의 접속 주소. 줄바꿈 없이 저장한다 |
| `/etc/career-form-monitoring-db/secrets/ingest-password` | 0600 | 모니터링 서버의 같은 파일과 값이 같아야 한다 |
| `/etc/career-form-monitoring-db/alloy.env` | 0600 | 비밀값은 아니다. `HOST_INSTANCE=career-db`, `MONITORING_PRIVATE_IP=10.0.0.35`, `MONGODB_DEV_DATABASE`, `MONGODB_PROD_DATABASE` |
| `/etc/career-form-monitoring-db/host-state.env` | 0600 | 비밀값은 아니다. `MONGODB_CONTAINER=mongodb-mongodb-1`, `MONGODB_STATE_DIR`, `MONGODB_DATA_DIR` |

파일을 넣은 뒤 MongoDB를 시작하고 데이터를 복구한다.

```bash
sudo env MONGODB_PROJECT_NAME=mongodb MONGODB_BIND_IP=10.0.100.13 career-form-mongodb --up
```

1. 백업과 복구 문서의 "운영 복구 절차"로 버킷의 마지막 백업을 되살리고 계정을 다시 만든다.
2. 관측을 켠다.

   ```bash
   sudo systemctl daemon-reload && sudo systemctl enable --now host-state.timer
   sudo docker compose -p career-form-alloy-db --env-file /etc/career-form-monitoring-db/alloy.env \
     -f /opt/career-form/monitoring-db/compose.yaml up -d
   ```

3. 백업을 한 번 손으로 실행해 성공하면 백업 타이머를 켠다.

### 6. 인증서

필요 없다. 이유: 앱 서버만 사설 주소로 접속하고, 밖에 여는 HTTPS 주소가 없다.

### 7. 러너

필요 없다. 이유: 배포 워크플로가 DB 서버에 배포하지 않는다. DB 서버의 설정은 사람이 반영한다.

### 8. 확인 명령

```bash
uname -r
sudo bash infra/scripts/bootstrap-mongodb-host.sh --check
sudo docker ps --format '{{.Names}} {{.Status}}'
sudo python3 /opt/career-form/mongodb-backup/mongodb-backup.py --check
systemctl list-timers mongodb-backup.timer host-state.timer
sudo sh -c 'set -a; . /etc/career-form-monitoring-db/alloy.env; python3 infra/scripts/validate-mongodb-monitoring.py'
sudo python3 infra/scripts/compare-server-config.py --role db --commit "$commit"
```

MongoDB 컨테이너가 `healthy`이고, 백업 점검이 모두 `ok`이며, 마지막 두 명령이 종료 코드 0이면 끝이다.

## 모니터링 서버

이 서버의 데이터는 백업하지 않는다. 디스크를 잃으면 지난 지표(14일), 로그(7일), 트레이스(1일)와 Grafana 계정이 사라지고 계정은 다시 만들어야 한다. 대시보드와 알림 규칙은 저장소에 있어 그대로 돌아온다.

### 1. 사양

`t4g.small`, Ubuntu 24.04 LTS arm64. 사설 IP를 직접 적고, IMDSv2를 필수로, 종료 보호를 켬으로 둔다. 키 페어는 고르지 않는다.

### 2. 디스크

루트 gp3 20GB, 암호화. 스왑 2GB는 직접 만든다.

```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

### 3. 역할

`career-form-app`. Session Manager 접속에만 쓴다.

### 4. 설치 스크립트

```bash
sudo env BOOTSTRAP_CONFIRM=APPLY_MONITORING_HOST bash infra/scripts/bootstrap-monitoring-host.sh --apply
tar -C infra/monitoring --exclude='*.md' --exclude='./mongodb' -c . \
  | sudo tar -x -C /opt/career-form/monitoring --no-same-owner
```

데이터 폴더를 컨테이너마다 다른 소유자로 만드는 명령은 [모니터링 운영](monitoring/README.md)의 "중앙 설정 복사와 영속 경로"에 있다. 트레이스 폴더는 [트레이스 운영](monitoring/tempo/README.md)의 "중앙 호스트 준비"에 있다. 빠뜨리면 해당 컨테이너가 시작하지 못한다.

### 5. 비밀값 파일

| 파일 | 권한 | 내용 |
|---|---|---|
| `/etc/career-form-monitoring/secrets/grafana-password` | 0644 | Grafana 관리자 암호. 첫 시작 때만 쓰인다 |
| `/etc/career-form-monitoring/secrets/grafana.env` | 0600 | `DISCORD_WEBHOOK_URL`, 품질 통계를 읽는 `QUALITY_DEV_*`와 `QUALITY_PROD_*` |
| `/etc/career-form-monitoring/secrets/ingest-password` | 0600 | 수집 인증 암호. 새로 만들면 앱과 DB 서버의 같은 파일, 앱 서버의 트레이스 인증 헤더도 함께 바꾼다 |
| `/etc/career-form-monitoring/secrets/ingest.htpasswd` | 0644 | 위 암호의 해시 |
| `/etc/career-form-monitoring/config.env` | 0600 | 비밀값은 아니다. `MONITORING_PRIVATE_IP=10.0.0.35`, `MONITORING_PUBLIC_URL` |

0644인 두 파일은 컨테이너의 일반 계정이 읽어야 해서이고, 폴더는 root만 들어간다. 만드는 명령은 모니터링 운영 문서의 "사람이 준비하는 비밀 설정"에 있다.

```bash
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env \
  -f /opt/career-form/monitoring/compose.yaml --profile tracing up -d
```

### 6. 인증서

필요 없다. 이유: 도메인을 붙이지 않았고 Grafana를 HTTP 주소로 쓴다. 로그인이 암호화되지 않으므로 다른 곳에서 쓰는 비밀번호를 쓰지 않는다.

### 7. 러너

필요 없다. 이유: 배포 워크플로가 모니터링 서버에 배포하지 않는다. 설정은 사람이 반영한다.

### 8. 확인 명령

```bash
sudo bash infra/scripts/bootstrap-monitoring-host.sh --check
sudo docker ps --format '{{.Names}} {{.Status}}'
curl -fsS --max-time 10 http://127.0.0.1:3000/api/health
sudo python3 infra/scripts/compare-server-config.py --role monitoring --commit "$commit"
```

컨테이너 6개(Grafana, Prometheus, Loki, Tempo, 수집 Nginx, 호스트 지표)가 떠 있고 마지막 명령이 종료 코드 0이면 끝이다. Grafana에 로그인해 알림 규칙이 60개인지, 서버 4대의 지표가 들어오는지 확인한다.

## 서버 설정이 저장소와 같은지 보는 방법

서버의 설정을 바꾼 뒤와 release PR을 병합하기 전에 서버 4대에서 실행한다. 스크립트 하나만 받으면 되고, 서버의 파일은 바꾸지 않는다.

```bash
commit=<커밋 40자리>
folder=$(mktemp -d)
curl -fsSL "https://raw.githubusercontent.com/woowacourse-teams/2026-career-form/$commit/infra/scripts/compare-server-config.py" \
  -o "$folder/compare-server-config.py"
sudo python3 "$folder/compare-server-config.py" --role <production|development|db|monitoring> --commit "$commit"
echo "종료 코드 $?"
```

| 종료 코드 | 뜻 | 할 일 |
|---|---|---|
| 0 | 같다 | 없음 |
| 1 | 다른 파일이 있다. 이름과 "다름", "서버에만 있음", "저장소에만 있음"이 나온다 | 저장소가 맞으면 서버에 다시 반영한다. 서버가 맞으면 저장소에 옮긴다 |
| 2 | 비교하지 못했다 | 커밋, 서버 종류, `sudo`를 확인한다 |

서버에서 급히 고친 값을 바로 옮길 수 없으면 `infra/server-config.toml`의 허용 목록에 이유를 적고, 저장소에 옮긴 뒤 지운다. 설정을 바꾸기 전에 남기는 사본은 비교하는 폴더 밖에 둔다. 안에 두면 "서버에만 있음"으로 나온다.
