// 롯데 이력사항 시나리오. 인물은 모두 가짜이고, 정답은 사람이 적은 값이다.
import { fullProfile, withValues } from "./profile.mjs";

const base = fullProfile();
const [juniorCollege, university] = base.education.filter(
  (entry) => entry.sectionId === "university",
);
const highSchool = base.education.find(
  (entry) => entry.sectionId === "highSchool",
);
const graduate = base.education.find(
  (entry) => entry.sectionId === "graduateSchool",
);

const profile = (parts) => ({
  ...base,
  education: [],
  careers: [],
  projects: [],
  certifications: [],
  languages: [],
  ...parts,
});
const hanyang = (values) =>
  withValues(university, {
    schoolName: "한양대학교",
    majorName: "경영학",
    transferStatus: "비해당",
    latestEducationType: "",
    ...values,
  });
const sogang = (values) => hanyang({ schoolName: "서강대학교", ...values });
const master = (values) =>
  withValues(graduate, {
    schoolName: "한양대학교",
    majorName: "경영학",
    ...values,
  });
const doctor = (values) =>
  master({
    degreeLevel: "박사",
    startDate: "2023-03-02",
    endDate: "2025-08-22",
    thesisTitle: "가상 박사 논문",
    thesisSummary: "가상 박사 논문 요약",
    ...values,
  });
const college = withValues(juniorCollege, { latestEducationType: "" });
const [career] = base.careers;
const certificate = (name, issuer, acquisitionDate) =>
  withValues(base.certifications[0], { name, issuer, acquisitionDate });
const language = (testName, grade, acquisitionDate) =>
  withValues(
    base.languages.find((entry) => entry.sectionId === "languageTest"),
    {
      language: "영어",
      testName,
      grade,
      acquisitionDate,
    },
  );

const highSchoolFilled = {
  school: "서울고등학교",
  end: "201502",
  region: "서울특별시",
  overseasSchool: "",
};
const collegeFilled = {
  school: "동양미래대학교",
  major: "컴퓨터소프트웨어공학과",
  start: "201503",
  end: "201702",
  admission: "입학",
  completion: "졸업",
  gpa: "3.90",
  gpaScale: "4.5 만점",
  credits: "80",
};

export const scenarios = {
  "모든 묶음": {
    profile: profile({
      education: [
        highSchool,
        hanyang({ latestEducationType: "대학원(박사)" }),
        hanyang({
          majorName: "없는전공학과",
          transferStatus: "해당",
          startDate: "2019-03-02",
          endDate: "",
          completionStatus: "졸업예정",
        }),
        master(),
        doctor({ majorName: "컴퓨터공학", gpaScore: "4.30" }),
      ],
      careers: [
        career,
        withValues(career, {
          companyName: "샘플테크",
          employmentType: "계약",
          startDate: "2024-04-01",
          endDate: "",
          employmentStatus: "재직중",
          terminationReason: "",
        }),
      ],
      projects: [base.projects[0]],
      certifications: [
        certificate("정보처리기사", "한국산업인력공단", "2020-08-28"),
        certificate("SQLD(SQL개발자)", "한국데이터산업진흥원", "2021-06-25"),
        certificate("빅데이터분석기사", "없는기관", "2022-07-15"),
      ],
      languages: [
        language("TEPS", "950", "2024-01-02"),
        language("IELTS", "Overall 7.0", "2024-05-06"),
        language("TOEIC", "900", "2024-03-02"),
      ],
    }),
    expected: {
      finalEducation: "박사",
      highSchool: highSchoolFilled,
      noCollege: true,
      universities: {
        length: 2,
        0: {
          school: "한양대학교",
          major: "경영학",
          start: "201703",
          end: "202102",
          admission: "입학",
          completion: "졸업",
          gpa: "3.70",
          gpaScale: "4.5 만점",
          credits: "130",
        },
        // 목록에 없는 전공은 비우고 학교만 남긴다.
        1: {
          school: "한양대학교",
          major: "",
          end: "",
          admission: "편입",
          completion: "졸업예정",
        },
      },
      master: {
        school: "한양대학교",
        major: "경영학",
        start: "202103",
        completion: "졸업",
        gpa: "4.20",
        thesisTitle: "가상 논문",
        thesisSummary: "가상 논문 요약",
      },
      doctor: {
        school: "한양대학교",
        major: "컴퓨터공학",
        end: "202508",
        gpa: "4.30",
        thesisTitle: "가상 박사 논문",
        thesisSummary: "가상 박사 논문 요약",
      },
      careers: {
        length: 2,
        0: {
          company: "테스트상사",
          status: "퇴직",
          start: "202303",
          end: "202402",
          reason: "이직",
          employment: "정규직",
          department: "개발팀",
          work: "가상 업무 1",
          // 직급과 연봉은 정할 수 없어 비운다.
          grade: "",
          salary: "",
        },
        1: { company: "샘플테크", status: "재직", employment: "계약직" },
      },
      projects: {
        length: 1,
        0: {
          name: "가상 프로젝트 1",
          work: "가상 활동 내용 1",
          organization: "가상기관 1",
          start: "202203",
          end: "202208",
          role: "가상 역할 1",
        },
      },
      certificates: {
        length: 3,
        0: {
          name: "정보처리기사",
          issuer: "한국산업인력공단",
          date: "20200828",
          number: "FAKE-0001",
        },
        // 사이트는 괄호 안팎을 바꿔 적는다.
        1: { name: "SQL개발자(SQLD)" },
        // 발급기관이 다르면 고르지 않는다.
        2: { name: "" },
      },
      languages: {
        length: 3,
        0: { language: "영어", test: "TEPS", score: "950", date: "20240102" },
        1: { test: "IELTS", score: "Overall 7.0", date: "20240506" },
        // 성적 조회가 필요한 시험은 사용자가 고른다.
        2: { test: "" },
      },
      openPopups: 0,
    },
  },
  "전문대학과 대학교 두 곳": {
    profile: profile({
      education: [
        highSchool,
        hanyang({ latestEducationType: "대학원(석박사통합)" }),
        college,
        hanyang({ majorName: "컴퓨터공학" }),
        master(),
      ],
    }),
    expected: {
      // 화면에 없는 최종학력은 고르지 않는다.
      finalEducation: "최종학력을 선택해 주세요.",
      highSchool: highSchoolFilled,
      noCollege: false,
      college: collegeFilled,
      universities: {
        length: 2,
        0: { school: "한양대학교", major: "경영학" },
        1: { school: "한양대학교", major: "컴퓨터공학" },
      },
      master: { school: "한양대학교" },
      openPopups: 0,
    },
  },
  "화면과 맞지 않는 값": {
    profile: profile({
      education: [
        highSchool,
        hanyang({ latestEducationType: "대학원(박사)", schoolName: "한양" }),
        master(),
        master({ majorName: "컴퓨터공학" }),
        doctor(),
      ],
      careers: [
        withValues(career, {
          employmentType: "아르바이트",
          terminationReason: "가상".repeat(11),
        }),
      ],
      languages: [language("TEPS", "9999", "2024-01-02")],
    }),
    expected: {
      finalEducation: "박사",
      highSchool: highSchoolFilled,
      universities: { 0: { school: "", start: "201703" } },
      // 한 줄뿐인 석사에 항목이 둘이면 고르지 않는다.
      master: { school: "", start: "", thesisTitle: "", thesisSummary: "" },
      doctor: { school: "한양대학교", thesisTitle: "가상 박사 논문" },
      careers: {
        0: {
          company: "테스트상사",
          work: "가상 업무 1",
          reason: "",
          employment: "고용형태",
        },
      },
      projects: { length: 0 },
      languages: { 0: { test: "" } },
      // 글자가 정확히 같은 학교가 없으면 고르지 않고 알린다.
      pending: { 0: "대학교 / 학교명 (1)" },
      openPopups: 0,
    },
  },
  "없는 학교와 빈 이력": {
    profile: profile({
      education: [
        highSchool,
        hanyang({
          latestEducationType: "대학(학사)",
          schoolName: "없는대학교",
        }),
        master(),
      ],
    }),
    expected: {
      finalEducation: "학사",
      highSchool: highSchoolFilled,
      noCollege: true,
      universities: { 0: { school: "", start: "201703" } },
      // 사이트가 숨긴 대학원 묶음에는 쓰지 않는다.
      masterShown: false,
      master: { school: "", start: "" },
      careers: { 0: { company: "" } },
      projects: { length: 0 },
      openPopups: 0,
    },
  },
  "사용자가 먼저 적은 값": {
    before: (page) =>
      page.evaluate(() => {
        const set = (selector, value) => {
          document.querySelector(selector).value = value;
        };
        document.querySelector('input[name="collageEnable"]').click();
        set(
          'div[name="collage"] [name="colDomastic"] input[name="schnmfull"]',
          "동양미래대학교",
        );
        set(
          'fieldset[name="univ"] [name="univDomastic"] input[name="schnmfull"]',
          "한양대학교",
        );
        set('[name="hsDomastic"] div[name="gradyyyymm"] input', "201001");
      }),
    profile: profile({
      education: [highSchool, sogang({ latestEducationType: "대학(학사)" })],
    }),
    expected: {
      highSchool: { end: "201001" },
      noCollege: false,
      college: { school: "동양미래대학교" },
      // 다른 학교를 골라 두었으면 프로필의 전공을 쓰지 않는다.
      universities: { 0: { school: "한양대학교", major: "", start: "201703" } },
      openPopups: 0,
    },
  },
  "전문대학만 있는 프로필": {
    profile: profile({ education: [college] }),
    expected: { noCollege: false, college: collegeFilled, openPopups: 0 },
  },
  "전문대학 칸에 남은 값": {
    before: (page) =>
      page.evaluate(() => {
        document.querySelector(
          'div[name="collage"] div[name="entyyyymm"] input',
        ).value = "201001";
      }),
    profile: profile({
      education: [
        highSchool,
        college,
        hanyang({ latestEducationType: "대학(학사)" }),
      ],
    }),
    expected: {
      // 지원자가 남긴 값이 있으면 해당없음을 끄지 않고 알리기만 한다.
      noCollege: true,
      college: { school: "", start: "201001", credits: "" },
      universities: { 0: { school: "한양대학교" } },
      pending: { length: 1, 0: "전문대학" },
      openPopups: 0,
    },
  },
  "목록 등급과 넘치는 자격증": {
    before: (page) =>
      page.evaluate(() => {
        document.querySelector(
          'fieldset[name="licenseField"] input[name="licensedate"]',
        ).value = "20100101";
      }),
    profile: profile({
      certifications: [
        certificate("정보처리기사", "한국산업인력공단", "2020-08-28"),
        certificate("SQLD(SQL개발자)", "한국데이터산업진흥원", "2021-06"),
        certificate("빅데이터분석기사", "한국데이터산업진흥원", "2022-07-15"),
        certificate("정보보안기사", "한국방송통신전파진흥원", "2023-06-30"),
      ],
      languages: [
        language("OPIc", "IH", "2024-03-02"),
        language("IELTS", "Overall 9.5", "2024-05-06"),
      ],
    }),
    expected: {
      certificates: {
        length: 3,
        // 지원자가 먼저 적은 취득일을 지킨다.
        0: { name: "정보처리기사", date: "20100101", number: "FAKE-0001" },
        // 일이 없는 취득일은 8자리 날짜로 만들지 않는다.
        1: { name: "SQL개발자(SQLD)", date: "" },
        2: { name: "빅데이터분석기사", date: "20220715" },
      },
      languages: {
        length: 2,
        0: { test: "OPIc", score: "IH(Intermediate High)", date: "20240302" },
        // 목록에 없는 등급은 비슷한 등급으로 바꾸지 않는다.
        1: { test: "", score: "" },
      },
      pending: {
        length: 4,
        0: "자격증/면허증: 지원서에 최대 3개까지만 넣을 수 있어 넣지 않았어요.",
        1: "공인외국어시험 / 외국어 (2)",
        2: "취득일 (1)",
        3: "취득일 (2)",
      },
      openPopups: 0,
    },
  },
};
