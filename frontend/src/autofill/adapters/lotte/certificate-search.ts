import { only, searchAndAdd } from "./search-popup";
import type { LotteWriteResult } from "./select";
import { writeLotteText } from "./text";

/**
 * 롯데 자격 검색 창(2026-12-15 측정). 자격명으로 검색하면 첫 목록에 자격이, 자격을
 * 누르면 둘째 목록에 그 자격의 발행기관이 나온다. 추가하기는 자격과 발행기관을 모두
 * 골라야 행의 자격명·발행기관 칸을 채운다. 사이트 목록은 "SQL개발자(SQLD)"처럼 적고
 * 프로필은 "SQLD(SQL개발자)"처럼 괄호 안팎을 바꿔 적을 수 있다. 그런 이름은 프로필 이름
 * 그대로 검색하면 결과가 없어 괄호 밖 부분으로 검색하고, 괄호 안팎이 모두 같은 자격만 고른다.
 * 발행기관은 "현재 이름(옛 이름, 옛 이름)"으로 적는다. 프로필 발행기관이 그 이름 가운데
 * 하나와 같으면 같은 기관이다. 추가하기는 그 행의 취득일자와 등록번호를 지운다(2026-12-23 저장본 확인).
 */
const popupSelector = "div.popup-container.ui-popup-find-certificate";

export interface LotteCertificateRow {
  row: HTMLFieldSetElement;
  name: HTMLInputElement;
  issuer: HTMLInputElement;
  /** 취득일자와 등록번호. 먼저 적혀 있던 값을 사이트가 지우면 되돌린다. */
  details: HTMLInputElement[];
}

const list =
  (index: number) =>
  (popup: HTMLElement): Element | undefined => {
    const lists = popup.querySelectorAll("ul.result-list");
    return lists.length === 2 ? lists[index] : undefined;
  };

/** 괄호 밖과 안. 괄호가 없으면 이름 하나다. */
export const nameParts = (name: string) => {
  const parts = /^([^()]+?)\s*\(([^()]+)\)$/.exec(name.trim());
  return parts ? [parts[1].trim(), parts[2].trim()] : [name.trim()];
};

export const sameCertificateName = (a: string, b: string) =>
  nameParts(a).sort().join("\n") === nameParts(b).sort().join("\n");

const issuerNames = (label: string) => {
  const parts = /^([^()]+?)\s*\(([^()]+)\)$/.exec(label.trim());
  return parts
    ? [parts[1].trim(), ...parts[2].split(",").map((name) => name.trim())]
    : [label.trim()];
};

export const sameCertificateIssuer = (listed: string, profile: string) =>
  listed.trim() === profile.trim() || issuerNames(listed).includes(profile.trim());

export async function writeLotteCertificate(
  target: LotteCertificateRow,
  name: string,
  issuer: string,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const typed = target.details.map((input) => ({ input, value: input.value }));
  const result = await searchAndAdd(
    only<HTMLElement>(target.row.ownerDocument, popupSelector),
    only<HTMLButtonElement>(target.row, "button.bttn"),
    nameParts(name)[0],
    [
      { list: list(0), matches: (label) => sameCertificateName(label, name) },
      { list: list(1), matches: (label) => sameCertificateIssuer(label, issuer) },
    ],
    () =>
      sameCertificateName(target.name.value, name) &&
      sameCertificateIssuer(target.issuer.value, issuer),
    owned,
  );
  // 하나를 확인하지 못해도(실행이 멈춘 경우) 나머지 값까지 모두 되돌린다.
  let restored = true;
  for (const { input, value } of typed)
    if (value && !input.value)
      restored = (await writeLotteText(input, value, owned)) && restored;
  return restored ? result : "failed";
}
