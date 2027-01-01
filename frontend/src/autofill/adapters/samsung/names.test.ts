import { expect, it } from "vitest";
import {
  companyQuery,
  majorQueries,
  pickMajor,
  sameCompany,
  sameHighSchool,
  schoolQueries,
  shortSchool,
} from "./names";

it.each([
  ["한양대학교", "한양대"],
  ["이화여자대학교", "이화여대"],
  ["국립공주대학교", "공주대"],
  ["서울고등학교", "서울고"],
  ["경기여자상업고등학교", "경기여상"],
  ["영진전문대학", "영진전문대"],
  ["한국과학기술원", "한국과학기술원"],
])("shortens %s the way the site does", (name, short) => {
  expect(shortSchool(name)).toBe(short);
  expect(shortSchool(short)).toBe(short);
  expect(schoolQueries(name)[0]).toBe(short);
});

it.each([
  ["서울고(서울)", "서울", true],
  ["서울고(대전)", "서울", false],
  ["서울고", "서울", true],
  ["서울고(대전)", "", true],
  ["서울여고(서울)", "서울", false],
])("compares %s with 서울고등학교 in %s", (shown, region, same) => {
  expect(sameHighSchool(shown, "서울고등학교", region)).toBe(same);
});

it.each([
  ["경영학부", ["경영학", "경영학(협상)", "계량경영학"], "경영학"],
  ["경제금융학부", ["경제금융"], "경제금융"],
  ["건축학과", ["건축", "건축학"], "건축학"],
  ["컴퓨터소프트웨어공학과", ["컴퓨터소프트웨어"], undefined],
  ["화학과", ["화학", "화학부"], undefined],
])("picks the major of %s", (name, names, major) => {
  expect(pickMajor(names, name)).toBe(major);
});

it("looks for the longer form first", () => {
  expect(majorQueries("경제금융학부")).toEqual(["경제금융학", "경제금융"]);
  expect(majorQueries("컴퓨터공학과")).toEqual(["컴퓨터공학"]);
});

it.each([
  ["삼성전자", "삼성전자(주)", true],
  ["(주)STX", "주식회사 stx", true],
  ["㈜세창", "세창", true],
  ["삼성전자판매", "삼성전자", false],
])("compares the company %s with %s", (shown, name, same) => {
  expect(sameCompany(shown, name)).toBe(same);
  expect(companyQuery("㈜ 세창")).toBe("세창");
});
