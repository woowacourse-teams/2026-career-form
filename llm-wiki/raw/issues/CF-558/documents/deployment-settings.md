# 배포 워크플로와 GitHub Environment 설정

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

[승인 후보 스냅샷](approved-candidates.md)의 후보 1, 2, 10에서 배포 설정에 해당하는 부분이다. `infra/tests/test_bootstrap_scripts.py`가 CI/CD topic의 Current raw에 registry와 DB 설정 이름이 있는지 검사하므로 Source-Revision 기준의 전체 목록을 다시 적는다. 이름만 기록한다.

## 워크플로와 환경

- 서버에 배포하는 워크플로는 `deploy-development.yml`과 `deploy-production.yml` 두 개이고 GitHub Environment `development`, `production`의 값을 읽는다. 둘 다 `workflow_dispatch`가 있다.
- `deploy-staging.yml`은 `release-image.yml`(`릴리스 이미지 준비`)로 바뀌었다. 이미지를 올리는 데 필요한 저장소 설정 3개만 읽고 Environment는 쓰지 않는다.
- `staging` Environment와 DB 계정 `career_form_staging`은 쓰는 곳이 없다. 첫 운영 반영이 이상 없이 끝난 뒤 사람이 지운다.
- `deploy.sh`는 환경과 Spring 프로필의 짝으로 development:dev, production:prod만 받는다. `staging`을 넣으면 배포하지 않고 실패한다.

## 변수와 시크릿 (Source-Revision 기준 전체)

두 환경 공통은 변수 14개, 시크릿 12개다.

| 종류 | 이름 | 범위 |
|---|---|---|
| 변수 | `DOCKERHUB_IMAGE`, `CAREER_FORM_JEV_DATA_POLICY_REVIEWED` | 저장소 |
| 변수 | `BACKEND_PORT`, `SERVER_FORWARD_HEADERS_STRATEGY`, `CAREER_FORM_LLM_ENABLED` | 환경 |
| 변수 | `CAREER_FORM_QUALITY_ENABLED`, `CAREER_FORM_QUALITY_MANAGEMENT_URL`, `CAREER_FORM_QUALITY_DISCORD_ENABLED`, `CAREER_FORM_QUALITY_DISCORD_ENVIRONMENT`, `CAREER_FORM_QUALITY_SELECTION_DAYS`, `CAREER_FORM_QUALITY_SELECTION_MINIMUM_SAMPLE` | 환경 |
| 변수 | `CAREER_FORM_NOTIFICATION_ENABLED`, `CAREER_FORM_PUSH_DISPATCH_INTERVAL`, `CAREER_FORM_PUSH_CONCURRENCY` | 환경 |
| 시크릿 | `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN`, `OPENAI_API_KEY` | 저장소 |
| 시크릿 | `SPRING_MONGODB_URI`, `TYPESAFE_API_KEY`, `JUSO_API_KEY` | 환경 |
| 시크릿 | `CAREER_FORM_QUALITY_PASSWORD_HASH`, `CAREER_FORM_QUALITY_QUERY_TOKEN_HASH`, `CAREER_FORM_QUALITY_DISCORD_WEBHOOK` | 환경 |
| 시크릿 | `CAREER_FORM_PUSH_VAPID_PUBLIC_KEY`, `CAREER_FORM_PUSH_VAPID_PRIVATE_KEY`, `CAREER_FORM_PUSH_VAPID_SUBJECT` | 환경 |

`development`는 모델 평가 설정을 더 읽는다. 변수 6개(`CAREER_FORM_EVALUATION_ENABLED`, `CAREER_FORM_EVALUATION_AUTO_RUN_ENABLED`, `CAREER_FORM_EVALUATION_AUTO_RUN_TARGETS`, `CAREER_FORM_EVALUATION_OPENAI_ENABLED`, `CAREER_FORM_EVALUATION_OPENAI_DECISIONS_ENABLED`, `CAREER_FORM_EVALUATION_PERPLEXITY_ENABLED`)와 시크릿 2개(`CAREER_FORM_EVALUATION_PROVIDER_KEYS`, `PERPLEXITY_API_KEY`)다.

`deploy.sh`의 필수값은 `DEPLOY_ENVIRONMENT`, `BACKEND_IMAGE`, `BACKEND_PORT`, `SPRING_PROFILES_ACTIVE`, `SPRING_MONGODB_URI`, `OPENAI_API_KEY`로 바뀌지 않았다.

## 유지하는 보관 규칙

- self-hosted runner의 registration token은 일회성 값이며 저장소, 문서와 로그에 저장하지 않는다.
- 시크릿 값, MongoDB URI, 외부 API 키, 서버의 공인 주소는 이미지, 저장소, 문서, Issue와 PR, 실행 로그와 Wiki에 저장하지 않는다.
