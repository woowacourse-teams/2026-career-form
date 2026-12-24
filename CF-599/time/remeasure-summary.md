# 다시 잰 시간 (2026-12-24 17:00~17:14)

명령: `npx vitest run --project unit --maxWorkers=1 src/autofill/adapters/careerlink/personal.workflow.test.tsx src/autofill/adapters/careerlink/entries.workflow.test.tsx`

다른 테스트, 빌드, 검증을 모두 멈추고 지운 뒤 3번, 지우기 전 3번을 연달아 돌렸다. 여섯 번 모두 테스트가 전부 통과했다.

| 측정 | 커밋 | 테스트 | 1 | 2 | 3 | 가운데 값 |
|---|---|---|---|---|---|---|
| 지운 뒤 (`after2-run-*.log`) | 07eb13d | 40개 | 152.35초 | 139.82초 | 137.97초 | 139.82초 |
| 지우기 전 (`before2-run-*.log`) | 48495cd | 43개 | 146.26초 | 146.83초 | 148.93초 | 146.83초 |

- 연달아 잰 가운데 값의 차이는 7.01초(4.8%)다.
- 지우기 전에 잰 처음 값(`before-run-*.log`, 12:21, 커밋 441ac8d)은 159.76, 157.79, 147.27초였다. 두 테스트 파일과 커리어링크 제품 코드는 441ac8d와 48495cd에서 같다.
- `disturbed`의 측정(260.51, 291.79, 269.44초)은 다른 프로그램이 PC를 쓰는 동안 돌아 쓰지 않는다.
