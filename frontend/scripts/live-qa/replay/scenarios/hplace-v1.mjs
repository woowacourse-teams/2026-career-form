// 에이치닷 새 방식(v1) 시나리오. 공용 가짜 프로필을 바탕으로 하고, 정답은 사람이 적은 값이다.
import { fullProfile, withValues } from "./profile.mjs";

const profile = fullProfile();
const highSchool = profile.education.find(
  (entry) => entry.sectionId === "highSchool",
);
const university = profile.education.findLast(
  (entry) => entry.sectionId === "university",
);
const graduateSchool = profile.education.find(
  (entry) => entry.sectionId === "graduateSchool",
);
const [career] = profile.careers;
const only = (education, careers) => ({
  ...profile,
  education,
  careers,
  projects: [],
});
// 졸업예정일은 오늘보다 뒤여야 하므로 해마다 바뀐다.
const nextYear = new Date().getFullYear() + 1;

export const history = {
  "학력과 경력": {
    profile,
    expected: {
      고등학교: {
        졸업구분: "졸업",
        학교정보: "서울고등학교, 서울, 주간",
        재학기간: "2012.03.02, 2015.02.10",
      },
      "대학교 1": {
        학위구분: "전문학사",
        학교정보: "동양미래대학교, 본교",
        재학기간: "2015.03.02, 2017.02.20",
        졸업구분: "졸업",
        입학구분: "입학",
        전공: "컴퓨터소프트웨어공학과, 주전공, 주간, 만점기준",
      },
      "대학교 2": {
        학위구분: "학사",
        학교정보: "한양대학교, 본교",
        재학기간: "2017.03.02, 2021.02.26",
        졸업구분: "졸업",
        입학구분: "편입",
        전공: "경영학부, 주전공, 주간, 만점기준",
      },
      대학원: {
        학위구분: "석사",
        재학기간: "2021.03.02, 2023.02.24",
        졸업구분: "졸업",
      },
      "직장경력 1": {
        고용형태: "정규직",
        근무기간: "퇴사, 2023.03.02, 2024.02.29",
        회사명: "테스트상사",
      },
      "직장경력 2": {
        근무기간: "퇴사, 2024.04.01, 2025.10.31",
        회사명: "샘플테크",
      },
    },
  },
  "사용자가 먼저 적은 입학일": {
    async before(page) {
      // 묶음은 이름이 같은 단추를 눌러야 생긴다.
      await page.getByRole("button", { name: "고등학교", exact: true }).click();
      const start = page.getByPlaceholder("입학일").first();
      await start.fill("2010.03.02");
      await start.blur();
    },
    profile,
    expected: {
      고등학교: {
        학교정보: "서울고등학교, 서울, 주간",
        재학기간: "2010.03.02, 2015.02.10",
      },
    },
  },
  "재직중과 졸업예정": {
    profile: only(
      [
        withValues(university, {
          completionStatus: "졸업예정",
          endDate: `${nextYear}-02-20`,
        }),
      ],
      [withValues(career, { employmentStatus: "재직중", endDate: "" })],
    ),
    expected: {
      대학교: {
        학교정보: "한양대학교, 본교",
        재학기간: `2017.03.02, ${nextYear}.02.20`,
        졸업구분: "졸업예정",
      },
      // 재직중이면 퇴사일은 비운다.
      직장경력: { 근무기간: "재직중, 2023.03.02", 회사명: "테스트상사" },
    },
  },
  "고를 수 없는 학교": {
    profile: only(
      [
        withValues(highSchool, { schoolName: "한양" }),
        withValues(university, { schoolName: "한양" }),
        withValues(university, { schoolName: "한양" }),
        withValues(graduateSchool, { schoolName: "없는대학원" }),
      ],
      [career],
    ),
    expected: {
      // 이름이 일부만 같은 학교는 고르지 않는다. 세 번 실패해도 뒤의 칸은 계속 채운다.
      고등학교: { 학교정보: "서울, 주간", 재학기간: "2012.03.02, 2015.02.10" },
      "대학교 1": { 학교정보: "본교", 재학기간: "2017.03.02, 2021.02.26" },
      "대학교 2": { 학교정보: "본교", 재학기간: "2017.03.02, 2021.02.26" },
      // 목록에 없는 이름은 사이트의 등록하기로 넣는다.
      대학원: { 학교정보: "없는대학원, 본교" },
      직장경력: { 근무기간: "퇴사, 2023.03.02, 2024.02.29" },
    },
  },
  "프로필보다 많은 경력 카드": {
    async before(page) {
      await page.getByRole("button", { name: "직장경력", exact: true }).click();
      // 같은 이름이 오른쪽 목차에도 있다. 양식의 추가 단추가 먼저 나온다.
      await page
        .locator('div[tabindex="0"]', { hasText: /^직장경력$/ })
        .first()
        .click();
    },
    profile: only([highSchool], [career]),
    expected: {
      고등학교: { 재학기간: "2012.03.02, 2015.02.10" },
      // 어느 카드가 어느 경력인지 정할 수 없어 처음 상태로 둔다.
      "직장경력 1": { 고용형태: "", 근무기간: "재직중", 회사명: "" },
      "직장경력 2": { 고용형태: "", 근무기간: "재직중", 회사명: "" },
    },
  },
};

// 이 회사는 기간 칸에 최종학력 기준일을 함께 적는다.
const CRITERIA = "2026.12.01 이전 졸업(예정)만 최종학력으로 인정";

export const glovisHistory = {
  "학력과 경력": {
    profile: only([highSchool, university], [career]),
    expected: {
      고등학교: {
        졸업구분: "졸업",
        학교정보: "서울고등학교, 서울, 주간",
        재학기간: `2012.03.02, 2015.02.10, ${CRITERIA}`,
      },
      대학교: {
        학위구분: "학사",
        학교정보: "한양대학교, 본교",
        재학기간: `2017.03.02, 2021.02.26, ${CRITERIA}`,
        졸업구분: "졸업",
        입학구분: "편입",
      },
      직장경력: {
        고용형태: "정규직",
        근무기간: "퇴사, 2023.03.02, 2024.02.29",
        회사명: "테스트상사",
        부서: "개발팀",
      },
    },
    known: { "직장경력.회사명": "#594" },
  },
};

export const extra = {
  "어학과 자격증": {
    profile,
    expected: {
      외국어활용능력: "영어",
      자격증: [
        "정보처리기사, 한국산업인력공단, 2020.08, FAKE-0001",
        "SQLD(SQL개발자), 한국데이터산업진흥원, 2021.06, FAKE-0002",
        "빅데이터분석기사, 한국데이터산업진흥원, 2022.07, FAKE-0003",
        "네트워크관리사2급, 한국정보통신자격협회, 2019.11, FAKE-0004",
      ].join(", "),
    },
  },
};
