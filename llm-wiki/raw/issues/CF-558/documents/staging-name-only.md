# 이름만 남은 staging과 개발 서버 기준 확인

> Issue: [CF-558](https://github.com/woowacourse-teams/2026-career-form/issues/558)
> Collected: 2026-12-20
> Approval-Digest: d5d83bd70b563fab75d90c1e870fc51d798eac4a7923eb69694e985e8bfd5ef8
> Source-Revision: 2088fa80

[승인 후보 스냅샷](approved-candidates.md)의 후보 10이다. 다섯 topic에서 스테이징 서버를 가리키던 부분만 바꾼다. 각 topic의 나머지 내용은 이전 근거를 그대로 따른다.

백엔드의 `staging` Spring 프로필은 쓰는 서버가 없고 코드, 주석, 테스트에만 남아 있다. 서버가 없으면 실행되지 않아 CF-558에서는 지우지 않았다.

| topic | 바뀐 것 |
|---|---|
| adapter-development | seeder가 도는 프로필 목록에 `staging`이 있지만 쓰는 서버는 없다 |
| resume-profile-import | 값 트레이스를 켜는 `application-staging.yml`을 쓰는 서버가 없다. 실제로 켜지는 곳은 로컬이다 |
| extension-fetch-context | 확장을 다시 불러온 뒤 하는 사람 확인은 개발 서버에서 한다 |
| extension-release | 내보내기 전에 확인하는 확장은 개발 서버의 origin으로 따로 빌드해 로컬에서 불러온다 |
| push-dispatch-load-test | 발송 시험을 하지 않는 곳은 개발 서버와 공용 MongoDB다. 공용 AWS 계정의 자원 정리 절차는 2026-12-19까지 쓰던 옛 계정 기준이다 |
