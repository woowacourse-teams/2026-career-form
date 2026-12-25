// 에이치닷 새 방식(v1) 시나리오. 공용 가짜 프로필을 바탕으로 하고, 정답은 사람이 적은 값이다.
import { readFileSync } from "node:fs";
import { BLANK } from "../grade.mjs";
import { fullProfile, withValues } from "./profile.mjs";

const profile = fullProfile();
// 면제이고 장애와 보훈 대상인 공용 가짜 프로필
const eligible = JSON.parse(
  readFileSync(
    new URL(
      "../../../../fixtures/profile-full.eligible.example.json",
      import.meta.url,
    ),
    "utf8",
  ),
).profile;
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

// 전역구분을 이 사이트의 제대구분과 같은 말로 적은 프로필
const served = {
  ...profile,
  military: { ...profile.military, dischargeType: "만기제대" },
};
const livingAt = (base, addressLine1) => ({
  ...base,
  contact: { ...base.contact, addressLine1 },
});

// 이름, 휴대폰 번호, 이메일은 사이트가 지원자 계정으로 채운다.
const person = {
  이름: "김가상",
  생년월일: "1996.03.15",
  성별: "남",
  핸드폰번호: "01000000000",
  이메일주소: "fake@example.com",
  영문이름: "Kim Gasang",
  긴급연락처: "01011112222",
  국적: "대한민국",
};
// 사이트가 복무기간을 월까지만 남긴다.
const servedRow = ["군필", "2018.03", "2019.10", "병장", "만기제대"];
const basicBlank = {
  지원분야: BLANK.applicant,
  지원경로: BLANK.notInProfile,
  주민등록지: BLANK.notInProfile,
  URL: BLANK.notInProfile,
  취미: BLANK.notInProfile,
  특기: BLANK.notInProfile,
};

export const basic = {
  "모든 칸과 현주소": {
    profile: served,
    expected: {
      ...person,
      병역: servedRow,
      장애여부: ["비대상"],
      보훈여부: ["비대상"],
      현주소: "63309, 제주특별자치도 제주시 첨단로 242 (영평동), 101호",
      pending: { length: 0 },
      openDialogs: 0,
    },
    blank: basicBlank,
  },
  "면제, 장애와 보훈 대상, 빈 상세주소": {
    profile: {
      ...eligible,
      contact: { ...eligible.contact, addressLine2: "" },
    },
    expected: {
      ...person,
      병역: ["면제", "질병"],
      장애여부: ["대상", "FAKE-DIS-01", "심한 장애인", "지체장애"],
      // 사이트의 보훈 관계에는 본인이 없다. 고르지 않고 알린다. 프로필에 보훈비율이 없다.
      보훈여부: ["대상", "1234567890", "", ""],
      현주소: "63309, 제주특별자치도 제주시 첨단로 242 (영평동)",
      pending: { length: 1, 0: "보훈 대상자와의 관계" },
      openDialogs: 0,
    },
    blank: basicBlank,
  },
};

// 이 회사에만 있는 칸. 사이트가 연봉에 자릿수 쉼표를 붙인다.
const wanted = { 희망연봉: "4,000", 직전연봉: "3,500", 희망직급: "가상 직위" };
const glovisBlank = { ...basicBlank, 입사가능일자: BLANK.notInProfile };

export const glovisBasic = {
  "모든 칸과 현주소": {
    profile: {
      ...profile,
      disability: eligible.disability,
      veteran: {
        ...eligible.veteran,
        veteranRelation: "veteran-relation:spouse",
      },
    },
    expected: {
      ...person,
      ...wanted,
      병역: servedRow,
      장애여부: ["대상", "FAKE-DIS-01", "심한 장애인", "지체장애"],
      // 프로필에 보훈비율이 없다.
      보훈여부: ["대상", "1234567890", "배우자", ""],
      현주소: "63309, 제주특별자치도 제주시 첨단로 242 (영평동), 101호",
      pending: { length: 0 },
      openDialogs: 0,
    },
    blank: glovisBlank,
  },
  "면제와 검색 결과가 없는 주소": {
    profile: livingAt(
      { ...profile, military: eligible.military },
      "서울특별시 중구 없는도로명로 9",
    ),
    expected: {
      ...person,
      ...wanted,
      병역: ["면제", "질병"],
      장애여부: ["비대상"],
      보훈여부: ["비대상"],
      현주소: "",
      pending: { length: 3, 0: "우편번호", 1: "기본주소", 2: "상세주소" },
      openDialogs: 0,
    },
    blank: glovisBlank,
  },
  "숫자가 아닌 희망연봉과 먼저 적은 직전연봉": {
    async before(page) {
      const salary = page.locator('input[name$=".latestSalary"]');
      await salary.fill("3000");
      await salary.blur();
    },
    profile: {
      ...profile,
      compensation: { ...profile.compensation, desiredSalary: "4000~4500" },
      disability: { ...eligible.disability, disabilityType: "지적장애" },
    },
    expected: {
      ...person,
      희망연봉: "",
      직전연봉: "3,000",
      희망직급: "가상 직위",
      병역: servedRow,
      장애여부: [
        "대상",
        "FAKE-DIS-01",
        "심한 장애인",
        "지적장애(정신박약/정신지체)",
      ],
      보훈여부: ["비대상"],
      현주소: "63309, 제주특별자치도 제주시 첨단로 242 (영평동), 101호",
      // 숫자로만 적지 않은 연봉은 쓰지 않는다. 먼저 적은 연봉은 프로필과 달라도 그대로 둔다.
      pending: { length: 2, 0: "희망연봉(만원)", 1: "직전연봉(만원)" },
      openDialogs: 0,
    },
    blank: glovisBlank,
  },
  "같은 도로명이 둘인 주소": {
    profile: livingAt(served, "서울특별시 종로구 사직로 161"),
    expected: {
      ...person,
      ...wanted,
      병역: servedRow,
      장애여부: ["비대상"],
      보훈여부: ["비대상"],
      // 건물 이름만 다른 두 줄 가운데 어느 것인지 정할 수 없다.
      현주소: "",
      pending: { length: 3, 0: "우편번호", 1: "기본주소", 2: "상세주소" },
      openDialogs: 0,
    },
    blank: glovisBlank,
  },
};

const highSchoolRow = {
  졸업구분: "졸업",
  학교정보: "서울고등학교, 서울, 주간",
  재학기간: "2012.03.02, 2015.02.10",
};
// 사이트가 평점 끝의 0을 지운다.
const juniorCollegeRow = {
  학위구분: "전문학사",
  학교정보: "동양미래대학교, 서울, 본교",
  재학기간: "2015.03.02, 2017.02.20",
  졸업구분: "졸업",
  입학구분: "입학",
  학업성적: "3.9, 4.5",
  전공: "컴퓨터소프트웨어공학과, 주전공, 주간",
};
const universityRow = {
  학위구분: "학사",
  학교정보: "한양대학교, 서울, 본교",
  재학기간: "2017.03.02, 2021.02.26",
  졸업구분: "졸업",
  입학구분: "편입",
  학업성적: "3.7, 4.5",
  전공: "경영학부, 주전공, 주간, 경제금융학부, 복수전공, 주간",
};
const graduateSchoolRow = {
  학위구분: "석사",
  학교정보: "건국대학교 건축전문대학원, 서울, 본교",
  재학기간: "2021.03.02, 2023.02.24",
  졸업구분: "졸업",
  입학구분: "입학",
  학업성적: "4.2, 4.5",
  전공: "건축설계학과, 주전공, 주간",
};
const testTrading = {
  고용형태: "정규직",
  근무기간: "퇴사, 2023.03.02, 2024.02.29",
  회사명: "테스트상사",
  부서: "개발팀",
  직급: "사원",
  담당업무: "가상 업무 1",
};
const sampleTech = {
  고용형태: "계약직",
  근무기간: "퇴사, 2024.04.01, 2025.10.31",
  회사명: "샘플테크",
  부서: "운영팀",
  직급: "대리",
  담당업무: "가상 업무 2",
};
const careerBlank = {
  "직장경력.업무요약 및 성과": BLANK.notInProfile,
  "직장경력.경력기술서": BLANK.file,
  "직장경력.포트폴리오": BLANK.file,
};

export const history = {
  "학력과 경력": {
    profile,
    expected: {
      고등학교: highSchoolRow,
      "대학교 1": juniorCollegeRow,
      "대학교 2": universityRow,
      대학원: graduateSchoolRow,
      "직장경력 1": testTrading,
      "직장경력 2": sampleTech,
      // 프로필의 계열은 사이트의 세부 계열보다 넓어 고르지 않는다.
      pending: {
        length: 6,
        0: "대학교 / 주전공 계열 (1/2)",
        1: "대학교 / 주전공 계열 (2/2)",
        2: "대학교 / 복수전공 계열 (2)",
        3: "대학원 / 주전공 계열",
        4: "업무요약 및 성과 (1/2)",
        5: "업무요약 및 성과 (2/2)",
      },
    },
    blank: careerBlank,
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
      고등학교: { ...highSchoolRow, 재학기간: "2010.03.02, 2015.02.10" },
      "대학교 1": juniorCollegeRow,
      "대학교 2": universityRow,
      대학원: graduateSchoolRow,
      "직장경력 1": testTrading,
      "직장경력 2": sampleTech,
    },
    blank: careerBlank,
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
        ...universityRow,
        재학기간: `2017.03.02, ${nextYear}.02.20`,
        졸업구분: "졸업예정",
      },
      // 재직중이면 퇴사일은 비운다.
      직장경력: { ...testTrading, 근무기간: "재직중, 2023.03.02" },
    },
    blank: careerBlank,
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
      고등학교: { ...highSchoolRow, 학교정보: "서울, 주간" },
      "대학교 1": { ...universityRow, 학교정보: "본교" },
      "대학교 2": { ...universityRow, 학교정보: "본교" },
      // 목록에 없는 이름은 사이트의 등록하기로 넣는다.
      대학원: { ...graduateSchoolRow, 학교정보: "없는대학원, 서울, 본교" },
      직장경력: testTrading,
      // 학교를 고르지 못하면 소재지가 잠겨 있다. 쓰지 않고 알린다. 사이는 전공 계열이다.
      pending: {
        length: 11,
        0: "고등학교 / 학교명 (1)",
        1: "대학교 / 학교명 (1)",
        4: "대학교 / 학교명 (2)",
        7: "대학교 / 학교 소재지 (1)",
        8: "대학교 / 학교 소재지 (2)",
      },
    },
    blank: careerBlank,
  },
  "야간과 부전공, 대학원의 복수전공": {
    profile: only(
      [
        withValues(university, {
          attendanceType: "attendance:night",
          majorField: "기타",
          minorStatus: "있음",
          minorField: "기타",
          minorName: "컴퓨터공학",
        }),
        withValues(graduateSchool, {
          admissionType: "편입학",
          doubleMajorStatus: "있음",
          additionalMajorName: "경영학과",
        }),
      ],
      [career],
    ),
    expected: {
      대학교: {
        ...universityRow,
        전공: "경영학부, 주전공, 기타, 야간, 경제금융학부, 복수전공, 야간, 컴퓨터공학, 부전공, 기타, 야간",
      },
      대학원: {
        ...graduateSchoolRow,
        입학구분: "편입",
        전공: "건축설계학과, 주전공, 주간, 경영학과, 복수전공, 주간",
      },
      직장경력: testTrading,
    },
    blank: careerBlank,
  },
  "사용자가 먼저 고른 전공": {
    async before(page) {
      await page.getByRole("button", { name: "대학교", exact: true }).click();
      const row = page
        .locator('#root span[aria-hidden="true"]')
        .filter({ hasText: /^전공$/ })
        .locator("..");
      await row.getByRole("button", { name: "추가하기" }).click();
      await row.getByPlaceholder(/검색/).pressSequentially("컴퓨터공학");
      await row
        .locator("li > button")
        .filter({ hasText: /^컴퓨터공학$/ })
        .click();
    },
    profile: only(
      [withValues(university, { attendanceType: "attendance:night" })],
      [career],
    ),
    expected: {
      // 지원자가 고른 줄은 그대로 두고, 없는 복수전공 줄만 더한다.
      대학교: {
        ...universityRow,
        전공: "컴퓨터공학, 주전공, 주간, 경제금융학부, 복수전공, 야간",
      },
      직장경력: testTrading,
      pending: {
        length: 5,
        0: "대학교 / 주전공 계열",
        1: "대학교 / 주/야간 (1)",
        2: "대학교 / 복수전공 계열 (1)",
        3: "대학교 / 주전공명",
        4: "업무요약 및 성과",
      },
    },
    blank: careerBlank,
  },
  "대입 검정고시": {
    profile: only(
      [withValues(highSchool, { academicProcess: "대입 검정고시" })],
      [career],
    ),
    // 이 화면에는 검정고시 선택지가 없다. 줄을 만들지 않고 알린다.
    expected: {
      직장경력: testTrading,
      pending: {
        length: 2,
        0: "고등학교 / 학업과정",
        1: "업무요약 및 성과",
      },
    },
    blank: careerBlank,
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
      고등학교: highSchoolRow,
      // 어느 카드가 어느 경력인지 정할 수 없어 처음 상태로 둔다.
      "직장경력 1": { 근무기간: "재직중" },
      "직장경력 2": { 근무기간: "재직중" },
    },
    blank: {
      ...careerBlank,
      "직장경력.고용형태": BLANK.ambiguous,
      "직장경력.회사명": BLANK.ambiguous,
      "직장경력.부서": BLANK.ambiguous,
      "직장경력.직급": BLANK.ambiguous,
      "직장경력.담당업무": BLANK.ambiguous,
    },
  },
};

export const glovisHistory = {
  "학력과 경력": {
    profile: only([highSchool, university], [career]),
    expected: {
      고등학교: highSchoolRow,
      대학교: universityRow,
      직장경력: { ...testTrading, 퇴직사유: "이직" },
      // 프로필에 항목이 없는 줄은 비우고 알린다. 3.7로 보이는 평점 3.70은 알리지 않는다.
      pending: {
        length: 4,
        0: "대학교 / 주전공 계열",
        1: "대학교 / 복수전공 계열 (1)",
        2: "연봉",
        3: "업무요약 및 성과",
      },
    },
    blank: { ...careerBlank, "직장경력.연봉": BLANK.notInProfile },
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
    blank: {
      // 시험을 고르면 외부 성적 확인 창이 열린다.
      공인외국어시험: BLANK.applicant,
      컴퓨터활용능력: BLANK.notInProfile,
    },
  },
};
