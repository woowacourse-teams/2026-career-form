# 에이치닷 MRS2 템플릿 2.0.3a의 hidden 코드 입력

> Issue: [CF-523](https://github.com/woowacourse-teams/2026-career-form/issues/523)
> Collected: 2026-12-02
> Approval-Digest: 2e024cfa1a78962604f6f1c9bcec2ef2fccaf66502a968a8dd993e2463fa8738
> Source-Revision: 142e84f

[승인 후보 스냅샷](approved-candidates.md)의 후보 1을 적는다. 실제 지원값, 계정, 세션, 회사 이름, 회사 화면 원문, 공고 제목은 적지 않는다.

## 템플릿 변경

- 2026-12-02 확인한 MRS2 테넌트 7곳이 모두 자원 경로 `resources-2.0.3a`를 쓴다. 두 테넌트의 `writeResumeTemplate.js`는 바이트 단위로 같다.
- 이 템플릿은 검색 위젯의 코드 입력(`academyCode`, `majorCode`, `licenseCode`, `languageExamCode`)과 현주소 `zipCode`를 class 없는 `type="hidden"`으로 그린다. 이전 템플릿은 `type="text" class="hidden"`이었다.
- 결과를 고르면 사이트가 코드 값을 넣고 jQuery `.blur()`로 linkedForm을 적용한다. hidden 입력에서도 하위 칸이 열린다.

## 증상과 원인

- 수정 전 정적 경로의 `searchNodes`는 코드 입력에 `type="text"`와 `hidden` 클래스를 요구했다. 그래서 학교명·전공명·자격증·어학시험 검색 칸이 `control-missing`으로 수집에서 빠지고, 학교명에 걸린 하위 칸도 채워지지 않았다.
- 현주소 행도 세 칸 모두 `type="text"`와 우편번호 `hidden` 클래스를 요구했다.
- 운영 정책 API는 이 화면에 MRS2 정책을 정상으로 돌려줬다. 경로 판별은 문제가 아니었다.

## 계약

- 정적 경로는 코드 입력을 정확히 두 형식으로 인정한다: `type="text"` + `hidden` 클래스, 또는 class 없는 `type="hidden"`. 다른 형식은 수집하지 않는다.
- 현주소의 숨은 우편번호 칸도 같은 두 형식을 인정한다. 주소·상세주소 칸 조건은 바뀌지 않는다.
- 위젯 구조 조건(같은 위젯의 직접 자식, 검색창·결과·표시 span 각 1개)은 바뀌지 않는다. 정책 문서와 범용 경로도 바뀌지 않는다.
- 현주소 모달의 단계 입력 형식은 이번에 실화면으로 확인하지 않았다.
