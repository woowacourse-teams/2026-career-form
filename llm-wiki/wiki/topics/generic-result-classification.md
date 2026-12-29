# 범용 결과 화면 분류

> Topic: generic-result-classification
> Status: Current
> Current: [CF-568 나뉜 묶음의 줄 추가와 넣지 못한 항목 표시](../../raw/issues/CF-568/documents/split-block-rows.md)
> History: [CF-412 범용 결과 화면 분류와 수집 제외](../../raw/issues/CF-412/documents/generic-result-classification.md); [CF-547 결과 화면의 값 없는 칸 묶음 제거](../../raw/issues/CF-547/documents/result-groups-removed.md); [CF-568 나뉜 묶음의 줄 추가와 넣지 못한 항목 표시](../../raw/issues/CF-568/documents/split-block-rows.md)
> Updated: 2026-12-22

## 현재 상태

CF-547부터 결과 화면은 "프로필에 없는 항목"과 "프로필 미입력" 묶음을 보이지 않는다. 분류와 진단 로그의 집계는 유지한다. 아래의 회색 접힘 묶음 설명은 더 유효하지 않다. 근거는 [CF-547 결과 화면의 값 없는 칸 묶음 제거](../../raw/issues/CF-547/documents/result-groups-removed.md)를 따른다.

범용 결과 화면의 확인 필요에는 프로필 값이 있는 칸만 둔다. 값이 없는 칸은 "프로필에 없는 항목"과 "프로필 미입력" 회색 접힘 묶음으로 보낸다. 빨간 테두리는 범용에서 확인 필요 칸에만 그린다. 필수 칸은 따로 표시하지 않는다. 정적 경로는 바뀌지 않는다.

CF-568부터 화면이 준 줄보다 프로필 항목이 많으면 남은 항목을 확인 필요에 넣는다(`result-model.ts`의 `unplacedEntries`). 범용 경로에만 적용하고, 화면에 칸이 없으므로 빨간 표시와 위치 이동은 없다. 줄은 받았지만 연결된 칸에 넣을 값이 하나도 없던 항목은 누락으로 보일 수 있다. 한 구역에서 들어간 항목이 하나도 없으면 아무것도 표시하지 않는다. 근거는 [CF-568 근거](../../raw/issues/CF-568/documents/split-block-rows.md)를 따른다.

범용 수집은 페이지 수준 contentinfo 랜드마크 안에 있으면서 form 밖에 있는 입력칸을 세지 않는다. 범용 health 키를 NONE 구역으로 두어 매핑에서 빼는 정책을 유지한다.

## 변경 이유

줄을 늘리지 못해 빠진 프로필 항목이 결과 화면에 아무 표시 없이 사라져 확인 필요에 넣었다(CF-568).

사람이 지원서 전체를 직접 확인하는 것을 전제로 값 없는 칸 목록을 화면에서 뺐다(CF-547).

프로필과 상관없는 칸까지 "입력 못함"으로 세어서 기입이 많이 실패한 것처럼 보였다. 근거와 실측 범위는 raw 문서를 따른다.
