/** 만 원 단위 숫자. 자릿수 쉼표만 떼고, 단위나 범위를 적은 값은 undefined. */
export function wholeAmount(value: string): string | undefined {
  const digits = value.trim().replaceAll(",", "");
  return /^\d+$/.test(digits) ? digits : undefined;
}
