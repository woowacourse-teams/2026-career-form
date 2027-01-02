// 에이치닷 옛 방식(MRS2) 시나리오. 공용 가짜 프로필을 바탕으로 하고, 정답은 사람이 적은 값이다.
import { BLANK } from "../grade.mjs";
import { fullProfile, withValues } from "./profile.mjs";

const profile = fullProfile();
// 사이트의 군별 이름은 해병, 전경, 해경, 의경이다. 이름이 다른 해병대로 확인한다.
const marine = {
  ...profile,
  military: {
    ...profile.military,
    militaryBranch: "military-branch:marine-corps",
  },
};
const person = {
  englishName: "Kim Gasang",
  genderFlag: "남",
  birthday: "1996.03.15",
  nationality: "대한민국",
  currentAddress: {
    zipCode: "63309",
    address: "제주특별자치도 제주시 첨단로 242",
    detailAddress: "101호",
  },
  patriot: { patriotYn: "비대상" },
  // 사이트가 복무기간을 월까지만 남긴다.
  military: {
    militaryTypeCode: "군필",
    militaryBranchCode: "해병",
    militaryPositionCode: "병장",
    militaryStartDate: "2018.03",
    militaryEndDate: "2019.10",
    militaryDischargeCode: "만기제대",
  },
  openPopups: 0,
};
const basicBlank = {
  applySector: BLANK.applicant,
  recommender: BLANK.notInProfile,
  applyChannel: BLANK.notInProfile,
  pictureFile: BLANK.file,
};

export const gsencBasic = {
  "모든 칸과 현주소": {
    profile: marine,
    expected: {
      ...person,
      emergencyContact: { contact: "01011112222" },
      pending: { length: 0 },
    },
    blank: {
      ...basicBlank,
      joinPossibleDate: BLANK.notInProfile,
      additionalInfo: BLANK.notInProfile,
      "emergencyContact.comment": BLANK.notInProfile,
    },
  },
};
/** 지원자가 사이트의 우편번호 창에서 주소를 고르고, 지원서에서 상세주소를 고친 화면을 만든다. */
const chosenAddress = (detail) => async (page) => {
  const { zipCode, address, detailAddress } = person.currentAddress;
  await page.locator('.btn-add[data-type="currentAddress"]').click();
  await page.locator("input.keyword").fill(address);
  await page.locator("button.search_button").click();
  await page.locator("a.selector").click();
  await page.locator(".internal input.details").fill(detailAddress);
  await page.locator('[data-button="modalSubmit"]').click();
  await page.locator("#Dialog").getByRole("button", { name: "확인" }).click();
  await page
    .locator('.postCode[data-type="currentAddress"]')
    .filter({ hasText: zipCode })
    .waitFor();
  await page.locator('[name="currentAddress.detailAddress"]').fill(detail);
};
Object.assign(gsencBasic, {
  "주소는 골랐고 상세주소만 빈 화면": {
    ...gsencBasic["모든 칸과 현주소"],
    before: chosenAddress(""),
  },
  "지원자가 같은 주소를 이미 고른 화면": {
    ...gsencBasic["모든 칸과 현주소"],
    before: chosenAddress(person.currentAddress.detailAddress),
  },
  "지원자가 다른 상세주소를 적은 화면": {
    ...gsencBasic["모든 칸과 현주소"],
    before: chosenAddress("202호"),
    expected: {
      ...gsencBasic["모든 칸과 현주소"].expected,
      currentAddress: { ...person.currentAddress, detailAddress: "202호" },
      pending: { length: 1, 0: "상세주소" },
    },
  },
});
export const ahnlabBasic = {
  "모든 칸과 현주소": {
    profile: marine,
    expected: {
      ...person,
      military: { ...person.military, militaryRole: "통신병" },
      handicap: { handicapYn: "비대상" },
      // 사이트가 연봉에 0을 넣어 둔다. 이미 있는 값은 덮어쓰지 않고 확인 필요에 알린다.
      hopeSalary: "0",
      latestSalary: "0",
      pending: { length: 2, 0: "희망연봉(만원)", 1: "직전연봉(만원)" },
    },
    blank: basicBlank,
  },
};
ahnlabBasic["주소는 골랐고 상세주소만 빈 화면"] = {
  ...ahnlabBasic["모든 칸과 현주소"],
  before: chosenAddress(""),
};
ahnlabBasic["장애 대상과 일반 이름의 장애 유형"] = {
  ...ahnlabBasic["모든 칸과 현주소"],
  profile: {
    ...marine,
    disability: {
      ...marine.disability,
      disabilityStatus: "disability-status:eligible",
      disabilityType: "지적장애",
      disabilityGrade: "disability-grade:severe",
    },
  },
  expected: {
    ...ahnlabBasic["모든 칸과 현주소"].expected,
    handicap: {
      handicapYn: "대상",
      handicapGradeCode: "심한 장애인",
      handicapContentsCode: "지적장애(정신박약/정신지체)",
    },
  },
};

const major = (majorName, majorTypeCode = "주전공") => ({
  majorName,
  majorTypeCode,
  dayOrNight: "주간",
});
// 전공은 사이트 검색 결과에 프로필과 똑같은 이름이 있으면 그것을 고른다. 입학일과 졸업일은 월까지만 받는다.
const schools = {
  highschool: {
    graduationTypeCode: "졸업",
    academyName: "서울고등학교",
    locationCode: "서울",
    dayOrNight: "주간",
    entranceDate: "2012.03",
    graduationDate: "2015.02",
  },
  college: {
    0: {
      degreeTypeCode: "전문학사",
      academyName: "동양미래대학교",
      locationCode: "서울",
      entranceDate: "2015.03",
      graduationDate: "2017.02",
      entranceTypeCode: "입학",
      graduationTypeCode: "졸업",
      collegeMajor: { 0: major("컴퓨터소프트웨어공학과") },
      score: "3.9",
      perfectScore: "4.5",
    },
    1: {
      degreeTypeCode: "학사",
      academyName: "한양대학교",
      locationCode: "서울",
      entranceDate: "2017.03",
      graduationDate: "2021.02",
      entranceTypeCode: "편입",
      graduationTypeCode: "졸업",
      collegeMajor: {
        0: major("경영학부"),
        1: { majorName: "경제금융학부", majorTypeCode: "복수전공" },
      },
      score: "3.7",
      perfectScore: "4.5",
    },
  },
  graduateSchool: {
    0: {
      degreeTypeCode: "석사",
      // 사이트의 학교 목록에 없는 이름이라 고르지 않고 알린다.
      academyName: "",
      locationCode: "서울",
      entranceDate: "2021.03",
      graduationDate: "2023.02",
      graduationTypeCode: "졸업",
      collegeMajor: { 0: major("건축설계학과") },
      score: "4.2",
      perfectScore: "4.5",
    },
  },
};
const secondCareer = {
  careerCriteriaCodeSn: "계약직",
  company: "샘플테크",
  entranceDate: "2024.04.01",
  department: "운영팀",
  position: "대리",
  assignedTask: "가상 업무 2",
};
const careers = {
  0: {
    careerCriteriaCodeSn: "정규직",
    company: "테스트상사",
    workingStatusCode: "퇴사",
    entranceDate: "2023.03.02",
    leavingDate: "2024.02.29",
    department: "개발팀",
    position: "사원",
    assignedTask: "가상 업무 1",
    retirementReason: "이직",
  },
  1: {
    ...secondCareer,
    workingStatusCode: "퇴사",
    leavingDate: "2025.10.31",
    retirementReason: "계약 만료",
  },
};
// 계열은 정할 수 없고, 대학원은 사이트의 학교 목록에 없다. 비워 두고 모두 알려야 한다.
const historyPending = {
  length: 5,
  0: "대학교 / 주전공 계열 (1)",
  1: "대학교 / 주전공 계열 (2)",
  2: "대학교 / 복수전공 계열 (2)",
  3: "대학원 / 학교명 (1)",
  4: "대학원 / 주전공 계열 (1)",
};
const historyBlank = {
  "highschool.highschoolCategoryCode": BLANK.notInProfile,
  "college.headOrBranch": BLANK.notInProfile,
  "graduateSchool.headOrBranch": BLANK.notInProfile,
  "graduateSchool.collegeCategoryCode": BLANK.notInProfile,
  // 프로필의 계열은 공학계열처럼 넓고 사이트는 공학계열(건축)처럼 나뉘어 있다.
  "college.collegeMajor.majorCategoryCode": BLANK.ambiguous,
  "graduateSchool.collegeMajor.majorCategoryCode": BLANK.ambiguous,
  // 프로필의 주야간은 학교마다 하나다. 복수전공의 주야간은 따로 적지 않는다.
  "college.collegeMajor.dayOrNight": BLANK.notInProfile,
};

export const gsencHistory = {
  "학력, 경력, 프로젝트": {
    profile,
    expected: {
      ...schools,
      career: careers,
      project: {
        0: {
          projectName: "가상 프로젝트 1",
          startDate: "2022.03.02",
          endDate: "2022.08.31",
          role: "가상 역할 1",
        },
        1: {
          projectName: "가상 프로젝트 2",
          startDate: "2022.09.01",
          endDate: "2023.01.31",
          role: "가상 역할 2",
        },
      },
      pending: historyPending,
    },
    blank: {
      ...historyBlank,
      "project.clientName": BLANK.notInProfile,
      "project.workplace": BLANK.notInProfile,
    },
  },
};
const [firstCareer, lastCareer] = profile.careers;
const isUniversity = ({ sectionId, values }) =>
  sectionId === "university" && values.schoolType === "대학교";
// 저장할 때 검색하지 않은 학교와 전공이다. 전체 목록에서 찾아야 답할 수 있다.
gsencHistory["저장할 때 쓰지 않은 학교와 전공"] = {
  profile: {
    ...profile,
    education: profile.education.filter(isUniversity).map((entry) =>
      withValues(entry, {
        schoolName: "연세대학교",
        majorName: "기계공학과",
        doubleMajorStatus: "없음",
        additionalMajorName: "",
      }),
    ),
    careers: [],
    projects: [],
  },
  expected: {
    college: {
      0: {
        ...schools.college[1],
        academyName: "연세대학교",
        collegeMajor: { 0: major("기계공학과") },
      },
    },
    pending: { length: 1, 0: "대학교 / 주전공 계열 (1)" },
  },
  // 전공이 하나라 주야간이 채워진다. 복수전공의 주야간을 비우는 이유는 쓰지 않는다.
  blank: {
    "college.headOrBranch": BLANK.notInProfile,
    "college.collegeMajor.majorCategoryCode": BLANK.ambiguous,
    highschool: BLANK.notGiven,
    graduateSchool: BLANK.notGiven,
    career: BLANK.notGiven,
    project: BLANK.notGiven,
  },
};
const ownProject = {
  projectName: "지원자 프로젝트",
  startDate: "2022.05.01",
  endDate: "2022.06.30",
};
gsencHistory["재직 중인 경력과 지원자가 적은 프로젝트"] = {
  profile: {
    ...profile,
    education: [],
    careers: [
      firstCareer,
      withValues(lastCareer, {
        employmentStatus: "재직중",
        endDate: "",
        terminationReason: "",
      }),
    ],
  },
  async before(page) {
    for (const [name, value] of Object.entries(ownProject)) {
      const input = page.locator(`[name="project[0].${name}"]:enabled`);
      await input.fill(value);
      await input.press("Tab");
    }
  },
  expected: {
    career: {
      0: careers[0],
      1: {
        ...secondCareer,
        workingStatusCode: "재직중",
      },
    },
    project: {
      0: ownProject,
      1: gsencHistory["학력, 경력, 프로젝트"].expected.project[0],
      2: gsencHistory["학력, 경력, 프로젝트"].expected.project[1],
    },
    // 지원자가 적은 줄은 프로필과 달라 네 칸을 알린다.
    pending: {
      length: 4,
      0: "프로젝트 이름",
      1: "활동 시작일",
      2: "활동 종료일",
      3: "담당 역할",
    },
  },
  blank: {
    highschool: BLANK.notGiven,
    college: BLANK.notGiven,
    graduateSchool: BLANK.notGiven,
    "project.clientName": BLANK.notInProfile,
    "project.workplace": BLANK.notInProfile,
    "project.role": BLANK.applicant,
    "career.retirementReason": BLANK.notGiven,
  },
};

export const ahnlabHistory = {
  "학력과 경력": {
    profile,
    expected: {
      ...schools,
      graduateSchool: {
        0: { ...schools.graduateSchool[0], entranceTypeCode: "입학" },
      },
      career: careers,
      pending: historyPending,
    },
    blank: {
      ...historyBlank,
      "college.collegeCategoryCode": BLANK.notInProfile,
    },
  },
};

const qualification = {
  profile: {
    ...profile,
    education: profile.education
      .filter((e) => ["highSchool", "graduateSchool"].includes(e.sectionId))
      .map((e) =>
        e.sectionId === "highSchool"
          ? withValues(e, { academicProcess: "대입 검정고시" })
          : withValues(e, { admissionType: "편입학" }),
      ),
    careers: [],
    projects: [],
  },
};
const qualificationBlank = {
  ...historyBlank,
  college: BLANK.notGiven,
  career: BLANK.notGiven,
};
// 검정고시를 고르면 사이트가 학교 칸을 잠근다. 잠긴 칸은 알리지 않는다.
const qualificationPending = {
  length: 2,
  0: "대학원 / 학교명 (1)",
  1: "대학원 / 주전공 계열 (1)",
};
gsencHistory["대입 검정고시"] = {
  ...qualification,
  expected: {
    highschool: { graduationTypeCode: "검정고시" },
    graduateSchool: schools.graduateSchool,
    pending: qualificationPending,
  },
  blank: { ...qualificationBlank, project: BLANK.notGiven },
};
ahnlabHistory["대입 검정고시와 편입학"] = {
  ...qualification,
  expected: {
    highschool: { graduationTypeCode: "검정고시" },
    graduateSchool: {
      0: { ...schools.graduateSchool[0], entranceTypeCode: "편입" },
    },
    pending: qualificationPending,
  },
  blank: qualificationBlank,
};

const license = (licenseName, organization, registNumber, acquireDate) => ({
  licenseName,
  organization,
  registNumber,
  acquireDate,
});
const licenses = {
  0: license("정보처리기사", "한국산업인력공단", "FAKE-0001", "2020.08.28"),
  1: license(
    "SQLD(SQL개발자)",
    "한국데이터산업진흥원",
    "FAKE-0002",
    "2021.06.25",
  ),
  2: license(
    "빅데이터분석기사",
    "한국데이터산업진흥원",
    "FAKE-0003",
    "2022.07.15",
  ),
  3: license(
    "네트워크관리사2급",
    "한국정보통신자격협회",
    "FAKE-0004",
    "2019.11.20",
  ),
};
// 토익은 사이트가 YBM 인증을 요구해 고르지 않는다. 그 줄은 지원자가 직접 고른다.
const extraBlank = {
  // 프로필의 취득일은 시험을 본 날이 아니다.
  "languageExam.examDate": BLANK.notInProfile,
};
const exams = {
  0: {
    languageExamName: "OPIc(영어)",
    registNumber: "FAKE-OPIC-01",
    gradeCode: "Intermediate High",
  },
  1: { languageExamName: "" },
};
const certifiedExam = (from) => ({
  [from]: "공인외국어시험 / 시험명 (2)",
  [from + 1]: "공인외국어시험 / 등급/점수 (2)",
});
export const gsencExtra = {
  "어학과 자격증": {
    profile,
    expected: {
      languageExam: exams,
      license: licenses,
      pending: { length: 2, ...certifiedExam(0) },
    },
    blank: extraBlank,
  },
};
export const ahnlabExtra = {
  "어학, 외국어, 자격증": {
    profile,
    expected: {
      languageExam: exams,
      license: licenses,
      languageSkill: { 0: { languageCode: "영어" } },
      pending: {
        length: 3,
        0: "외국어활용능력 / 회화수준 (1)",
        ...certifiedExam(1),
      },
    },
    blank: {
      ...extraBlank,
      // 프로필의 상, 중, 하는 사이트의 다섯 단계 가운데 무엇인지 정할 수 없다.
      "languageSkill.speakingLevelCodeSn": BLANK.ambiguous,
      "languageSkill.writingLevelCodeSn": BLANK.notInProfile,
      "languageSkill.readingLevelCodeSn": BLANK.notInProfile,
      overseaExperience: BLANK.notInProfile,
      softwareSkill: BLANK.notInProfile,
      award: BLANK.notInProfile,
      education: BLANK.notInProfile,
    },
  },
};
