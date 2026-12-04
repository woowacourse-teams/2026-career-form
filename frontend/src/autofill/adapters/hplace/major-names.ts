// "컴퓨터공학과", "컴퓨터공학부" and "컴퓨터공학 전공" name the same major.
const UNIT = /\s*(전공|과|부)$/;

/** The major name without its trailing unit word, used as the search query. */
export function majorQuery(name: string): string {
  const trimmed = name.trim();
  return trimmed.replace(UNIT, "") || trimmed;
}

/** Comparison key: the query form without spaces. */
export function majorKey(name: string): string {
  return majorQuery(name.normalize("NFKC")).replace(/\s+/g, "");
}
