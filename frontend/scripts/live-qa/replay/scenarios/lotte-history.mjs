// 롯데 이력사항 시나리오. 인물은 모두 가짜이고, 정답은 사람이 적은 값이다.
import { BLANK } from "../grade.mjs";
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
  compensation: { desiredPosition: "", desiredSalary: "", previousSalary: "" },
  ...parts,
});
const hanyang = (values) =>
  withValues(university, {
    schoolName: "한양대학교",
    majorName: "경영학",
    transferStatus: "비해당",
    doubleMajorStatus: "없음",
    additionalMajorField: "",
    additionalMajorName: "",
    latestEducationType: "",
    ...values,
  });
const sogang = (values) => hanyang({ schoolName: "서강대학교", ...values });
const master = (values) =>
  withValues(graduate, {
    schoolName: "한양대학교",
    majorName: "경영학",
    admissionType: "",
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

// 재직을 고르면 사이트가 퇴사년월에 이번 달을 넣는다.
const today = new Date();
const thisMonth = `${today.getFullYear()}${String(today.getMonth() + 1).padStart(2, "0")}`;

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
const universityFilled = {
  school: "한양대학교",
  major: "경영학",
  start: "201703",
  end: "202102",
  admission: "입학",
  completion: "졸업",
  gpa: "3.70",
  gpaScale: "4.5 만점",
  credits: "130",
};
const masterFilled = {
  school: "한양대학교",
  major: "경영학",
  start: "202103",
  end: "202302",
  completion: "졸업",
  gpa: "4.20",
  gpaScale: "4.5 만점",
  thesisTitle: "가상 논문",
  thesisSummary: "가상 논문 요약",
};
const doctorFilled = {
  ...masterFilled,
  start: "202303",
  end: "202508",
  thesisTitle: "가상 박사 논문",
  thesisSummary: "가상 박사 논문 요약",
};
const careerFilled = {
  company: "테스트상사",
  status: "퇴직",
  start: "202303",
  end: "202402",
  reason: "이직",
  employment: "정규직",
  department: "개발팀",
  work: "가상 업무 1",
};
// 사이트의 자격증 목록에 적힌 기관명
const DATA_AGENCY =
  "한국데이터산업진흥원(한국데이터베이스진흥원, 한국데이터진흥원)";

// 사이트가 처음부터 골라 두는 값
const always = {
  "고등학교 국내·외 구분": ["국내"],
  "대학교 국내·외 구분": ["국내"],
  "최종졸업(예정)대학": ["고름"],
  희망연봉: ["0"],
};
const collegeShown = { "전문대학 국내·외 구분": ["국내"] };
// 최종학력이 고등학교, 전문학사, 학사면 사이트가 대학원 묶음을 숨긴다.
const graduateShown = {
  "대학원(석사) 국내·외 구분": ["국내"],
  "대학원(박사) 국내·외 구분": ["국내"],
};

const blankFor = (reason, ...names) =>
  Object.fromEntries(names.map((name) => [name, reason]));
const notGiven = (...names) => blankFor(BLANK.notGiven, ...names);
const PDF = "(20MB 이하의 PDF파일만)";
const alwaysBlank = {
  ...blankFor(
    BLANK.notInProfile,
    "대학교 졸업기준 학점",
    "입사가능일",
    "기업형태",
    "사업분야",
    "매출규모",
    "소재지",
  ),
  ...blankFor(BLANK.file, `경력기술서명 ${PDF}`, `포트폴리오명 ${PDF}`),
  // 최종직위가 직급인지 직책인지 정할 수 없고, 담당업무는 필수인 수행업무 칸에 넣는다.
  ...blankFor(BLANK.ambiguous, "직책", "경력사항 담당업무"),
};
const plainBlank = {
  ...alwaysBlank,
  ...notGiven("대학교 복수전공", "대학교 부전공", "희망직급"),
};
const collegeBlank = { "전문대학 졸업기준 학점": BLANK.notInProfile };
const graduateBlank = {
  ...blankFor(
    BLANK.notInProfile,
    "대학원(석사) 졸업기준 학점",
    "대학원(박사) 졸업기준 학점",
  ),
  [`논문 파일명 ${PDF}`]: BLANK.file,
};
const careerBlank = {
  "careers.grade": BLANK.ambiguous,
  "careers.salary": BLANK.notInProfile,
};

export const scenarios = {
  "모든 묶음": {
    profile: profile({
      education: [
        highSchool,
        hanyang({
          latestEducationType: "대학원(박사)",
          doubleMajorStatus: "있음",
          additionalMajorName: "국어국문학",
          minorStatus: "있음",
          minorName: "컴퓨터공학",
        }),
        hanyang({
          majorName: "없는전공학과",
          transferStatus: "해당",
          startDate: "2019-03-02",
          endDate: "",
          completionStatus: "졸업예정",
        }),
        master({ admissionType: "신입학" }),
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
      compensation: base.compensation,
    }),
    expected: {
      ...always,
      ...graduateShown,
      finalEducation: "박사",
      highSchool: highSchoolFilled,
      noCollege: true,
      "대학교 국내·외 구분": ["국내", "국내"],
      universities: {
        length: 2,
        0: universityFilled,
        // 목록에 없는 전공은 비우고 학교만 남긴다.
        1: {
          ...universityFilled,
          major: "",
          start: "201903",
          end: "",
          admission: "편입",
          completion: "졸업예정",
        },
      },
      "대학교 복수전공": ["국어국문학", ""],
      "대학교 부전공": ["컴퓨터공학", ""],
      master: { ...masterFilled, admission: "입학" },
      doctor: { ...doctorFilled, major: "컴퓨터공학", gpa: "4.30" },
      희망연봉: ["4000"],
      // 사이트의 직급 목록에 없는 직위다.
      희망직급: [""],
      // 비어 있는 칸마다 한 줄씩 나온다.
      pending: {
        length: 8,
        0: "대학교 / 주전공명 (2)",
        1: "공인외국어시험 / 외국어 (3)",
        2: "공인외국어시험 / 시험명 (3)",
        3: "공인외국어시험 / 등급/점수 (3)",
        4: "공인외국어시험 / 취득일 (3)",
        5: "자격증명 (3)",
        6: "발급기관 (3)",
        7: "희망직위",
      },
      careers: {
        length: 2,
        0: careerFilled,
        1: {
          ...careerFilled,
          company: "샘플테크",
          status: "재직",
          start: "202404",
          end: thisMonth,
          reason: "",
          employment: "계약직",
        },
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
        1: {
          name: "SQL개발자(SQLD)",
          issuer: DATA_AGENCY,
          date: "20210625",
          number: "FAKE-0001",
        },
        // 발급기관이 다르면 고르지 않는다. 직접 쓰는 칸은 채운다.
        2: { name: "", issuer: "", date: "20220715", number: "FAKE-0001" },
      },
      languages: {
        length: 3,
        0: { language: "영어", test: "TEPS", score: "950", date: "20240102" },
        1: {
          language: "영어",
          test: "IELTS",
          score: "Overall 7.0",
          date: "20240506",
        },
        // 성적 조회가 필요한 시험은 사용자가 고른다.
        2: { language: "", test: "", score: "", date: "" },
      },
      openPopups: 0,
    },
    blank: {
      ...alwaysBlank,
      ...graduateBlank,
      ...careerBlank,
      "master.credits": BLANK.notInProfile,
      "doctor.credits": BLANK.notInProfile,
      "doctor.admission": BLANK.notGiven,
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
      ...always,
      ...collegeShown,
      ...graduateShown,
      // 화면에 없는 최종학력은 고르지 않는다.
      finalEducation: "",
      highSchool: highSchoolFilled,
      noCollege: false,
      college: collegeFilled,
      "대학교 국내·외 구분": ["국내", "국내"],
      universities: {
        length: 2,
        0: universityFilled,
        1: { ...universityFilled, major: "컴퓨터공학" },
      },
      master: masterFilled,
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...collegeBlank,
      ...graduateBlank,
      ...notGiven(
        "master.admission",
        "doctor",
        "careers",
        "projects",
        "certificates",
        "languages",
      ),
      "master.credits": BLANK.notInProfile,
    },
  },
  "화면과 맞지 않는 값": {
    profile: profile({
      compensation: {
        ...base.compensation,
        desiredPosition: "",
        desiredSalary: "회사 내규에 따름",
      },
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
      ...always,
      ...graduateShown,
      finalEducation: "박사",
      highSchool: highSchoolFilled,
      noCollege: true,
      universities: { 0: { ...universityFilled, school: "", major: "" } },
      doctor: doctorFilled,
      careers: { 0: { ...careerFilled, reason: "", employment: "" } },
      languages: { 0: { language: "", test: "", score: "", date: "" } },
      // 글자가 정확히 같은 학교가 없으면 고르지 않고 알린다.
      // 숫자가 아닌 희망연봉은 쓰지 않는다.
      pending: { 0: "대학교 / 학교명 (1)", 15: "희망연봉(만원)" },
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...graduateBlank,
      ...careerBlank,
      // 한 줄뿐인 석사에 항목이 둘이면 고르지 않는다.
      master: BLANK.ambiguous,
      "doctor.credits": BLANK.notInProfile,
      ...notGiven("doctor.admission", "projects", "certificates"),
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
      ...always,
      finalEducation: "학사",
      highSchool: highSchoolFilled,
      noCollege: true,
      universities: { 0: { ...universityFilled, school: "", major: "" } },
      // 사이트가 숨긴 대학원 묶음에는 쓰지 않는다.
      masterShown: false,
      master: { school: "", start: "" },
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...notGiven("careers", "projects", "certificates", "languages"),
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
        set('input[name="salary"]', "3500");
      }),
    profile: profile({
      compensation: { ...base.compensation, desiredPosition: "" },
      education: [highSchool, sogang({ latestEducationType: "대학(학사)" })],
    }),
    expected: {
      ...always,
      ...collegeShown,
      finalEducation: "학사",
      highSchool: { ...highSchoolFilled, end: "201001" },
      희망연봉: ["3500"],
      noCollege: false,
      college: { school: "동양미래대학교" },
      // 다른 학교를 골라 두었으면 프로필의 전공을 쓰지 않는다.
      universities: { 0: { ...universityFilled, major: "" } },
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...collegeBlank,
      ...notGiven(
        "college.major",
        "college.start",
        "college.end",
        "college.admission",
        "college.completion",
        "college.gpa",
        "college.gpaScale",
        "college.credits",
        "careers",
        "projects",
        "certificates",
        "languages",
      ),
    },
  },
  "전문대학만 있는 프로필": {
    profile: profile({ education: [college] }),
    expected: {
      ...always,
      ...collegeShown,
      ...graduateShown,
      noCollege: false,
      college: collegeFilled,
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...collegeBlank,
      ...graduateBlank,
      ...notGiven(
        "finalEducation",
        "highSchool",
        "universities",
        "master",
        "doctor",
        "careers",
        "projects",
        "certificates",
        "languages",
      ),
    },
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
        // 프로필 화면은 최종학력을 첫 대학 항목에 저장한다.
        withValues(college, { latestEducationType: "대학(학사)" }),
        hanyang(),
      ],
    }),
    expected: {
      ...always,
      finalEducation: "학사",
      highSchool: highSchoolFilled,
      // 지원자가 남긴 값이 있으면 해당없음을 끄지 않고 알리기만 한다.
      noCollege: true,
      college: { school: "", start: "201001", credits: "" },
      universities: { 0: universityFilled },
      pending: { length: 1, 0: "전문대학" },
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...notGiven("careers", "projects", "certificates", "languages"),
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
      ...always,
      ...graduateShown,
      noCollege: true,
      certificates: {
        length: 3,
        // 지원자가 먼저 적은 취득일을 지킨다.
        0: {
          name: "정보처리기사",
          issuer: "한국산업인력공단",
          date: "20100101",
          number: "FAKE-0001",
        },
        // 일이 없는 취득일은 8자리 날짜로 만들지 않는다.
        1: {
          name: "SQL개발자(SQLD)",
          issuer: DATA_AGENCY,
          date: "",
          number: "FAKE-0001",
        },
        2: {
          name: "빅데이터분석기사",
          issuer: "한국데이터산업진흥원",
          date: "20220715",
          number: "FAKE-0001",
        },
      },
      languages: {
        length: 2,
        0: {
          language: "영어",
          test: "OPIc",
          score: "IH(Intermediate High)",
          date: "20240302",
        },
        // 목록에 없는 등급은 비슷한 등급으로 바꾸지 않는다.
        1: { language: "", test: "", score: "", date: "" },
      },
      pending: {
        length: 7,
        0: "자격증/면허증: 지원서에 최대 3개까지만 넣을 수 있어 넣지 않았어요.",
        1: "공인외국어시험 / 외국어 (2)",
        2: "공인외국어시험 / 시험명 (2)",
        3: "공인외국어시험 / 등급/점수 (2)",
        4: "공인외국어시험 / 취득일 (2)",
        5: "취득일 (1)",
        6: "취득일 (2)",
      },
      openPopups: 0,
    },
    blank: {
      ...plainBlank,
      ...graduateBlank,
      ...notGiven(
        "finalEducation",
        "highSchool",
        "universities",
        "master",
        "doctor",
        "careers",
        "projects",
      ),
    },
  },
};
