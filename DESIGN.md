---
name: Career Form
colors:
  page: '#f6f7f9'
  surface: '#ffffff'
  surface-muted: '#eaf6fd'
  soft: '#d6f0fd'
  soft-hover: '#c2e7fb'
  sky: '#b1e5fd'
  action: '#0f62fe'
  action-strong: '#0a4fd6'
  on-action: '#ffffff'
  text: '#2e4a5d'
  text-strong: '#13293a'
  text-muted: '#506a7d'
  border: '#d2e7f2'
  border-strong: '#a6cde2'
  field-border: '#5b8aa6'
  success: '#24724f'
  warning: '#34536b'
  danger: '#b3261e'
typography:
  family: Pretendard Variable, Pretendard, system sans-serif
  heading:
    fontWeight: 800
  body:
    fontSize: 16px
    fontWeight: 400
    lineHeight: 1.6
  button:
    fontWeight: 700
rounded:
  control: 12px
  card: 20px
  pill: 999px
components:
  button-primary:
    backgroundColor: '#0f62fe'
    hoverBackgroundColor: '#0a4fd6'
    textColor: '#ffffff'
    rounded: 999px
    shadow: 0 10px 20px -10px rgb(17 58 92 / 70%), inset 0 -3px 0 rgb(0 0 0 / 15%)
  button-soft:
    backgroundColor: '#d6f0fd'
    hoverBackgroundColor: '#c2e7fb'
    textColor: '#13527e'
    rounded: 999px
    shadow: inset 0 -3px 0 rgb(17 58 92 / 10%)
---

# Career Form 디자인 체계

## 한눈에 보기

Career Form의 확장 화면은 중립적인 옅은 회색 바탕 위에 흰 카드, 선명한 파랑 동작 버튼, 하늘색 강조, 카피바라 캐릭터를 함께 쓴다. 그림자는 얇게 쓰고 카드는 테두리로 구분한다. 확장 화면(온보딩, 프로필 관리, 팝업, 지원서 옆 패널, 자동 기입 결과)이 이 팔레트를 함께 쓴다. 공개 사이트(랜딩, 기술 소개, 정책)는 바탕과 글자 색이 같고, 동작 색만 이전 값(`brand.module.css`)을 쓴다. 확장의 동작 색은 이전 남색이 흐려 보인다는 의견으로 CF-669에서 바꿨다. 이전에 확장 화면에만 쓰던 회색·파랑 체계(#387)는 CF-547에서 걷어냈다.

## 값이 있는 곳

| 화면 | 값을 정의한 파일 |
|---|---|
| 공개 사이트 | `frontend/site/landing/brand.module.css`의 `.brand` |
| 확장 온보딩 | `frontend/entrypoints/onboarding/flow/Flow.module.css`의 `.flow` |
| 그 밖의 확장 화면 | `frontend/src/styles/extension-theme.css` |

`frontend/src/styles/theme.css`는 공개 사이트와 확장이 함께 불러오는 기본 토큰이다. 확장 화면은 `extension-theme.css`가 그 값을 덮어쓴다. 지원서 옆 패널은 Shadow DOM 안에서 그려지므로 덮어쓰는 값마다 `!important`를 붙인다.

## 색

- 바탕은 `page`, 카드와 입력칸은 `surface`, 선택되거나 강조할 영역은 `surface-muted`를 쓴다.
- 누를 수 있는 주된 동작은 `action`, 눌렀거나 올렸을 때는 `action-strong`을 쓴다.
- 글자는 본문 `text`, 제목 `text-strong`, 보조 설명 `text-muted`를 쓴다.
- 성공 `success`, 주의 `warning`, 오류 `danger`는 상태를 알릴 때만 쓴다.
- 글자와 바탕은 4.5:1 이상, 입력칸 테두리와 바탕은 3:1 이상을 지킨다. `frontend/src/styles/extension-theme.test.ts`가 토큰 쌍을 계산해 확인한다.

## 버튼

- 주 버튼: 파랑 바탕, 흰 글자, 알약 모서리, 아래쪽이 살짝 눌린 그림자. 화면마다 가장 중요한 동작 하나에만 쓴다.
- 보조 버튼: 옅은 하늘색 바탕, 남색 글자, 같은 모서리와 약한 눌림 그림자.
- 글자 버튼: 바탕 없이 남색 글자. 건너뛰기나 되돌리기처럼 비중이 낮은 동작에 쓴다.
- 온보딩: 모서리 14px. 보조 버튼은 회색 바탕이나 테두리만 써서 파랑이 다음 동작 하나만 가리키게 한다. 올리면 떠오르고 누르면 눌리는 효과를 모든 버튼에 둔다. 이전·건너뛰기·다음은 창 아래 고정한 줄에 둔다.
- 확장 화면은 `--shadow-button-primary`, `--shadow-button-soft`, `--weight-button`, `--color-soft` 토큰으로 이 모양을 받는다.

## 공개 사이트와 함께 쓰는 스타일

`frontend/src/` 아래 스타일과 `frontend/entrypoints/sidepanel/App.module.css`는 공개 사이트의 체험 화면도 불러온다. 이 파일들은 확장 전용 토큰을 `var(--토큰, 기존 값)` 형태로 읽는다. 사이트는 그 토큰을 정의하지 않으므로 기존 값으로 그려진다. 확장에서만 불러오는 스타일(`entrypoints/options`, `entrypoints/popup`, `entrypoints/onboarding`)은 fallback 없이 토큰만 읽는다.

## 캐릭터와 움직임

- 카피바라 그림은 `frontend/site/landing/assets/`와 `frontend/public/`의 파일을 쓴다. 안내 말풍선 옆, 빈 화면, 실패 화면처럼 사용자가 멈추는 자리에 둔다.
- 설명용 장면은 `frontend/entrypoints/onboarding/flow/scenes/`의 반복 타임라인으로 만든다. 장면마다 일시정지 버튼을 두고 `prefers-reduced-motion`에서는 움직이지 않는 한 장면을 보여 준다.

## 글

- 해요체로 쓰고 한 문장에 한 가지 동작만 말한다.
- 버튼 이름은 눌렀을 때 일어나는 일을 그대로 적는다.
- 개인정보가 어디에 저장되고 무엇이 서버로 가는지 말할 때는 조건을 빼고 단정하지 않는다.
