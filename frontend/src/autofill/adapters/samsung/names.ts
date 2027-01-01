import { normalizeProfileOptionValue } from "../../profile/standard-profile-option";

/** 삼성은 학교와 전공을 줄인 이름으로 쓴다. 정식 이름으로 찾으면 결과가 없다. */

const compact = (name: string) => name.normalize("NFKC").replace(/\s+/g, "");

/** 화면 이름과 프로필 이름에 똑같이 적용해 비교한다. 예: 한양대학교 → 한양대, 이화여자대학교 → 이화여대 */
export const shortSchool = (name: string): string =>
  compact(name)
    .replace(/^국립(?=.+(?:대학교?|대)$)/, "")
    .replace(/고등학교$/, "고")
    .replace(/(?:대학교|대학)$/, "대")
    .replace(/여자(?=(?:상업|공업|종합|정보)?(?:대|고)$)/, "여")
    .replace(/여상업고$/, "여상")
    .replace(/(상|공)업고$/, "$1고");

/** 줄이는 방법이 학교마다 달라, 줄인 이름에 없으면 종류를 뺀 앞부분으로 한 번 더 찾는다. */
export function schoolQueries(name: string): string[] {
  const short = shortSchool(name);
  const stem = short.replace(/(?:여상|여?[상공]?고|여?대)$/, "");
  return stem.length > 1 && stem !== short ? [short, stem] : [short];
}

export const schoolRegion = (value: string | undefined): string =>
  normalizeProfileOptionValue("education.highSchool.schoolRegion", value ?? "");

/** 이름이 같은 고등학교는 `서울고(서울)`처럼 소재지가 붙는다. 프로필의 소재지와 다르면 다른 학교다. */
export function sameHighSchool(
  shown: string,
  name: string,
  region: string,
): boolean {
  const [, school, place] = /^(.*?)(?:\(([^()]*)\))?$/.exec(shown.trim())!;
  return (
    shortSchool(school) === shortSchool(name) &&
    (!place ||
      !schoolRegion(place) ||
      !region ||
      schoolRegion(place) === region)
  );
}

/** 경영학부와 경영학과는 경영학이다. */
const majorName = (name: string) =>
  compact(name)
    .replace(/학(?:부|과)$/, "학")
    .replace(/(?:전공|부|과)$/, "");
/** 경제금융학부는 화면에 경제금융으로 있다. 공학은 학을 떼면 다른 말이 된다. */
const looseMajor = (name: string) => majorName(name).replace(/(?<!공)학$/, "");

export const majorQueries = (name: string): string[] => [
  ...new Set([majorName(name), looseMajor(name)]),
];

/** 가까운 이름부터 본다. 같은 정도로 가까운 것이 둘이면 고르지 않는다. */
export function pickMajor(
  names: readonly string[],
  name: string,
): string | undefined {
  for (const form of [compact, majorName, looseMajor]) {
    const same = names.filter((shown) => form(shown) === form(name));
    if (same.length) return same.length === 1 ? same[0] : undefined;
  }
  return undefined;
}

/** (주)와 주식회사는 화면마다 붙이는 방법이 달라 빼고 찾고 비교한다. */
export const companyQuery = (name: string): string =>
  name
    .normalize("NFKC")
    .replace(/\((?:주|유)\)|주식회사|유한회사/g, " ")
    .replace(/\s+/g, " ")
    .trim() || name.trim();

export const sameCompany = (shown: string, name: string): boolean => {
  const [left, right] = [shown, name].map((text) =>
    compact(companyQuery(text)).toLowerCase(),
  );
  return left === right;
};
