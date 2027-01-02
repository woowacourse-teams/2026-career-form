# 온보딩 단계 이름과 완료의 뜻

> Issue: [CF-669](https://github.com/woowacourse-teams/2026-career-form/issues/669)
> Collected: 2027-01-02
> Approval-Digest: bf3b389744962af9f508b12a32b9f50fc44896d5c8295a3dc4c494de053b9db8
> Source-Revision: 74388956

## 단계 이름

`onboarding_step_viewed.step`은 `intro`, `resume`, `paste`, `unreadable`, `review`, `manual`, `done`, `skipped` 가운데 하나다. 목록 밖의 값은 버린다.

## 완료와 건너뛰기

onboarding_completed는 저장을 마치고 저장 후 화면에 들어간 때만 기록한다. 건너뛰면 skipped 단계만 기록한다. 옛 단계 이름을 쓰던 PostHog 그래프는 이 버전부터 끊기므로 새 이름을 사람이 넣는다.

## 적용 경계

새 이벤트와 새 속성은 없다. 파일 이름, 붙여넣은 글, 입력한 값은 보내지 않는다. 이력서 거절은 `resume_import_failed`와 `unreadable` 단계로 보이고 이유는 보내지 않는다. 직무 저장과 알림 이벤트는 온보딩에서 더 나오지 않는다.
