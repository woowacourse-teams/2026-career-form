# 백엔드 패키지 구조와 책임 경계 (CF-40 결정 일부 대체)

## 상태
제안 (CF-40 결정 작성자·승인자 확인 전)

## 날짜
2026-12-01

## 관련 Issue
CF-452, CF-40

## 배경
CF-40은 production Java 18개를 기준으로 단순한 경계를 정했고, standalone validator 패키지를 두지 않기로 했다.
이후 회사 정책, 공급자 두 곳, 범용 분석이 더해지면서 서비스 하나가 검증·경로 판단·외부 호출·응답 조립을 함께 맡았고,
CF-40의 전제(작은 파일 수)가 더는 맞지 않게 됐다.

## 검토한 대안
- CF-40 구조를 유지하고 형식만 정리: 책임이 섞인 큰 클래스가 남는다.
- formanalysis까지 controller/service/repository 계층형으로 통일: 공급자·저장소 구현과 업무 규칙의 경계가 흐려진다.
- api/application/domain/infrastructure로 나누고 나머지 모듈은 계층형: 선택.

## 결정
- formanalysis: `api`(controller, dto, filter), `application`(service, validator, mapper, routing, policyresolver,
  correction, port), `domain`, `infrastructure`(ai/<공급자>/{client,resolver}, dns, persistence), `config`, `exception`.
- 요청·답 검증은 `application/validator`에 둔다. CF-40의 "standalone validator를 두지 않는다"를 대체한다.
- 그 밖의 모듈: controller, service, domain, repository, client, config, dto, exception.
- 유지: 공급자 중립 port를 application이 소유한다. 외부 endpoint와 성공 응답 계약은 바꾸지 않는다.
- Mongo에 클래스 전체 이름이 저장되는 타입은 옮기지 않는다.

## 결과와 남은 한계
- domain과 application이 api의 요청 DTO를 받는다.
- application 일부가 config와 infrastructure.ai의 타입을 본다.
- 파일 수가 늘어 탐색 비용이 커진다.
