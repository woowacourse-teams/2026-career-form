# CF-599 검증 기록

Issue #599 커리어링크 저장본 검사와 통합 테스트 삭제의 기록이다. 공용 가짜 프로필만 썼다. 실제 지원서 값, 계정, 세션, 사이트 화면 코드는 없다. 이 브랜치는 합치지 않는다.

| 위치 | 내용 |
|---|---|
| `time/before-run-{1,2,3}.log`, `time/before-summary.log` | 테스트를 지우기 전 시간 3회(커밋 441ac8d, 테스트 43개) |
| `time/after2-run-{1,2,3}.log`, `time/before2-run-{1,2,3}.log`, `time/remeasure-summary.md` | 지운 뒤(07eb13d, 40개)와 지우기 전(48495cd, 43개)을 17:00부터 연달아 3회씩 다시 잰 시간. PR의 비교에 쓴 값이다 |
| `time/disturbed/after-run-{1,2,3}.log` | 테스트를 지운 뒤 첫 측정 3회. 다른 프로그램이 PC를 쓰는 동안이라 **결과로 쓰지 않는다** |
| `faults/table.md` | 고장 13개의 결과와 돌리지 않은 고장 26개 |
| `faults/<번호>/patch.diff`, `unit.log`, `replay.log` | 고장마다 바꾼 코드, 통합·작은 테스트 로그, 저장본 검사 로그. `00`은 고장이 없는 확장이다 |
| `faults/faults.py` | 준비한 고장 39개의 목록 |
| `faults/coverage-by-test.txt` | 통합 테스트마다 잡은 고장. `지움가능` 3개만 지웠다 |
| `replay/` | 커리어링크 묶음별 실행(48495cd), 일부러 일으킨 임시저장과 저장하지 않은 검색, 경력 칸에 넣은 고장 |
| `final/checks.log` | 마지막 커밋 4ddf853의 타입 검사, 린트, 저장본 도구 테스트, 커리어링크 테스트 |
| `final/replay.log` | 같은 커밋의 저장본 검사 전체(시나리오 22개) |
| `screenshots/` | 같은 실행에서 찍은 커리어링크 화면 6장 |

- 로그의 색 표시와 이 PC의 폴더 이름은 지웠다.
- `faults/19`, `27`, `30`의 `unit.log`에서는 손으로 만든 테스트 화면의 덤프를 지웠다. 실패한 테스트 이름과 이유는 그대로다.
- `screenshots/kbam-salary.png`는 회사 정보가 있는 아래쪽 바닥글을 잘랐다.
