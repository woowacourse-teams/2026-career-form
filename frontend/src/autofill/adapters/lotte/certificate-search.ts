import { only, searchAndAdd } from "./search-popup";
import type { LotteWriteResult } from "./select";

/**
 * 롯데 자격 검색 창(2026-12-15 측정). 자격명으로 검색하면 첫 목록에 자격이, 자격을
 * 누르면 둘째 목록에 그 자격의 발행기관이 나온다. 추가하기는 자격과 발행기관을 모두
 * 골라야 행의 자격명·발행기관 칸을 채운다.
 */
const popupSelector = "div.popup-container.ui-popup-find-certificate";

export interface LotteCertificateRow {
  row: HTMLFieldSetElement;
  name: HTMLInputElement;
  issuer: HTMLInputElement;
}

const list =
  (index: number) =>
  (popup: HTMLElement): Element | undefined => {
    const lists = popup.querySelectorAll("ul");
    return lists.length === 2 ? lists[index] : undefined;
  };

export function writeLotteCertificate(
  target: LotteCertificateRow,
  name: string,
  issuer: string,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  return searchAndAdd(
    only<HTMLElement>(target.row.ownerDocument, popupSelector),
    only<HTMLButtonElement>(target.row, "button.bttn"),
    name,
    [
      { list: list(0), target: name },
      { list: list(1), target: issuer },
    ],
    () => target.name.value === name && target.issuer.value === issuer,
    owned,
  );
}
