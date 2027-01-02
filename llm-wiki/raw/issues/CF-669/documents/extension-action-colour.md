# 확장의 주 동작 색과 온보딩 버튼

> Issue: [CF-669](https://github.com/woowacourse-teams/2026-career-form/issues/669)
> Collected: 2027-01-02
> Approval-Digest: bf3b389744962af9f508b12a32b9f50fc44896d5c8295a3dc4c494de053b9db8
> Source-Revision: 74388956

이 문서는 CF-547의 시각 체계에서 주 동작 색만 바꾼다.

## 색

확장의 주 동작 색은 #0f62fe, 올리거나 누른 색은 #0a4fd6다. 이전 남색이 흐려 보인다는 팀 의견으로 바꿨다. 공개 사이트는 이전 색을 쓴다. 온보딩은 모서리 14px를 쓰고 보조 버튼을 회색이나 테두리로 두어 파랑이 다음 동작 하나만 가리키게 한다.

## 지키는 것

온보딩의 `--action`과 `extension-theme.css`의 `--color-action`은 같은 값이어야 하고, 글자와 바탕의 대비는 4.5:1 이상이어야 한다. `frontend/src/styles/extension-theme.test.ts`가 둘을 확인한다. 기준 값은 루트 `DESIGN.md`에 적는다.
