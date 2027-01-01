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
