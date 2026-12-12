# 온보딩 privacy 단계 계측

## 승인된 결정

온보딩은 `privacy`로 시작하는 여섯 단계(`privacy`, `name`, `email`, `roles`, `alerts`, `usage`)이며 `onboarding_step_viewed.step`에 `privacy`가 추가됐다. 저장된 단계가 없을 때만 `privacy`에서 시작한다. 결과 화면의 다시 자동 기입도 `autofill_start_clicked`로 기록한다.

## 적용 경계

기존 퍼널은 `name`에서 시작하므로 `privacy`를 퍼널에 넣을지는 사람이 정한다. 허용 속성은 늘리지 않았다.
