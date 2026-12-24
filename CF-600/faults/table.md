# CF-600 고장 시험

고장 25개를 하나씩 넣고 에이치닷 단위 테스트 475개와 1단계 저장본 검사를 돌렸다. 테스트를 지우기 전의 기록이고, "지운 뒤"는 기록에서 지운 5개를 빼고 계산했다. 고장을 다시 돌리지는 않았다.

지우기 전 25개, 지운 뒤 단위 테스트 22개, 저장본 검사 16개를 잡았다. 13, 18, 20은 저장본 검사만 잡는다. 아무것도 잡지 못한 고장은 없다.

| 번호 | 넣은 고장 | 잡던 테스트 중 지운 것 | 지운 뒤 남는 단위 테스트 | 저장본 검사 | 저장본이 짚은 칸 또는 못 잡은 까닭 |
|---|---|---|---|---|---|
| 01 | 입대일과 제대일을 바꿔 쓰기 | 1, 2 | 잡음 3개 | 잡음 | 원익 병역.1, 원익 병역.2, 글로비스 병역.1, 글로비스 병역.2 외 4칸 |
| 02 | 펼침 목록에서 첫 선택지 고르기 | 1, 2 | 잡음 13개 | 잡음 | 원익 장애여부.2, 원익 장애여부.3, 원익 pending.0, 원익 병역.3 외 9칸 |
| 03 | 영문이름을 이름, 성 순서로 쓰기 | 1 | 잡음 1개 | 잡음 | 글로비스 영문이름 |
| 04 | 성별을 감싼 글자 대신 라디오로 직접 누르기 | 1, 2 | 잡음 2개 | 못 잡음 | 실제 화면에서는 라디오를 직접 눌러도 성별이 들어가 결과가 같다 |
| 05 | 성별, 국적, 비상연락처를 쓰지 않기 | 1, 2 | 잡음 2개 | 잡음 | 원익 국적, 글로비스 성별, 글로비스 긴급연락처, 글로비스 국적 외 4칸 |
| 06 | 처음 상태인 비대상을 바꾸지 않기 | 2 | 잡음 3개 | 잡음 | 원익 병역.0, 원익 장애여부.0, 원익 장애여부.2, 원익 장애여부.3 외 17칸 |
| 07 | 상태를 고른 뒤 딸린 칸이 열리기를 기다리지 않기 | 2 | 잡음 2개 | 못 잡음 | 실제 화면에서는 기다리지 않아도 딸린 칸이 채워져 결과가 같다 |
| 08 | 병과 칸의 이름이 틀림 (두 회사에 없는 칸) | 1, 2 | 잡음 3개 | 못 잡음 | 두 회사 양식에 병과 칸이 없다 |
| 09 | 군별 목록의 자리가 틀림 (두 회사에 없는 칸) | 1, 2 | 잡음 3개 | 못 잡음 | 두 회사 양식에 군별 칸이 없다 |
| 10 | 장애등록번호 칸의 이름이 틀림 | 1, 2 | 잡음 5개 | 못 잡음 | 두 회사 모두 이 칸이 알려진 버그(#611, #610)라 가려진다 |
| 11 | 보훈번호 칸의 이름이 틀림 | 1, 2 | 잡음 3개 | 잡음 | 글로비스 보훈여부.1 |
| 12 | 장애 정도와 장애 유형 목록의 자리를 바꾸기 | 1, 2 | 잡음 6개 | 잡음 | 원익 장애여부.2, 원익 장애여부.3 |
| 13 | 같은 도로명 둘 가운데 첫째 고르기 | 5 | **못 잡음** | 잡음 | 글로비스 현주소, 글로비스 pending.1, 글로비스 pending.2, 글로비스 pending.length |
| 14 | 도로명이 다른 결과 쓰기 | 3, 4 | 잡음 6개 | 못 잡음 | 저장한 검색 응답 3개에 도로명만 다른 한 줄 결과가 없다 |
| 15 | 검색에 실패한 뒤 주소 창을 닫지 않기 | 5 | 잡음 5개 | 잡음 | 글로비스 openDialogs |
| 16 | 쓰지 못한 주소를 썼다고 알리기 | 5 | 잡음 1개 | 못 잡음 | 결과 화면의 재확인이 걸러 화면 결과가 같다. 재확인까지 끈 것이 24 |
| 17 | 상세주소를 빼고 쓰기 | 3 | 잡음 6개 | 잡음 | 원익 현주소, 글로비스 현주소 |
| 18 | 상세주소가 없으면 주소를 쓰지 않기 | 4 | **못 잡음** | 잡음 | 원익 현주소 |
| 19 | 주소 창에서 확인 대신 취소 누르기 | 3, 4 | 잡음 6개 | 잡음 | 원익 현주소, 글로비스 현주소 |
| 20 | 취미 칸에도 생년월일 쓰기 | 1 | **못 잡음** | 잡음 | 원익 취미 |
| 21 | 보훈비율에서도 첫 선택지 고르기 | 1, 2 | 잡음 4개 | 못 잡음 | 실제 화면에서는 이 고장이 값을 바꾸지 못했다(고장 사진의 보훈비율이 빈칸) |
| 22 | 장애 여부를 먼저 쓰는 칸에서 빼기 | 2 | 잡음 2개 | 잡음 | 원익 장애여부.2, 원익 장애여부.3 |
| 23 | 주소를 넣은 뒤의 줄 모양을 인정하지 않기 | 3 | 잡음 6개 | 못 잡음 | 저장본 검사는 주소를 쓴 뒤 다시 실행하지 않는다 |
| 24 | 쓰지 못한 주소를 썼다고 알리기 (결과 화면의 재확인까지 통과) | 5 | 잡음 1개 | 잡음 | 글로비스 pending.0, 글로비스 pending.1, 글로비스 pending.2, 글로비스 pending.length |
| 25 | 칸을 쓰지 않고도 썼다고 읽기 | 1, 2 | 잡음 8개 | 잡음 | 원익 생년월일, 원익 병역.0, 원익 병역.1, 원익 병역.2 외 24칸 |

지운 테스트(`v1-basic.test.ts`)

1. `writes every approved control and verifies each by readback`
2. `writes the status drivers first and their dependents on the next pass`
3. `fills the three inputs through the dialog for the one exact result`
4. `types no detail when the profile has none`
5. `cancels and leaves the page untouched when two results matches`

## 실패한 테스트의 이름

후보 1~5는 위의 지운 테스트 1~5다.

| 번호 | 고장 | 지울 후보 | v1-basic.test.ts의 남는 테스트 | 다른 에이치닷 작은 테스트 | 저장본 1단계 | 저장본이 짚은 칸 / 못 잡은 까닭 |
|---|---|---|---|---|---|---|
| 00 | 고장 없음 | - | - | - | 통과 |  |
| 01 | 입대일과 제대일을 바꿔 쓰기 | 후보 1 후보 2 | T2 | T3 T4 | 잡음 | 원익 병역.1, 원익 병역.2, 글로비스 병역.1, 글로비스 병역.2 외 4칸 |
| 02 | 펼침 목록에서 첫 선택지 고르기 | 후보 1 후보 2 | T5 T6 T7 T1 | T3 T4 T8 T9 T10 T11 T12 T13 T14 | 잡음 | 원익 장애여부.2, 원익 장애여부.3, 원익 pending.0, 원익 병역.3 외 9칸 |
| 03 | 영문이름을 이름, 성 순서로 쓰기 | 후보 1 | - | T15 | 잡음 | 글로비스 영문이름 |
| 04 | 성별을 감싼 글자 대신 라디오로 직접 누르기 | 후보 1 후보 2 | T5 T1 | - | 못 잡음 | 실제 화면에서는 라디오를 직접 눌러도 성별이 들어가 결과가 같다 |
| 05 | 성별, 국적, 비상연락처를 쓰지 않기 | 후보 1 후보 2 | T5 T1 | - | 잡음 | 원익 국적, 글로비스 성별, 글로비스 긴급연락처, 글로비스 국적 외 4칸 |
| 06 | 처음 상태인 비대상을 바꾸지 않기 | 후보 2 | T16 | T3 T4 | 잡음 | 원익 병역.0, 원익 장애여부.0, 원익 장애여부.2, 원익 장애여부.3 외 17칸 |
| 07 | 상태를 고른 뒤 딸린 칸이 열리기를 기다리지 않기 | 후보 2 | - | T3 T4 | 못 잡음 | 실제 화면에서는 기다리지 않아도 딸린 칸이 채워져 결과가 같다 |
| 08 | 병과 칸의 이름이 틀림 (두 회사에 없는 칸) | 후보 1 후보 2 | T17 T5 T1 | - | 못 잡음 | 두 회사 양식에 병과 칸이 없다 |
| 09 | 군별 목록의 자리가 틀림 (두 회사에 없는 칸) | 후보 1 후보 2 | T17 T5 T1 | - | 못 잡음 | 두 회사 양식에 군별 칸이 없다 |
| 10 | 장애등록번호 칸의 이름이 틀림 | 후보 1 후보 2 | T17 T5 T1 | T3 T4 | 못 잡음 | 두 회사 모두 이 칸이 알려진 버그(#611, #610)라 가려진다 |
| 11 | 보훈번호 칸의 이름이 틀림 | 후보 1 후보 2 | T17 T5 T1 | - | 잡음 | 글로비스 보훈여부.1 |
| 12 | 장애 정도와 장애 유형 목록의 자리를 바꾸기 | 후보 1 후보 2 | T17 T18 T2 T5 T19 T1 | - | 잡음 | 원익 장애여부.2, 원익 장애여부.3 |
| 13 | 같은 도로명 둘 가운데 첫째 고르기 | 후보 5 | - | - | 잡음 | 글로비스 현주소, 글로비스 pending.1, 글로비스 pending.2, 글로비스 pending.length |
| 14 | 도로명이 다른 결과 쓰기 | 후보 3 후보 4 | T20 T21 T22 T23 T1 | T4 | 못 잡음 | 저장한 검색 응답 3개에 도로명만 다른 한 줄 결과가 없다 |
| 15 | 검색에 실패한 뒤 주소 창을 닫지 않기 | 후보 5 | T20 T24 T21 T25 T23 | - | 잡음 | 글로비스 openDialogs |
| 16 | 쓰지 못한 주소를 썼다고 알리기 | 후보 5 | T20 | - | 못 잡음 | 결과 화면의 재확인이 걸러 화면 결과가 같다. 재확인까지 끈 것이 24 |
| 17 | 상세주소를 빼고 쓰기 | 후보 3 | T26 T27 T25 T22 T1 | T4 | 잡음 | 원익 현주소, 글로비스 현주소 |
| 18 | 상세주소가 없으면 주소를 쓰지 않기 | 후보 4 | - | - | 잡음 | 원익 현주소 |
| 19 | 주소 창에서 확인 대신 취소 누르기 | 후보 3 후보 4 | T26 T27 T22 T23 T1 | T4 | 잡음 | 원익 현주소, 글로비스 현주소 |
| 20 | 취미 칸에도 생년월일 쓰기 | 후보 1 | - | - | 잡음 | 원익 취미 |
| 21 | 보훈비율에서도 첫 선택지 고르기 | 후보 1 후보 2 | T5 T1 | T3 T4 | 못 잡음 | 실제 화면에서는 이 고장이 값을 바꾸지 못했다(고장 사진의 보훈비율이 빈칸) |
| 22 | 장애 여부를 먼저 쓰는 칸에서 빼기 | 후보 2 | - | T3 T4 | 잡음 | 원익 장애여부.2, 원익 장애여부.3 |
| 23 | 주소를 넣은 뒤의 줄 모양을 인정하지 않기 | 후보 3 | T28 T29 T30 T31 T32 T33 | - | 못 잡음 | 저장본 검사는 주소를 쓴 뒤 다시 실행하지 않는다 |
| 24 | 쓰지 못한 주소를 썼다고 알리기 (결과 화면의 재확인까지 통과) | 후보 5 | T20 | - | 잡음 | 글로비스 pending.0, 글로비스 pending.1, 글로비스 pending.2, 글로비스 pending.length |
| 25 | 칸을 쓰지 않고도 썼다고 읽기 | 후보 1 후보 2 | T5 T6 T7 T16 T34 T29 | T3 T4 | 잡음 | 원익 생년월일, 원익 병역.0, 원익 병역.1, 원익 병역.2 외 24칸 |

- T1: `v1-basic.test.ts` current address writes the address together with every other control
- T2: `v1-basic.test.ts` collection does not report a malformed serviceStartDate as unverified while its row is locked
- T3: `v1-basic.workflow.test.tsx` runs the status drivers, then their dependents, within the Hplace budget (without an address)
- T4: `v1-basic.workflow.test.tsx` runs the status drivers, then their dependents, within the Hplace budget (with the current address)
- T5: `v1-basic.test.ts` writing does not write a dropdown label the page does not offer and closes it
- T6: `v1-basic.test.ts` writing gives an option-unmatched dropdown its own reason
- T7: `v1-basic.test.ts` writing fails a dropdown the page keeps open and reports it
- T8: `v1-extra.test.ts` v1 step 3 writes writes the picked row's 발급기관, 취득일 and 등록번호, and an exact language
- T9: `v1-extra.workflow.test.tsx` adds one row per profile entry, picks or registers each certificate and fills the revealed inputs
- T10: `v1-extra.workflow.test.tsx` keeps going past a certificate search that cannot pick
- T11: `v1-history.test.ts` v1 step 2 writes selects exact toggle and dropdown labels
- T12: `v1-history.test.ts` v1 step 2 pair and status rules writes the score and the scale together
- T13: `v1-history.test.ts` v1 step 2 with the real backend analyses writes the CONDITIONAL field hplace.v1.highschool.0.locationCode
- T14: `v1-history.workflow.test.tsx` runs on a second tenant that keeps empty cards and adds a 포트폴리오 entry without a URL input
- T15: `detail.test.ts` writes approved controls and formats the birth date
- T16: `v1-basic.test.ts` writing keeps a non-default status toggle and overrides only the page default
- T17: `v1-basic.test.ts` collection collects unlocked dependents with the known option catalogs
- T18: `v1-basic.test.ts` collection does not report a malformed militaryRank as unverified while its row is locked
- T19: `v1-basic.test.ts` writing reports an approved label outside the v1 catalog as option-unmatched without opening it
- T20: `v1-basic.test.ts` current address cancels and leaves the page untouched when no result matches
- T21: `v1-basic.test.ts` current address reports the search shape without address text when no exact row is listed
- T22: `v1-basic.test.ts` current address reports a zip the page fills differently and keeps the other two
- T23: `v1-basic.test.ts` current address reports a dialog that does not close after 확인 and cancels it
- T24: `v1-basic.test.ts` current address reports the search shape without address text when no row is listed
- T25: `v1-basic.test.ts` current address cancels a detail line longer than the dialog accepts
- T26: `v1-basic.test.ts` current address reads back the chosen road that the page writes with legal dong and building
- T27: `v1-basic.test.ts` current address reads back a different road that the page writes with legal dong and building
- T28: `v1-basic.test.ts` current address reports a confirmed row holding the profile's address instead of dropping it
- T29: `v1-basic.test.ts` current address reports a confirmed row holding another address instead of dropping it
- T30: `v1-basic.test.ts` current address retains the page form of the profile road on a re-run (legal dong and building)
- T31: `v1-basic.test.ts` current address retains the page form of the profile road on a re-run (legal dong)
- T32: `v1-basic.test.ts` current address retains the page form of the profile road on a re-run (another road)
- T33: `v1-basic.test.ts` current address retains the page form of the profile road on a re-run (a detail with a reference)
- T34: `v1-basic.test.ts` current address does not open the dialog when the page already holds another address
