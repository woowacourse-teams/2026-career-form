/**
 * Returns the site title to look for. The profile name wins when the site
 * lists it; otherwise an exam the site lists once per language is expected
 * under the entry's own language, "OPIc" in 영어 → "OPIc(영어)". Any longer
 * title, such as "OPIc(영어) - 2년이상 직접등록", is a different exam.
 */
export function languageExamTitle(
  name: string,
  language: string | undefined,
  titles: readonly string[],
): string {
  const qualified = `${name}(${language})`;
  return language && !titles.includes(name) && titles.includes(qualified)
    ? qualified
    : name;
}
