// 삼성 경력 지원서 시나리오. 공용 가짜 프로필을 바탕으로 하고, 정답은 사람이 적은 값이다.
import { BLANK } from "../grade.mjs";
import { eligibleProfile, fullProfile, withValues } from "./profile.mjs";

const person = fullProfile();
const [career, ...otherCareers] = person.careers;
const working = [
  withValues(career, { employmentStatus: "재직중", endDate: "" }),
  ...otherCareers,
];
const studying = person.education.map((entry, index) =>
  index === person.education.length - 1
    ? withValues(entry, { completionStatus: "재학중" })
    : entry,
);

const filled = {
  지원자: "김가상",
  "국문 성": "김",
  "국문 이름": "가상",
  "영문 성": "Kim",
  "영문 이름": "Gasang",
  "현재 상태": "기업체인력",
  "장애 여부": "해당없음",
  보훈구분: "해당없음",
  "국내·해외": "국내",
  우편번호: "63309",
  주소: "제주특별자치도 제주시 첨단로 242 (영평동)",
  "나머지 주소": "101호",
  "휴대폰 국가번호": "대한민국 +82",
  "휴대폰 번호": "010-0000-0000",
};
// 프로필에는 유선 전화가 없다. 휴대폰 번호와 뜻이 달라 대신 넣지 않는다.
const noTelephone = {
  "전화번호 국가번호": BLANK.notInProfile,
  전화번호: BLANK.notInProfile,
};
const telephone = ["전화번호 국가번호", "전화번호"];
const pending = (...labels) => ({ length: labels.length, ...labels });

export const basic = {
  "비대상이고 재직중인 사람": {
    profile: { ...person, careers: working },
    expected: { ...filled, pending: pending(...telephone) },
    blank: noTelephone,
  },
  "장애와 보훈 대상이고 재학중인 사람": {
    profile: { ...eligibleProfile(), education: studying },
    expected: {
      ...filled,
      "현재 상태": "학생",
      "장애 여부": "지체장애",
      장애정도: "심한 장애",
      보훈구분: "",
      pending: pending("보훈구분", ...telephone),
    },
    blank: noTelephone,
  },
  "보훈 종류와 번호가 있는 사람": {
    profile: {
      ...person,
      careers: working,
      veteran: {
        ...eligibleProfile().veteran,
        veteranType: "공상군경",
        veteranNumber: "12-345678",
      },
    },
    expected: {
      ...filled,
      보훈구분: "공상군경",
      보훈번호: "12-345678",
      pending: pending(...telephone),
    },
    blank: noTelephone,
  },
  "재직중이면서 재학중인 사람": {
    profile: { ...person, careers: working, education: studying },
    expected: {
      ...filled,
      "현재 상태": "",
      pending: pending("현재 상태", ...telephone),
    },
    blank: noTelephone,
  },
  "검색되지 않는 주소": {
    profile: {
      ...person,
      careers: working,
      contact: { ...person.contact, addressLine1: "존재하지않는도로 99999" },
    },
    expected: {
      ...filled,
      우편번호: "",
      주소: "",
      "나머지 주소": "",
      pending: pending("우편번호", "기본주소", "상세주소", ...telephone),
    },
    blank: noTelephone,
  },
  "사용자가 먼저 적은 값": {
    profile: { ...person, careers: working },
    before: async (page) => {
      await page.locator("#ename2").fill("Lee");
      await page.locator("#mptel").fill("010-1111-2222");
      await page.locator("#rsctypecd-button").click();
      await page.getByRole("option", { name: "학생", exact: true }).click();
      await page.locator("#addr2").fill("202호");
    },
    expected: {
      ...filled,
      "영문 성": "Lee",
      "현재 상태": "학생",
      "나머지 주소": "202호",
      "휴대폰 번호": "010-1111-2222",
      // 결과 화면은 분류별로 묶는다. 현재 상태와 전화번호는 기타 항목이다.
      pending: pending(
        "영문 성",
        "현재 상태",
        ...telephone,
        "상세주소",
        "연락처",
      ),
    },
    blank: noTelephone,
  },
};

const [highSchool, college, university, graduate] = [
  ["highSchool"],
  ["university", "전문대학"],
  ["university", "대학교"],
  ["graduateSchool"],
].map(([section, type]) =>
  person.education.find(
    ({ sectionId, values }) =>
      sectionId === section && (!type || values.schoolType === type),
  ),
);
const highSchoolFilled = {
  고등학교: "서울고(서울)",
  "고등학교 졸업구분": "졸업",
  "고등학교 입학년월": "2012-03",
  "고등학교 졸업년월": "2015-02",
};
const row = (values) => ({
  학교소재국가: "대한민국(서울)",
  졸업구분: "졸업",
  학위구분: "주전공",
  ...values,
});
const hanyang = (values) =>
  row({
    학력: "학사",
    학교명: "한양대",
    입학년월: "2017-03",
    졸업년월: "2021-02",
    ...values,
  });
const applicantOnly = { "학업과정 중 특기사항": BLANK.applicant };

export const education = {
  "고등학교부터 대학원까지": {
    profile: person,
    expected: {
      최종학력: "석사",
      ...highSchoolFilled,
      학력: {
        length: 4,
        // 삼성 전공 목록에 없는 이름이라 고르지 않는다.
        0: row({
          학력: "전문학사",
          학교명: "동양미래대",
          전공명: "",
          전공계열: "",
          입학년월: "2015-03",
          졸업년월: "2017-02",
        }),
        1: hanyang({ 전공명: "경영학", 전공계열: "상경" }),
        // 경제금융에는 삼성이 전공계열을 붙이지 않았다.
        2: hanyang({
          전공명: "경제금융",
          전공계열: "",
          학위구분: "복수전공",
        }),
        // 전문대학원은 같은 이름이 목록에 없다.
        3: row({
          학력: "석사",
          학교명: "",
          전공명: "건축설계",
          전공계열: "건축",
          입학년월: "2021-03",
          졸업년월: "2023-02",
        }),
      },
      세부전공: "가상 연구",
      논문제목: "가상 논문",
      pending: pending(
        "전공계열 (1)",
        "전공명 (1)",
        "전공계열 (3)",
        "학교명 (4)",
        "전공 소개서",
      ),
    },
    blank: { ...applicantOnly, "전공 소개서": BLANK.file },
  },
  "검정고시로 고등학교를 마친 사람": {
    profile: {
      ...person,
      education: [
        withValues(highSchool, {
          academicProcess: "대입 검정고시",
          qualificationPassDate: "2014-08-26",
          schoolName: "",
          // 재학 상태가 남아 있어도 졸업으로 고르지 않는다(#666).
          completionStatus: "졸업",
          startDate: "",
          endDate: "",
        }),
        withValues(university, {
          latestEducationType: "대학(학사)",
          doubleMajorStatus: "없음",
          additionalMajorName: "",
        }),
      ],
    },
    expected: {
      최종학력: "학사",
      고등학교: "",
      "고등학교 졸업구분": "검정고시",
      // 사이트가 합격한 달을 두 칸에 넣고 잠근다.
      "고등학교 입학년월": "2014-08",
      "고등학교 졸업년월": "2014-08",
      학력: {
        length: 1,
        0: hanyang({ 전공명: "경영학", 전공계열: "상경" }),
      },
      pending: pending("고등학교"),
    },
    blank: applicantOnly,
  },
  // 저장할 때 검색하지 않은 학교와 전공이다. 전체 목록에서 찾아야 답할 수 있다.
  "저장할 때 쓰지 않은 학교와 전공": {
    profile: {
      ...person,
      education: [
        withValues(highSchool, { schoolName: "경기고등학교" }),
        withValues(university, {
          latestEducationType: "대학원(석사)",
          schoolName: "연세대학교",
          majorName: "기계공학과",
          // 여부와 이름이 맞지 않아도 주전공은 넣는다(#658).
          doubleMajorStatus: "있음",
          additionalMajorName: "",
        }),
        withValues(graduate, {
          schoolName: "부산대학교",
          schoolRegion: "부산",
          majorName: "간호학과",
        }),
      ],
    },
    expected: {
      최종학력: "석사",
      ...highSchoolFilled,
      고등학교: "경기고",
      학력: {
        length: 2,
        0: hanyang({
          학교명: "연세대",
          전공명: "기계공학",
          전공계열: "기계",
        }),
        1: row({
          학력: "석사",
          학교소재국가: "대한민국(부산)",
          학교명: "부산대",
          전공명: "간호학",
          전공계열: "의약학",
          입학년월: "2021-03",
          졸업년월: "2023-02",
        }),
      },
      세부전공: "가상 연구",
      논문제목: "가상 논문",
      pending: pending(
        "학력: 프로필의 복수전공·부전공 여부와 이름이 맞지 않아 주전공만 넣었어요.",
        "전공 소개서",
      ),
    },
    blank: { ...applicantOnly, "전공 소개서": BLANK.file },
  },
  "졸업예정과 부전공, 받지 않는 달": {
    profile: {
      ...person,
      education: [
        highSchool,
        withValues(university, {
          latestEducationType: "대학(학사)",
          completionStatus: "졸업예정",
          startDate: "2023-04-01",
          endDate: "2027-02-20",
          doubleMajorStatus: "없음",
          additionalMajorName: "",
          minorStatus: "있음",
          minorName: "컴퓨터공학과",
        }),
      ],
    },
    expected: {
      최종학력: "학사",
      ...highSchoolFilled,
      학력: {
        length: 2,
        0: hanyang({
          졸업구분: "졸업 예정",
          전공명: "경영학",
          전공계열: "상경",
          입학년월: "",
          졸업년월: "2027-02",
        }),
        1: hanyang({
          졸업구분: "졸업 예정",
          전공명: "컴퓨터공학",
          전공계열: "전산/컴퓨터",
          입학년월: "",
          졸업년월: "2027-02",
          학위구분: "부전공",
        }),
      },
      pending: pending("입학년월 (1)", "입학년월 (2)"),
    },
    blank: applicantOnly,
  },
  "사용자가 먼저 만든 줄": {
    profile: { ...person, education: [highSchool, college, graduate] },
    before: async (page) => {
      await page.locator("#education-button").click();
      await page.getByRole("option", { name: "학사", exact: true }).click();
      await page.locator("#addEducationBtn").click();
      await page
        .locator("#educationForm .adtype + .ui-selectmenu-button")
        .waitFor();
    },
    expected: {
      // 최종학력은 이미 골라 두었으므로 바꾸지 않는다.
      최종학력: "학사",
      ...highSchoolFilled,
      학력: {
        length: 1,
        0: {
          학력: "",
          학교소재국가: "",
          학교명: "",
          졸업구분: "",
          전공계열: "",
          전공명: "",
          입학년월: "",
          졸업년월: "",
          학위구분: "",
        },
      },
    },
    blank: applicantOnly,
  },
};

const served = {
  병역사항: "복무완료(병역필)/복무중(완료예정)",
  병역구분: "만기제대",
  군별구분: "육군",
  제대계급: "병장",
  "병역 시작일": "2018-03-05",
  "병역 종료일": "2019-10-04",
  // 사이트는 본인이 쓰는 글을 요구한다.
  주요활동사항: "",
};
// 프로필에는 근무지와 직무가 없다.
const job = (values) => ({
  "현재 근무여부": "아니요",
  소재지: "",
  직무: "",
  ...values,
});
const firstJob = job({
  근무처: "[기타]테스트상사",
  입사일: "2023-03",
  퇴사일: "2024-02",
  부서명: "개발팀",
  "경력 상세설명": "가상 업무 1",
});
const notInProfile = (number) => [`소재지 (${number})`, `직무 (${number})`];
/** 재직중을 고르면 사이트가 퇴사일에 이번 달을 넣는다. */
const now = new Date();
const thisMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;

export const careers = {
  "군필이고 목록에 없는 회사 두 곳": {
    profile: person,
    expected: {
      ...served,
      경력: {
        length: 2,
        0: firstJob,
        1: job({
          근무처: "[기타]샘플테크",
          입사일: "2024-04",
          퇴사일: "2025-10",
          부서명: "운영팀",
          "경력 상세설명": "가상 업무 2",
        }),
      },
      pending: pending("주요활동사항", ...notInProfile(1), ...notInProfile(2)),
    },
  },
  "면제이고 목록에 있는 회사에 재직중": {
    profile: {
      ...eligibleProfile(),
      careers: [
        withValues(career, {
          companyName: "삼성전자(주)",
          employmentStatus: "재직중",
          endDate: "",
        }),
      ],
    },
    expected: {
      병역사항: "면제",
      면제사유: eligibleProfile().military.exemptionReason,
      경력: {
        length: 1,
        0: {
          ...firstJob,
          근무처: "삼성전자",
          "현재 근무여부": "예",
          퇴사일: thisMonth,
        },
      },
      pending: pending(...notInProfile(1)),
    },
  },
  "복무중이고 담당업무가 긴 사람": {
    profile: {
      ...person,
      military: {
        ...person.military,
        militaryStatus: "military-status:serving",
        dischargeType: "",
      },
      careers: [withValues(career, { responsibilities: "가".repeat(501) })],
    },
    expected: {
      ...served,
      병역구분: "군복무중",
      경력: { length: 1, 0: { ...firstJob, "경력 상세설명": "" } },
      pending: pending("주요활동사항", ...notInProfile(1), "경력 상세설명 (1)"),
    },
  },
  "사용자가 먼저 고른 병역과 만든 줄": {
    profile: person,
    before: async (page) => {
      await page.locator("#militaryDropdown-button").click();
      await page.getByRole("option", { name: "미필", exact: true }).click();
      await page.locator("#addCareersBtn").click();
      await page
        .locator("#careersForm .inoffice + .ui-selectmenu-button")
        .waitFor();
    },
    expected: {
      병역사항: "미필",
      경력: {
        length: 1,
        0: {
          근무처: "",
          "현재 근무여부": "",
          입사일: "",
          퇴사일: "",
          소재지: "",
          부서명: "",
          직무: "",
          "경력 상세설명": "",
        },
      },
    },
  },
};

const exam = (values) => ({
  "점수/만점": "/",
  응시장소: "국내",
  ...values,
});
const license = (자격종류, 등급, 취득일자, 자격번호, 발급기관) => ({
  자격종류,
  등급,
  취득일자,
  자격번호,
  발급기관,
});
const licenses = {
  length: 4,
  0: license(
    "정보처리기사",
    "기사",
    "2020-08-28",
    "FAKE-0001",
    "한국산업인력공단",
  ),
  // 프로필의 등급 개발자는 삼성 등급 목록에 없다.
  1: license(
    "SQL개발자(SQLD)",
    "",
    "2021-06-25",
    "FAKE-0002",
    "한국데이터산업진흥원",
  ),
  2: license(
    "빅데이터분석기사",
    "기사",
    "2022-07-15",
    "FAKE-0003",
    "한국데이터산업진흥원",
  ),
  3: license(
    "네트워크관리사",
    "2급",
    "2019-11-20",
    "FAKE-0004",
    "한국정보통신자격협회",
  ),
};
const toeic = person.languages.find(
  ({ values }) => values.testName === "TOEIC",
);

export const certificates = {
  "등급 시험과 점수 시험, 자격증 네 개": {
    profile: person,
    expected: {
      어학: {
        length: 2,
        0: exam({
          어학종류: "OPIc",
          등급: "Intermediate High",
          응시일자: "2025-05-11",
          자격번호: "FAKE-OPIC-01",
        }),
        // 프로필에는 만점이 없다.
        1: exam({
          어학종류: "TOEIC",
          등급: "해당없음",
          "점수/만점": "850/",
          응시일자: "2025-06-15",
          자격번호: "FAKE-TOEIC-01",
        }),
      },
      자격증: licenses,
      pending: pending("어학 만점 (2)", "자격증 등급 (2)"),
    },
  },
  "종류를 알 수 없는 시험과 긴 발급기관": {
    profile: {
      ...person,
      languages: [withValues(toeic, { testName: "TOEFL", grade: "100" })],
      certifications: [
        withValues(person.certifications[0], {
          name: "컴퓨터활용능력",
          grade: "1급",
          issuer: "가".repeat(21),
        }),
      ],
    },
    expected: {
      어학: {
        length: 1,
        // 삼성에는 TOEFL(IBT), TOEFL(PBT)처럼 나뉘어 있다.
        0: exam({
          어학종류: "",
          등급: "",
          응시일자: "2025-06-15",
          자격번호: "FAKE-TOEIC-01",
        }),
      },
      자격증: {
        length: 1,
        0: license("컴퓨터활용능력", "1급", "2020-08-28", "FAKE-0001", ""),
      },
      pending: pending(
        "어학 어학종류 (1)",
        "어학 등급 (1)",
        "어학 점수 (1)",
        "어학 만점 (1)",
        "자격증 발급기관 (1)",
      ),
    },
  },
  "사용자가 먼저 만든 어학 줄": {
    profile: person,
    before: async (page) => {
      await page.locator("#addFlptsBtn").click();
      await page.locator("#bl_flpts .hasDatepicker").waitFor();
    },
    expected: {
      어학: {
        length: 1,
        0: exam({ 어학종류: "", 등급: "", 응시일자: "", 자격번호: "" }),
      },
      자격증: licenses,
    },
  },
};
