# 모니터링 운영

## 구성과 현재 상태

지표, 로그, 트레이스를 모아 보여 주는 중앙 서버와, 서버마다 도는 수집기의 운영 방법이다.
서버를 처음부터 다시 만드는 순서는 [서버를 다시 만드는 순서](../REBUILD.md)에 있다.

| 역할 | 사설 주소 | 실행 구성 |
|---|---|---|
| 중앙 모니터링 | 10.0.0.35 | Grafana, Loki, Prometheus, Tempo, Nginx, 호스트 지표 Alloy |
| 개발 앱 서버 | 10.0.0.250 | backend, 수집 Alloy |
| 운영 앱 서버 | 10.0.0.22 | backend, 수집 Alloy |
| DB 서버 | 10.0.100.13 | MongoDB, 수집 Alloy. [MongoDB 관측](mongodb/README.md)을 따른다 |

네 서버 모두 Ubuntu 24.04 ARM64, t4g.small이다. 디스크는 중앙 서버가 20GB,
나머지가 16GB다. 개발 서버의 지표 이름은 `career-dev-staging`이다. 바꾸면 지난 지표와
이어지지 않아 옛 이름을 그대로 쓴다. 보안 그룹은 [CloudFormation 템플릿](../cloudformation/career-form-base.yaml)에 있다.
Nginx는 HTTP 80을 공개하고 Compose 내부의 grafana:3000으로 전달한다.
Grafana의 호스트 3000은 loopback 진단용으로 유지하며 수집 proxy는 중앙 private IP의
3100/9090에 bind한다. UI 로그인은 Grafana가 처리하고 수집용 Basic 인증과 IP 제한은
3100/9090에만 적용한다.
Loki와 Prometheus의 조회 포트는 호스트에 publish하지 않는다.
EC2 public IP는 private IP로 매핑되므로 private bind만으로 외부 차단을
보장하지 않는다. 보안 그룹에 3100/9090의 공개 규칙을 추가하지 않고,
proxy는 앱 서버 2대와 DB 서버의 IP, Basic 인증을 함께 확인한다(`ingest-allow.conf`).
수집 구간은 VPC 내부 HTTP이며 TLS 암호화는 적용하지 않았다. Basic 인증이
전송 내용의 암호화를 제공하지 않으므로 신뢰한 내부 네트워크에서만 사용한다.

## 요청 트레이스

선택적인 Java agent·Tempo·Grafana Explore 구성과 호스트 자원 검토, 활성화 및 복구는 [트레이스 운영](tempo/README.md)을 따른다.

## 수집하는 데이터

공용 MongoDB 서버 지표, 환경별 앱 풀과 호출 계측, 안전한 DB 로그 및 추가 알림은 [공용 MongoDB 관측](mongodb/README.md)의 설치와 검증 절차를 따른다. DB 호스트, 각 앱 환경과 중앙 모니터링에 각각 적용해야 하며 현재 운영 수집 상태를 의미하지 않는다.

- backend 컨테이너 stdout/stderr: 시작, API 결과, 외부 호출 결과와 기존 운영 로그.
- API_RESULT: 서버 생성 request ID, 환경, HTTP method, route pattern, 상태, 소요 시간, 예외 타입.
- EXTERNAL_RESULT: OpenAI/Jev provider, operation, 성공/실패/timeout, 소요 시간, request ID.
- DB_RESULT: MongoDB Greeting 정책 조회 결과, 소요 시간, 실패 타입. 쿼리와 문서는 기록하지 않는다.
- Actuator: 요청 수, 5xx, 평균과 p95 응답 시간, JVM heap과 GC.
- 별도 외부 호출 지표: latency histogram과 timeout counter.
- 호스트 지표: CPU, 메모리, 루트 파일시스템, load. 서버마다 한 번 수집한다.

로그는 env=dev/prod, service, 컨테이너 instance로 구분한다.
Docker label career-form.monitoring=true, env와 service가 있는 9091 노출
컨테이너만 자동 발견한다. 배포 label은 infra/compose.deploy.yaml에서 설정한다.
기존 실행 컨테이너에는 label과 관리 포트가 자동 추가되지 않는다.
백엔드 변경과 환경별 컨테이너 재배포가 끝나야 실제 수집이 시작된다.

새 관측 로그에는 raw URL, query, body, 지원서 내용, 토큰과 예외 메시지를
넣지 않는다. 기존 stdout/stderr도 수집하므로 기존 코드가 민감값을 출력하는지는
배포 전에 확인해야 한다. 모든 기존 로그의 비식별화를 보장하는 필터는 아니다.
기존 안전한 오류 로그에도 MDC request ID를 붙인다. DB_RESULT는 애플리케이션의
정책 조회 경로만 대상으로 하며 DB 서버 로그와 모든 DB command 수집은 아니다.
LLM timeout 알림은 코드가 timeout 예외를 인식한 경우에만 동작한다.

## 서버 기반 준비

명령은 모두 서버에 받아 둔 저장소 폴더(`/opt/career-form/source`)에서 사람이 실행한다.
접속과 커밋을 지정해 받는 방법은 [서버를 다시 만드는 순서](../REBUILD.md#먼저-할-일)에 있다.
`--check`의 모든 항목이 ready인지 확인하고, 신규 설치가 필요할 때만 스크립트를 검토한 뒤
`--apply`를 실행한다.

```bash
sudo bash infra/scripts/bootstrap-monitoring-host.sh --check
sudo env BOOTSTRAP_CONFIRM=APPLY_MONITORING_HOST bash infra/scripts/bootstrap-monitoring-host.sh --apply
```

bootstrap은 Ubuntu 24.04/26.04 ARM64만 허용한다. 공식 Docker apt 저장소를
사용하고 기존 Docker/containerd/runc 충돌 패키지는 자동 삭제하지 않는다.
디스크 포맷, EBS mount, swap, 방화벽, SSH 변경과 컨테이너 배포는 하지 않는다.

## 중앙 설정 복사와 영속 경로

이후 명령은 사람이 수행한다. AI는 배포하지 않는다.
시크릿을 저장소, 채팅, 명령 인자, 전체 docker inspect/config 출력에 넣지 않는다.
이미 돌고 있는 서버의 설정을 바꿀 때는 아래 "설정을 바꾸는 순서"를 따른다.

문서와 DB 서버 전용 파일은 서버에 두지 않는다.

```bash
tar -C infra/monitoring --exclude='*.md' --exclude='./mongodb' -c . \
  | sudo tar -x -C /opt/career-form/monitoring --no-same-owner
sudo install -d -m 0700 /srv/career-form-monitoring
sudo install -d -m 0700 -o 10001 -g 10001 /srv/career-form-monitoring/loki
sudo install -d -m 0700 -o 65534 -g 65534 /srv/career-form-monitoring/prometheus
sudo install -d -m 0700 -o 472 -g 472 /srv/career-form-monitoring/grafana
sudo install -d -m 0700 -o 0 -g 0 /srv/career-form-monitoring/host-metrics
sudo install -d -m 0700 -o 10001 -g 10001 /srv/career-form-monitoring/tempo
sudo install -d -m 0700 /etc/career-form-monitoring/secrets
```

UID는 고정한 이미지의 Loki와 Tempo=10001, Prometheus=nobody(65534),
Grafana=472, Alloy=root 기준이다. 기존 데이터의 소유권을 재귀 변경하거나
삭제하지 않는다. 파일 mount는 create_host_path=false이므로 누락되면 시작에 실패한다.

## 사람이 준비하는 비밀 설정

첫 설치에서만 암호를 생성한다. 기존 파일이 있으면 유지한다.

```bash
sudo sh -c 'umask 077; test -e /etc/career-form-monitoring/secrets/grafana-password || openssl rand -hex 32 > /etc/career-form-monitoring/secrets/grafana-password'
sudo sh -c 'umask 077; test -e /etc/career-form-monitoring/secrets/ingest-password || openssl rand -hex 32 > /etc/career-form-monitoring/secrets/ingest-password'
sudo sh -c 'umask 077; test -e /etc/career-form-monitoring/secrets/ingest.htpasswd || printf "alloy:%s\\n" "$(openssl passwd -apr1 -stdin < /etc/career-form-monitoring/secrets/ingest-password)" > /etc/career-form-monitoring/secrets/ingest.htpasswd'
sudo chmod 0644 /etc/career-form-monitoring/secrets/grafana-password /etc/career-form-monitoring/secrets/ingest.htpasswd
sudo test -e /etc/career-form-monitoring/secrets/grafana.env || sudo install -m 0600 /dev/null /etc/career-form-monitoring/secrets/grafana.env
sudoedit /etc/career-form-monitoring/secrets/grafana.env
```

grafana.env에는 기존 운영 알림의 DISCORD_WEBHOOK_URL=실제_웹훅_URL을 유지하고, 품질 집계를 사용하면 마지막 자동 입력 품질 절의 환경별 조회 설정을 함께 넣는다.
Grafana 암호와 htpasswd는 개별 read-only bind 파일을 비-root 프로세스가
읽을 수 있도록 0644로 두되 부모 secrets 디렉터리는 root 0700이다.
ingest-password와 grafana.env는 0600을 유지한다.
웹훅은 Grafana 환경에 주입되므로 Docker 관리자에게는 노출될 수 있다.
Docker 권한을 일반 사용자에게 추가하지 않는다.

```bash
sudoedit /etc/career-form-monitoring/config.env
```

config.env에는 아래 값을 저장한다. 시크릿은 넣지 않는다.

```dotenv
MONITORING_PRIVATE_IP=10.0.0.35
MONITORING_PUBLIC_URL=http://실제_모니터링_서버_주소/
```

MONITORING_PUBLIC_URL은 브라우저에서 사용할 실제 HTTP 주소이며 끝에 `/`를 붙인다.
서브 경로 없이 서버의 루트 주소를 사용한다. 미지정 또는 빈 값이면 Compose가 시작을
거부한다. 서버의 공개 주소가 바뀌면 이 값과 공유한 접속 URL을 함께 갱신한다.

## 중앙 스택 시작과 브라우저 접속

```bash
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing config --quiet
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing up -d
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing ps
curl --fail --max-time 10 http://127.0.0.1:3000/api/health
```

`--profile tracing`을 빼면 Tempo가 시작하지 않는다.

브라우저에서 MONITORING_PUBLIC_URL에 지정한 주소를 연다. 운영자는 초기 관리자
암호를 서버에서 직접 확인하고 조회 사용자에게는 별도의 일반 사용자 계정을 생성해 조직
역할을 Viewer로 지정한다. Server Admin 권한은 주지 않는다. 계정과 암호는 승인된
비공개 경로로 전달하고 저장소, Issue, PR에 기록하지 않는다. 조회 사용자는 해당 계정으로
로그인해 `career-form-monitoring` 대시보드를 조회한다. 익명 접근과 자체 회원 가입은
계속 비활성화한다. Viewer도 허용된 데이터 소스를 조회할 수 있으므로 신뢰할 수 있는
팀 구성원에게만 제공한다.

외부 HTTP는 로그인 정보와 세션을 암호화하지 않는다. 운영자가 허용할 접속 원본
범위를 결정하고 서버의 80 포트에 적용한다. 공유 보안 그룹이면 다른 인스턴스에 대한
영향과 변경 권한을 확인한다. 3000, 3100, 9090의 공개 인바운드 규칙은 추가하지 않는다.
HTTPS와 인증서 도입은 별도 후속 작업이다.

### 설정을 바꾸는 순서

`develop`이나 `main`에 병합해도 이 서버는 바뀌지 않는다. 운영자가 커밋을 정해 서버에
반영하고, 저장소와 같은지 확인한다. 서버의 파일을 직접 고치지 않는다. 급해서 직접
고쳤으면 저장소에 옮긴다.

1. 지금 설정의 사본을 비교하는 폴더 밖에 남긴다.

   ```bash
   monitoring_backup="/opt/career-form/monitoring-backup-$(date +%Y%m%d%H%M%S)"
   sudo cp -a /opt/career-form/monitoring "$monitoring_backup"
   printf '%s\n' "$monitoring_backup"
   ```

2. 반영할 커밋을 받아 다른 파일의 이름을 본다.

   ```bash
   sudo python3 infra/scripts/compare-server-config.py --role monitoring --commit "$commit"
   ```

3. 위 "중앙 설정 복사와 영속 경로"의 `tar` 명령으로 복사하고, "서버에만 있음"으로 나온
   파일은 사본에 있는지 확인한 뒤 폴더에서 뺀다.
4. 설정을 검사하고 바뀐 컨테이너만 다시 만든다. 아래는 Grafana 설정을 바꿨을 때다.
   `proxy.conf`나 `ingest-allow.conf`를 바꿨으면 서비스 이름을 `ingest`로, Prometheus 규칙을
   바꿨으면 `prometheus`로 바꾼다.

   ```bash
   sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing config --quiet
   sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing run --rm --no-deps ingest nginx -t
   sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing up -d --no-deps --force-recreate grafana
   curl --fail --retry 12 --retry-all-errors --retry-delay 2 --max-time 10 http://127.0.0.1/api/health
   ```

5. 2번 명령을 다시 실행해 종료 코드 0을 확인하고, Grafana에서 지표, 로그, 트레이스가
   들어오는지 본다.

실패하면 사본을 제자리에 놓고 같은 컨테이너를 다시 만든다. 영속 데이터와 계정은 지우지 않는다.

```bash
sudo mv /opt/career-form/monitoring "/opt/career-form/monitoring-failed-$(date +%Y%m%d%H%M%S)"
sudo cp -a "$monitoring_backup" /opt/career-form/monitoring
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing up -d --no-deps --force-recreate grafana
```

알림 규칙이나 데이터 소스는 파일에서 지우는 것만으로 Grafana에서 사라지지 않는다.
지울 UID를 적은 `deleteRules`나 `deleteDatasources` 파일을 한 번 읽히고 뺀다.

Grafana를 다시 만드는 동안 화면과 알림 평가가, Nginx를 다시 만드는 동안 수집까지 잠시 멈춘다.

### 고정 이미지 교체

이미지는 태그와 digest로 고정하므로 `docker compose pull`만으로는 바뀌지 않는다.
저장소의 이미지 줄을 바꾼 커밋이 머지된 뒤 운영자가 서버 compose의 같은 줄을 바꾸고
그 서비스만 다시 만든다. 아래는 `ingest`(Nginx) 기준이며 다른 서비스는 서비스 이름과
버전 확인 명령만 바꾼다.

저장소와 서버는 `compose.yaml` 하나를 쓴다. 이 컨테이너가 다른 파일을 더해 실행됐을 수
있으니, 다시 만들기 전에 실행 중인 컨테이너의 Compose 라벨로 파일 조합과 env 파일을
확인하고, 확인한 파일마다 `-f`를 붙여 같은 조합으로 실행한다. 다른 조합으로 다시 만들면 추가 파일이 더한 포트나
설정이 빠진다. 전체 inspect 출력은 시크릿을 노출할 수 있으므로 라벨만 읽는다.

```bash
sudo docker inspect career-form-monitoring-ingest-1 --format '{{index .Config.Labels "com.docker.compose.project.config_files"}}' | tr ',' '\n'
sudo docker inspect career-form-monitoring-ingest-1 --format '{{index .Config.Labels "com.docker.compose.project.environment_file"}}'
```

아래 명령은 같은 서버 bash 셸에서 순서대로 실행한다. `compose_files`는 위에서 확인한
파일 목록으로 바꾸고, env 파일이 다르면 `--env-file`도 그 경로로 바꾼다. `sudoedit`에서는
`ingest`의 `image` 줄만 저장소와 같은 태그와 digest로 바꾼다.

```bash
compose_files="-f /opt/career-form/monitoring/compose.yaml"
monitoring_backup="/opt/career-form/monitoring-backup-$(date +%Y%m%d%H%M%S)"
sudo install -d -m 0700 "$monitoring_backup"
sudo cp -a /opt/career-form/monitoring/compose.yaml "$monitoring_backup/"
printf '%s\n' "$monitoring_backup"
sudoedit /opt/career-form/monitoring/compose.yaml
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env $compose_files config --quiet
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env $compose_files pull ingest
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env $compose_files run --rm --no-deps ingest nginx -t
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env $compose_files up -d --no-deps ingest
sudo docker exec career-form-monitoring-ingest-1 nginx -v
sudo docker port career-form-monitoring-ingest-1
curl --fail --retry 12 --retry-all-errors --retry-delay 2 --max-time 10 http://127.0.0.1/api/health
```

`ingest`를 다시 만드는 동안 UI와 수집이 잠시 끊긴다. 교체 전과 같은 포트가 열렸는지
확인하고, Grafana에서 앱 호스트의 지표, 로그와 트레이스가 다시 들어오는지 본다.
실패하면 백업한 `compose.yaml`을 되돌리고 같은 조합으로 `ingest`를 다시 만든다.

```bash
sudo cp -a "$monitoring_backup/compose.yaml" /opt/career-form/monitoring/compose.yaml
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env $compose_files up -d --no-deps ingest
```

## 앱 호스트 수집기 설치

두 앱 서버에 같은 수집 파일을 복사하고 HOST_INSTANCE만 구분한다.
앱의 관리 포트 9091을 EC2 public 포트로 publish하지 않는다.
각 앱 서버의 저장소 폴더에서 사람이 실행한다.

```bash
sudo install -d -m 0755 /opt/career-form/monitoring-alloy
sudo cp infra/monitoring/alloy/* /opt/career-form/monitoring-alloy/
sudo install -d -m 0700 /var/lib/career-form/alloy /etc/career-form-monitoring/secrets
sudoedit /etc/career-form-monitoring/alloy.env
```

개발 서버에는 아래 값, 운영 서버에는 HOST_INSTANCE=career-prod를 저장한다.

```dotenv
MONITORING_PRIVATE_IP=10.0.0.35
HOST_INSTANCE=career-dev-staging
```

수집 암호는 중앙 서버의 `/etc/career-form-monitoring/secrets/ingest-password`와 같아야 한다.
사람이 중앙 서버에서 값을 확인해 앱 서버의 편집기에 직접 넣는다. 명령 인자, 채팅, 파일로
옮기지 않는다.

```bash
sudo test -e /etc/career-form-monitoring/secrets/ingest-password || sudo install -m 0600 /dev/null /etc/career-form-monitoring/secrets/ingest-password
sudoedit /etc/career-form-monitoring/secrets/ingest-password
sudo awk '{ print length }' /etc/career-form-monitoring/secrets/ingest-password
```

마지막 명령이 64 한 줄만 출력해야 한다. 암호를 바꿀 때는 중앙, 앱 서버 2대, DB 서버의
파일과 앱 서버의 트레이스 인증 헤더를 함께 바꾼다.
암호 파일의 존재와 0600 권한을 확인한 뒤 각 호스트에서 시작한다.

```bash
sudo docker compose -p career-form-alloy --env-file /etc/career-form-monitoring/alloy.env -f /opt/career-form/monitoring-alloy/compose.yaml config --quiet
sudo docker compose -p career-form-alloy --env-file /etc/career-form-monitoring/alloy.env -f /opt/career-form/monitoring-alloy/compose.yaml up -d
sudo docker compose -p career-form-alloy --env-file /etc/career-form-monitoring/alloy.env -f /opt/career-form/monitoring-alloy/compose.yaml ps
```

Alloy는 Docker socket과 host filesystem을 읽는다. socket의 :ro는 Docker API의
쓰기 호출을 막는 권한 경계가 아니다. root 수준 접근으로 취급하고 이미지와
설정을 신뢰한 경우에만 설치한다. host network는 Linux 실제 호스트에서 검증한다.
관리 포트는 host localhost에 publish하지 않아도 host network Alloy가
Docker bridge 컨테이너 IP로 scrape한다. 이 경로의 실제 서버 방화벽은 수동 확인한다.

## 대시보드와 알림

Career Form dashboard에서 env를 선택하면 로그와 backend 지표가 바뀐다.
host 선택은 env 선택과 독립이다.
알림은 dashboard 선택과 무관하게 dev와 prod 각각의 고정 쿼리로 평가한다.

| 조건 | 초기값 |
|---|---|
| backend scrape 실패 | 2분 지속 |
| 환경 수집 데이터 소실 | 30초 lookback 후 90초 지속 |
| 모니터링 루트 디스크 사용량 | 80% 이상 5분 지속 |
| 개발 서버 루트 디스크 사용량 | 95% 이상 5분 지속 |
| 운영 서버 루트 디스크 사용량 | 90% 이상 5분 지속 |
| HTTP 5xx | 최근 5분 증가량 3 이상 |
| LLM timeout | 최근 5분 증가량 1 이상 |
| 일반 API 2초 초과 | 최근 5분 증가량 3 이상, 분석 API 제외 |
| OpenAI 분석 20초 초과 | 최근 5분 증가량 3 이상 |
| 8초 timeout 외부 호출 5초 초과 | 최근 5분 증가량 3 이상. JEV는 응답 제한이 2초라 이 알림에 걸리지 않고 LLM timeout 알림으로 본다 |

메트릭 increase는 scrape 간격에 따라 보간되므로 요청 원시 개수와 완전히 같지 않다.
timeout도 첫 scrape 전에 발생하면 증가량을 놓칠 수 있다. 전용 counter는 시작 시
0으로 등록하지만 첫 기준점 이전 사건을 복구하지는 않는다.
정상 무트래픽을 장애로 보지 않으며 datasource 실행 오류는 Alerting으로 취급한다.
기본 반복은 10분이고 복구 알림을 보낸다. 배포 억제는 아직 없다.
애플리케이션 정지가 2분을 넘으면 배포 중에도 장애 알림이 올 수 있다.

실제 Discord에서 contact point Test를 실행하고 환경별 규칙과 메시지를 확인한다.
dev에서만 안전한 합성 timeout/5xx 시험을 승인해 수행한다.
prod는 서비스 중단이나 부하 없이 test notification과 정상 조회만 확인한다.
공용 모니터링 서버 자체가 죽으면 그 서버의 Grafana도 알림을 보낼 수 없다.

### 호스트 디스크 알림

`rules-hosts.json`은 `career-dev-staging`과 `career-prod`를 각각 고정 쿼리로
평가한다. `job="host"`, `mountpoint="/"`만 사용하며 호스트 지표와 규칙에
애플리케이션 `env`를 붙이지 않는다. 대시보드의 env, host 선택은 규칙 평가에 영향을 주지 않는다.
기존 `rules.json`의 `career-monitor` 80% 규칙과 오류 처리 정책은 유지한다.

두 호스트 규칙의 평가 간격은 30초다. 개발 서버는 사용률 95% 이상,
prod는 90% 이상이 5분 지속되면 장애다. 실측 사용률이 각 호스트의
임계값 미만으로 돌아오면 복구한다. `career-discord`를 사용하며
호스트 route는 `instance`별로 그룹을 분리한다. 첫 통지는 기본 30초 대기,
그룹 갱신은 1분, 반복 통지는 10분이므로 평가 시점과 수신 시점은 다르다.
메시지에는 호스트, 사용률, 호스트별 임계값과 루트 디스크 패널 링크가 포함된다.
개발 서버의 95% 알림은 남은 공간이 적어 이미지 다운로드와 로그 증가에
대응할 여유가 줄어든다.

두 호스트 규칙은 No Data와 datasource error를 `KeepLast`로 처리한다.
측정 실패를 사용률 초과나 복구로 취급하지 않고 직전 Normal, Pending,
Alerting 상태를 유지한다. Pending의 시작 시각도 유지하므로 데이터가
돌아온 뒤 임계값 이상이면 누락 구간을 포함한 경과 시간으로 장애가 될 수 있다.
직전 상태가 장애면 데이터가 없는 동안에도 10분 반복 통지가 이어질 수 있고,
측정값이 없는 메시지는 사용률을 `측정 불가`로 표시한다. 이 정책은 수집 실패
자체를 별도 Discord 알림으로 보내지 않는다. Grafana에서 alert instance의
`NoData, KeepLast`, `Error, KeepLast` 상태 사유와 Prometheus의 호스트 시계열
최신 시각을 함께 확인해야 한다. rule health가 `ok`여도 상태 사유를 확인한다.

설정 반영과 아래 운영 확인은 사람이 수행한다.

1. 모니터링 서버의 provisioning에 `rules-hosts.json`과 `policies.json`을 반영한 뒤
   Grafana의 `career-form-hosts` 그룹에서 개발 서버는 95%, 운영 서버는 90%이고
   두 규칙 모두 Pending 5분인지 확인한다.
2. 서버마다 규칙이 하나이고 각 규칙의 `instance`, 루트 mountpoint, 대시보드
   연결을 확인한다. env와 host 선택을 바꿔도 두 규칙의 대상이 유지되는지 확인한다.
3. 기존 `career-monitor`의 80%, 5분 조건을 확인하고 실제 host 시계열의 수집 상태,
   정상 사용률과 alert instance의 No Data/Error 상태 사유를 조회한다.
4. 승인된 contact point Test로 실제 Discord 수신 경로를 확인한다. 로컬 통합 시험은
   합성 exporter로 장애와 복구를 검증하므로 실제 서버 디스크를 채우지 않는다.
   웹훅, 인증값, 실제 세션은 기록하지 않는다.

로컬 시험은 실제 provisioning 쿼리의 개발 서버 94%, 95%, 96%, prod 89%,
90%, 91%, 모니터링 서버 79%, 80%, 81%와 5분 미만 초과, 5분 지속,
복구를 promtool로 검증한다. 격리된 Grafana와 mock receiver로
호스트별 장애, 복구 메시지와 KeepLast 동작을 확인하며 실제 Discord 검증은 별도다.

## 보존, 용량과 복구

Loki filesystem 데이터는 7일 retention과 compactor 삭제를 사용한다.
삭제는 비동기이며 삭제 지연도 있으므로 168시간에 모든 파일이 즉시 사라지지는 않는다.
Prometheus는 14일 retention을 사용한다. S3, cron, 별도 볼륨과 HA는 적용하지 않는다.
중앙 데이터는 /srv/career-form-monitoring 하위 루트 EBS에 남고
Alloy의 positions/WAL은 앱 호스트 /var/lib/career-form/alloy에 남는다.

중앙 memory limit 합계는 2,048MiB로 서버 메모리(2GB)와 같다. 모든 컨테이너가 동시에
한도까지 쓰면 부족하므로 스왑 2GB를 둔다. Grafana는 587MiB까지 쓴 적이 있어 768MiB로 정했다.
앱 서버의 Alloy에는 128MiB limit이 있다.
OOM 발생 시 limit만 올리지 말고 사용량을 확인한 뒤 설정 축소나
승인 가능한 인스턴스 증설을 함께 검토한다.

```bash
sudo docker stats --no-stream
free -h
df -h /
sudo du -sh /srv/career-form-monitoring/* /var/lib/docker
sudo docker compose -p career-form-monitoring --env-file /etc/career-form-monitoring/config.env -f /opt/career-form/monitoring/compose.yaml --profile tracing ps -q | xargs -r sudo docker inspect --format '{{.Name}} OOM={{.State.OOMKilled}} restarts={{.RestartCount}}'
```

첫날과 다음날 같은 시각에 Loki, Prometheus, Alloy WAL과 Docker 저장량의 증가를
비교한다. 현재 여유 공간에서 로그 7일, 메트릭 14일 증가량과 안전 여유를 계산한다.
20GB만으로 해당 보존 기간을 달성한다고 확정하지 않는다.
80% 알림 전에 용량을 검토하며 기간을 몰래 줄이는 크기 제한은 적용하지 않는다.

문제가 있으면 같은 compose와 env-file로 restart 또는 up -d를 실행한다.
정지가 필요하면 down으로 컨테이너만 내리고 bind data와 secrets를 유지한다.
-v, data 삭제, docker system prune, EBS 삭제와 포맷은 수행하지 않는다.
backend 배포와 Alloy 배포는 분리하며 기존 /actuator/health와 rollback 계약을 유지한다.

Docker 로컬 로그는 10MiB 파일 3개로 회전한다. 이 제한은 7일 보관이 아니다.
수집 proxy는 Docker DNS를 재조회하여 중앙 컨테이너 교체 뒤 바뀐 IP를 따라간다.
수집 단절 시 WAL/positions와 남아 있는 Docker 로그 범위에서 복구되며,
회전으로 사라진 로그, 첫 수집 이전 로그, 디스크 고갈 구간은 유실될 수 있다.
중앙 WAL도 디스크 제한이 없으므로 단절이 길면 앱 호스트 디스크를 확인한다.

## 검증

```bash
bash -n infra/scripts/bootstrap-monitoring-host.sh
COMPOSE_PROJECT_NAME=career-form-tests .venv/bin/python -m unittest discover -s infra/tests -p 'test_*.py'
RUN_MONITORING_INTEGRATION=1 .venv/bin/python -m unittest infra.tests.test_monitoring_runtime infra.tests.test_monitoring_alert_expressions -v
RUN_MONITORING_INTEGRATION=1 .venv/bin/python -m unittest infra.tests.test_monitoring_host_disk infra.tests.test_monitoring_disk_runtime -v
(cd backend && ./gradlew clean check bootJar)
COMPOSE_PROJECT_NAME=career-form-tests .venv/bin/python harness/scripts/verify.py
```

런타임 시험은 임시 프로젝트, 합성 secrets와 데이터를 사용하며 다른 컨테이너는
수집하지 않는다. Docker Desktop 호스트 exporter와 agent network는 fixture 경로로
바꾸므로 AWS host filesystem/방화벽 검증을 대체하지 않는다.
모의 Discord 수신은 실제 웹훅 성공을 뜻하지 않는다.
7일/14일 만료, 실제 부하, 장기 단절 복구와 10분 반복 실시간 시험은 별도 남아 있다.

- [작업 계약 Issue #131](https://github.com/woowacourse-teams/2026-career-form/issues/131)
- [Docker Ubuntu 설치](https://docs.docker.com/engine/install/ubuntu/)
- [Alloy Docker 로그 수집](https://grafana.com/docs/alloy/latest/reference/components/loki/loki.source.docker/)
- [Loki 보존 정책](https://grafana.com/docs/loki/latest/operations/storage/retention/)
- [Nginx proxy_pass와 resolver](https://nginx.org/en/docs/http/ngx_http_proxy_module.html#proxy_pass)


## CF-158 장애 분석 조회

기존 일반 로그 패널은 유지한다. 신규 패널은 선택한 env와 시간 범위를 따르며,
각 시점의 HTTP 건수는 최근 5분, 외부 호출 P95와 건수는 최근 15분 이동 구간이다.

| 패널 | 기준 |
|---|---|
| HTTP 상태 코드 추이 | 3xx, 4xx, 5xx 코드별 최근 5분 발생 건수. Actuator 제외 |
| 서버 오류 요청 | API_RESULT의 5xx |
| API 지연 기준 초과 | preparation/analyze, fields/analyze 20초, interaction-decisions 5초, 기타 2초 초과. Actuator 제외 |
| 외부 호출 실패 | EXTERNAL_RESULT의 failure 또는 timeout |
| 외부 호출 성공 P95 | provider, operation별 성공 호출만 집계 |
| 외부 호출 결과별 건수 | 성공, 실패, timeout을 각각 집계 |
| P95 표본 상태 | 성공 0건 데이터 없음, 0건 초과 20건 미만 표본 부족, 20건 이상 표본 기준 충족 |
| 환경 수집 상태 | 최근 30초 backend up의 최솟값. 실패 또는 소실은 0 |
| 선택 요청 관련 로그 | 같은 requestId의 전체 로그를 시간순으로 조회 |
| 선택 상태 코드 로그 | 선택한 3xx, 4xx, 5xx 코드의 API_RESULT |
| 관측 로그 파싱 실패 | API_RESULT의 파싱 또는 숫자 변환 오류 |

3xx는 리다이렉트이며 장애로 분류하지 않는다. 이 변경에서 기존 알림과
요청 timeout은 바꾸지 않는다. 지연 기준은 초기 조회 기준으로 운영 데이터에
따라 별도 Issue에서 조정한다.

### 요청 추적 흐름

1. 환경과 시간 범위를 선택하고 상태 코드 추이 또는 필터 적용 로그 패널을 확인한다.
2. 상태 코드 그래프의 데이터 링크를 선택하면 해당 코드 로그 패널로 이동한다.
3. 로그 행을 펼치고 Links의 `관련 요청 로그`를 선택하면 같은 환경과 시간 범위의
   requestId 관련 로그를 새 탭에서 조회한다.
4. 관련 로그에는 상태 코드, 지연과 외부 실패 필터를 적용하지 않는다. 정상 외부 호출도
   포함해 시간순으로 확인한다. 원문 URL, query, body는 새로 기록하지 않는다.
5. 상단 requestId와 조회 상태 코드 입력을 비우면 해당 조회가 초기화된다.
   빈 requestId는 전체 로그를 조회하지 않는다. UUID 형식 requestId가 없는 행은
   요청 연결을 제공하지 않는다.

신규 로그 패널의 최대 조회량은 각각 500줄이다. 최신 요청 패널은 최신 500줄,
관련 로그 패널은 선택 시간 범위의 처음 500줄이며 전체 건수가 아니다.
필요하면 시간 범위를 좁힌다. 일반 로그 패널의 기존 조회 설정은 유지한다.

결과 없음은 Grafana의 No data, 쿼리 실패는 패널 오류로 표시된다. 파싱 실패 패널에
로그가 있으면 필터 패널에서 누락될 수 있으므로 일반 로그 원문을 확인한다.
환경 수집 상태와 기존 scrape 상태로 backend 메트릭 수집을 확인할 수 있지만,
이 값이 정상이더라도 Loki 로그 전송이 정상임을 보장하지 않는다.

### P95 해석과 계측

외부 호출 Timer의 percentile histogram은 100ms에서 60초 범위로 구성하고 기존
5초, 20초 SLO 버킷을 유지한다. 호출 시간 상한을 바꾸는 설정은 아니다.
범위 밖 지연의 P95 정밀도는 제한되며, 기본 OpenAI 30초와 OpenAI 상호작용 8초를
고려한 초기 범위다. 런타임 timeout을 크게 바꿀 때는 버킷 범위도 함께 검토한다.

P95는 성공 호출의 추정 분위수이며 실패, timeout을 제외한다. 결과별 건수를
함께 확인해야 실패가 증가하는 상황을 놓치지 않는다. 성공 호출이 없으면
0초로 표시하지 않는다. 20건은 통계적 신뢰 보장이 아닌 초기 표본 표시 기준이다.
건수는 Prometheus counter 증가량 추정값이므로 소수가 될 수 있다. 첫 scrape 이전
호출과 초기 표본 부족은 기존 관측 한계에 포함된다. 설정 반영 직후에는 기존의
성긴 버킷과 신규 버킷 구간이 섞일 수 있으므로 15분 구간이 채워진 뒤 해석한다.

### 설정 반영과 복구

서버 반영은 운영자가 수행한다. develop/main 머지로 중앙 설정이 자동 갱신되지 않는다.

위 "설정을 바꾸는 순서"를 따른다. 백엔드의 히스토그램 보강은 앱 배포 절차로 환경마다 따로
반영한다. 반영한 뒤 Viewer로 패널, 환경과 시간 보존, 상태 코드 연결, requestId 연결, 빈 선택
초기화, P95 표본 표시, 기존 로그와 알림을 확인한다.

### 로컬 재현

격리한 합성 Docker 스택과 Promtool로 조회를 검증한다.

```bash
RUN_MONITORING_INTEGRATION=1 .venv/bin/python -m unittest infra.tests.test_monitoring_diagnostics_metrics infra.tests.test_monitoring_diagnostics_runtime -v
```

브라우저 검증은 별도 임시 디렉터리에 설치한 Playwright와 Chromium을 사용한다.
저장소 의존성을 추가하지 않는다. 아래 경로는 로컬 설치 위치로 지정한다.

```bash
RUN_MONITORING_INTEGRATION=1 MONITORING_PLAYWRIGHT_MODULE=/absolute/path/to/node_modules/playwright MONITORING_BROWSER_EXECUTABLE=/absolute/path/to/chromium .venv/bin/python -m unittest infra.tests.test_monitoring_diagnostics_runtime.MonitoringDiagnosticsRuntimeTest.test_browser_request_links_preserve_environment_time_and_reset_filters -v
```

브라우저 옵션을 지정하지 않으면 해당 시험은 skip된다. 로그인은 격리 스택의
합성 계정만 사용하며 실제 운영 계정, 브라우저 세션과 Discord webhook은 사용하지 않는다.
## 자동 입력 품질 대시보드

`Career Form 자동 입력 품질`은 기존 운영 대시보드와 별도로 제공된다. 경로별 주요 비율, 사람 참고 커버리지, 버전별 추이, 실패, 보류, 표본, 미관측, AI 호출, 지연 순서다. 환경은 전용 데이터 소스로 선택하며 기간, 사이트, 버전과 화면 구조로 좁힐 수 있다. 빈 값은 0%가 아니고, 사람의 필드 수 등록은 정확도 검증이 아니다.

Grafana는 고정 버전 Infinity 4.1.1을 시작 전에 설치한다. 인터넷에서 플러그인을 내려받을 수 있어야 한다. 신규 데이터 소스는 JSONata backend parser로 집계 API를 호출하고 조회 토큰은 `secureJsonData`에 보관한다. 설치와 운영 적용은 사람이 수행한다.

운영 담당자는 `/etc/career-form-monitoring/secrets/grafana.env`에 환경별 `QUALITY_DEV_API_ORIGIN`, `QUALITY_PROD_API_ORIGIN`과 대응하는 `QUALITY_DEV_QUERY_TOKEN`, `QUALITY_PROD_QUERY_TOKEN`을 설정한다. origin은 백엔드의 HTTP origin이고 query 토큰은 해당 백엔드의 `CAREER_FORM_QUALITY_QUERY_TOKEN_HASH`와 대응하는 별도 임의 토큰이다. 공용 관리 비밀번호를 사용하지 않는다. 미설정 환경의 조회는 준비된 데이터로 해석하지 않는다.

기존 운영 알림 웹훅은 그대로 유지한다. 필드 수 확인 요청은 백엔드의 `CAREER_FORM_QUALITY_DISCORD_WEBHOOK`으로 새 채널에 보낸다. 처음에는 `CAREER_FORM_QUALITY_DISCORD_ENVIRONMENT=prod` 한 환경에서만 활성화한다.

설정과 분모, 보존, 발송 기준은 [자동 입력 품질 운영 문서](../../backend/docs/autofill-quality.md)를 참고한다. 합성 환경 검증은 `RUN_QUALITY_INTEGRATION=1`과 `RUN_QUALITY_DASHBOARD_INTEGRATION=1`로 각각 실행한다. 관리 화면 브라우저 검증은 `QUALITY_PLAYWRIGHT_MODULE`에 격리된 Playwright 경로를 지정한다. 실제 운영 적용과 실제 수신 확인은 자동 검증과 별개다.
