# CF-594 화면 증거

공용 가짜 프로필로 저장본(현대글로비스 2단계 학력·경력)을 자동 기입한 기록이다. 실제 지원서 값, 계정, 세션, 사이트 화면 코드는 없다.

| 파일 | 내용 |
|---|---|
| `glovis-history-full.png` | 마지막 커밋 4704b43 빌드의 입력이 끝난 전체 화면. 확장 패널은 오른쪽 위 단계 표시 위에 있고 칸을 가리지 않는다 |
| `glovis-history-panel.png` | 같은 실행의 결과 화면(입력 완료 18, 확인 필요 1: 대학교 평점) |
| `glovis-two-inputs-panel.png`, `glovis-no-input-panel.png` | 회사명 줄에 입력을 하나 더 넣거나 뺀 화면. 회사명을 쓰지 않고 결과 화면 확인 필요에 `직장명`이 보인다 |
| `glovis-*.json` | 결과 화면 집계와 확인 필요 항목, 정답표 비교 |
| `red.txt` | 수정 전 실패 테스트 출력 |
| `final-unit.txt`, `final-replay.txt`, `final-checks.log` | 4704b43의 대상 테스트, 전체 저장본 검사, typecheck·lint·build 기록 |
| `photo.mjs`, `photo.sh`, `final.sh` | 사진과 마지막 검증에 쓴 임시 도구(저장소에는 넣지 않음) |
