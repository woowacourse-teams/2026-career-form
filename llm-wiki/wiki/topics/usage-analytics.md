# 선택적 이용 계측

> Topic: usage-analytics
> Status: Current
> Current: [CF-669 온보딩 단계 이름과 완료의 뜻](../../raw/issues/CF-669/documents/onboarding-step-names.md)
> History: [CF-147 선택적 이용 계측과 개인정보 경계](../../raw/issues/CF-147/documents/usage-analytics.md), [CF-193 첫 자동 기입 클릭률 계측](../../raw/issues/CF-193/documents/usage-analytics.md), [CF-271 Greeting 가져오기 진입과 저장 완료 계측](../../raw/issues/CF-271/documents/usage-analytics.md), [CF-349 공고 알림 구독·표시·공지함 계측](../../raw/issues/CF-349/documents/usage-analytics.md), [CF-361 Greeting 가져오기 노출 계측](../../raw/issues/CF-361/documents/usage-analytics.md), [CF-395 받을 직무 저장 계측](../../raw/issues/CF-395/documents/usage-analytics.md), [CF-431 온보딩 단계 진입과 완료 계측](../../raw/issues/CF-431/documents/usage-analytics.md), [CF-463 공고 저장 계기 계측 정정](../../raw/issues/CF-463/documents/usage-analytics.md), [CF-470 이력서 가져오기 계측과 Greeting 가져오기 진입 시점](../../raw/issues/CF-470/documents/usage-analytics.md); [CF-479 Greeting 가져오기 이벤트 제거](../../raw/issues/CF-479/documents/usage-analytics-greeting-import-events-removed.md); [CF-547 온보딩 privacy 단계 계측](../../raw/issues/CF-547/documents/usage-analytics-privacy-step.md); [CF-669 온보딩 단계 이름과 완료의 뜻](../../raw/issues/CF-669/documents/onboarding-step-names.md)
> Updated: 2027-01-02

## 현재 상태

CF-669부터 온보딩 단계 이름은 `intro`, `resume`, `paste`, `unreadable`, `review`, `manual`, `done`, `skipped`다. `onboarding_completed`는 저장을 마친 때만 기록하고 건너뛰기는 `skipped` 단계로 구분한다. 옛 단계 이름의 그래프는 이 버전부터 끊긴다. 직무 저장과 알림 이벤트는 온보딩에서 나오지 않는다. 근거는 [CF-669 온보딩 단계 이름과 완료의 뜻](../../raw/issues/CF-669/documents/onboarding-step-names.md)를 따른다. 아래의 여섯 단계와 사용법 도달 설명은 더 유효하지 않다.

CF-547부터 온보딩은 `privacy`로 시작하는 여섯 단계이고 `onboarding_step_viewed.step`에 `privacy`가 추가됐다. 결과 화면의 다시 자동 기입도 `autofill_start_clicked`로 기록한다. 근거는 [CF-547 온보딩 privacy 단계 계측](../../raw/issues/CF-547/documents/usage-analytics-privacy-step.md)를 따른다.

CF-479에서 `greeting_import_offered`, `greeting_import_viewed`, `greeting_import_saved` 이벤트와 온보딩 단계 값 `greeting`을 제거했다. 기존 대시보드의 해당 지표는 제거 시점부터 끊긴다. 근거는 [CF-479 Greeting 가져오기 이벤트 제거](../../raw/issues/CF-479/documents/usage-analytics-greeting-import-events-removed.md)를 따른다. 아래의 Greeting 가져오기 계측 설명은 더 유효하지 않다.

핵심 지표는 확장 온보딩 최초 진입 후 24시간 이내 익명 사용자별 자동 기입 클릭률이며 7일 클릭률은 보조 지표다. 클릭과 열기 결과를 구분한다. 확장 온보딩은 단계 진입을 `onboarding_step_viewed`(속성 `step`은 여섯 단계 이름 중 하나)로, 사용법 단계 도달을 `onboarding_completed`로 기록하며, 시작 목적 선택 화면과 단계형 등록이 없어져 `onboarding_autofill_selected`, `onboarding_postings_selected`, `quick_profile_skipped`, `quick_profile_viewed`는 더 기록하지 않는다(CF-431). 첫 저장은 온보딩 이름·이메일 단계, 전체 편집과 Greeting 가져오기의 실제 비어 있지 않은 저장 성공 스냅샷에서 기록한다. 최초 진입·첫 저장은 백그라운드가 로컬 익명 ID별로 중복 방지하며 재전송 시 최초 발생 시각을 보존한다. 프로필 값·지원서 입력값·전체 URL은 계측하지 않는다.

지원서 안 패널이 열릴 때 설치된 정책이 Greeting 폼으로 인식하면 `greeting_import_offered`를 한 번 기록한다. 이 이벤트가 가져오기 깔때기의 분모이며, `greeting_import_viewed`와 `greeting_import_saved`는 그 아래 단계다. 노출은 마운트 시 실행 정책을 한 번 준비해 판단하고, 정책 로드 실패나 비인식 페이지에서는 기록하지 않으며 버튼 클릭 시 정책 요청과 겹치면 요청 하나를 공유한다. Greeting 가져오기는 출처 고르기에서 지원서 화면을 골라 검토 화면을 연 시점의 `greeting_import_viewed`와 저장 성공 시점의 `greeting_import_saved`를 기록한다(CF-470부터 `프로필 가져오기` 메뉴는 출처 고르기를 먼저 연다). viewed는 읽기 성공을 뜻하지 않고, 취소, 실패, 충돌과 중복 클릭은 saved로 기록하지 않는다. 가져오기 저장은 `saveIfUnchanged` 비교 저장을 유지하도록 `useProfileSaveTracking`으로 감싸지 않고 `PageImport`가 저장 성공 스냅샷에서 직접 기록한다. reader가 지원서 안 패널에만 주입되어 가져오기 이벤트의 `surface`는 `in_page_panel`만 발생한다.

이력서 파일 가져오기는 `resume_import_viewed`(파일을 고른 시점), `resume_import_saved`(고른 값의 저장 성공), `resume_import_failed`(파일 거절, 초안 실패, 저장 실패)를 기록한다. 속성은 `surface`와 지원서 안 패널의 `page_host`뿐이고 파일 이름, 글자, 값은 싣지 않는다(CF-470).

공고 알림은 옵션 화면의 `push_subscription_enabled`, `push_subscription_disabled`, `posting_inbox_viewed`, `posting_inbox_saved`와 OS 알림(surface `notification`)의 `posting_notification_shown`, `posting_notification_opened`, `posting_notification_saved`를 기록한다. 알림 테스트 실행 `notification_test_sent`, 표시 확인 응답 `notification_visibility_answered`(`answer`)도 기록하고 저장 이벤트에는 계기 `trigger`(`button` 하나)를 붙인다. 알림 표시 이벤트에는 payload `sentAt` 기준 표시 지연 `delay_ms`(0 이상 정수, 24시간 상한)를 더한다. 받을 직무 저장은 `push_roles_saved`에 저장된 코드 개수 `role_count`(0 이상 정수)만 실어 기록하고 직무 코드는 허용 속성에서 제외한다(CF-395). 속성은 `surface`, 서버 공고 ID `posting_id`, `answer`, `trigger`, `delay_ms`, `role_count`뿐이며 회사명·링크·프로필 값·직무 코드는 버린다. 키 없는 빌드는 전송하지 않고 허용 속성만 `console.debug`로 남긴다. 백그라운드가 직접 만드는 알림 이벤트도 같은 핸들러를 거쳐 키 없는 빌드는 전송하지 않는다.

제품 이용 계측은 PostHog 하나만 사용하며 GA 등 다른 분석 도구나 SDK는 사용하지 않는다. PostHog는 명시 이벤트, 화면 구분과 로컬 익명 식별자를 사용한다. 지원서 안 패널에만 호스트명을 포함하고 프로필 값, 지원서 입력값과 전체 URL은 제외한다. 키 없는 빌드는 전송과 식별자 생성을 하지 않는다.

확장은 runtime 메시지 경계를 거쳐 백그라운드에서 허용 속성만 전송한다. SDK와 계측용 host permission은 추가하지 않는다. 개인정보 고지는 초안이며 운영 수집 설정과 접속 정보 처리, 보유 기간, 국외 이전은 사람이 검토한 뒤 확정한다.

## 변경 이유

온보딩이 두 길로 나뉘고 건너뛸 수 있게 되어, 마지막 화면 도달만으로는 프로필이 생겼는지 알 수 없어 완료의 뜻을 저장으로 좁혔다(CF-669).

개인정보 안내를 첫 단계로 더하면서 단계 값이 늘었다(CF-547).

CF-479는 Greeting 지원서 화면 가져오기 기능을 제거하면서 그 계측도 함께 없앴다.

확장 온보딩이 여섯 단계 한 줄 흐름으로 바뀌면서 어느 단계에서 그만두는지 보려고 단계 진입과 완료 이벤트를 추가하고, 없어진 시작 목적 선택, 값 없이 건너뛰기, 단계형 등록 열기 이벤트를 뺐다(CF-431). CF-271 가져오기 이벤트가 배포 뒤에도 0건이라 "Greeting 페이지에 온 사람이 없었다"와 "보고도 누르지 않았다"를 구분하려고 노출 이벤트를 분모로 추가했다. 공고 알림 표시 → 클릭 → 저장 깔때기를 같은 익명 식별자로 측정하면서 회사명·링크가 계측으로 새지 않도록 `posting_id`만 허용했다. Greeting 가져오기 사용자와 미사용자의 클릭률, 가져오기 진입에서 저장 완료까지의 전환을 같은 익명 식별자로 비교하기 위해 가져오기 이벤트를 추가했다. 사용 흐름을 파악하되 프로필 및 지원서 내용이 계측으로 유출되지 않도록 수집 범위를 제한하고 설정되지 않은 빌드는 계측하지 않는다.

이력서 파일 가져오기를 더하며 진입, 완료, 실패를 기존 Greeting 가져오기와 같은 방식으로 보려고 세 이벤트를 더했고, 메뉴가 출처 고르기를 먼저 열게 되어 `greeting_import_viewed`가 검토 화면을 연 시점이라는 의미를 지키도록 기록 시점을 지원서 화면 선택으로 옮겼다(CF-470).

2026-11-03 #387에서 공고 열기 자동 저장이 없어지며 `posting_auto_save_cancelled` 이벤트와 `trigger` 값 `open`도 빠졌는데 이 topic이 그대로 적고 있어 2026-11-16 CF-463에서 맞췄다.
