// 롯데그룹 통합 채용의 정답표
import { ABSENT, NO_OPTION, REGIONS, none, same } from "./decision.mjs";
import {
  eligibility,
  employmentType,
  militaryRank,
  transfer,
} from "./hplace-answers.mjs";

const FULL_REGIONS = [
  "서울특별시",
  "부산광역시",
  "대구광역시",
  "인천광역시",
  "광주광역시",
  "대전광역시",
  "울산광역시",
  "세종특별자치시",
  "경기도",
  "강원도",
  "충청북도",
  "충청남도",
  "전라북도",
  "전라남도",
  "경상북도",
  "경상남도",
  "제주특별자치도",
];

export const lotte = {
  title: "롯데",
  companies: ["lotte-grs", "lotte-mart"],
  fields: {
    // 남/여 단추가 있지만 본인인증 값으로 잠겨 있어 고를 수 없다.
    "personal.personal.gender": ABSENT,
    "education.highSchool.academicProcess": ABSENT,
    "education.highSchool.attendanceType": ABSENT,
    "education.highSchool.completionStatus": ABSENT,
    "education.highSchool.schoolRegion": {
      site: "소재지",
      answers: {
        ...Object.fromEntries(
          REGIONS.map((region, i) => [region, FULL_REGIONS[i]]),
        ),
        해외: none("국내·해외 단추를 바꾸고 나라까지 골라야 함"),
      },
    },
    "education.university.schoolType": ABSENT,
    "education.university.degreeLevel": ABSENT,
    "education.university.attendanceType": ABSENT,
    "education.university.completionStatus": {
      site: "대학교 졸업여부",
      also: ["전문대학 졸업여부"],
      answers: {
        ...same("졸업예정", "졸업", "수료"),
        재학중: none(NO_OPTION),
        중퇴: none(NO_OPTION),
        휴학: none(NO_OPTION),
      },
    },
    "education.university.schoolRegion": ABSENT,
    "education.university.gpaScale": {
      site: "대학교 기준만점",
      also: ["전문대학 기준만점"],
      answers: {
        "4.00": "4.0 만점",
        "4.30": "4.3 만점",
        "4.50": "4.5 만점",
        "100.00": "100 만점",
      },
    },
    "education.university.majorField": ABSENT,
    "education.university.transferStatus": {
      site: "대학교 입학여부",
      also: ["전문대학 입학여부"],
      answers: transfer,
    },
    "education.university.doubleMajorStatus": ABSENT,
    "education.university.minorStatus": ABSENT,
    "education.university.additionalMajorField": ABSENT,
    "education.university.minorField": ABSENT,
    "education.graduateSchool.degreeLevel": ABSENT,
    "education.graduateSchool.combinedDegreeStatus": ABSENT,
    "education.graduateSchool.attendanceType": ABSENT,
    "education.graduateSchool.schoolRegion": ABSENT,
    "education.graduateSchool.majorField": ABSENT,
    "education.graduateSchool.doubleMajorStatus": ABSENT,
    "education.graduateSchool.minorStatus": ABSENT,
    "education.graduateSchool.additionalMajorField": ABSENT,
    "education.graduateSchool.minorField": ABSENT,
    "education.education.latestEducationType": {
      site: "최종학력",
      answers: {
        고등학교: "고등학교",
        "전문대학(전문학사)": "전문학사",
        "대학(학사)": "학사",
        "대학원(석사)": "석사",
        "대학원(박사)": "박사",
        "대학원(석박사통합)": none("석사인지 박사인지 정할 수 없음"),
      },
    },
    "careers.career.employmentType": {
      site: "고용형태",
      answers: {
        ...employmentType,
        개인사업: "개인사업자",
        아르바이트: none("임시직은 뜻이 다름"),
        기타: none(NO_OPTION),
      },
    },
    "careers.career.employmentStatus": {
      site: "재직여부",
      answers: { 재직중: "재직", 퇴직: "퇴직" },
    },
    "publications.publicationPatent.type": ABSENT,
    "military.military.militaryStatus": {
      site: "병역여부",
      answers: {
        미필: "미필(미입대)",
        면제: "면제",
        군필: none("복무 형태로 나뉘어 병역구분으로 정함"),
        복무중: none("전역(예정)만 있음"),
        비대상: none("여성인지 외국인인지 모름"),
      },
    },
    "military.military.militaryType": {
      site: "병역여부",
      answers: {
        현역병: "사병(전역(예정))",
        공익근무요원: "공익근무요원(전역(예정))",
        전문연구요원: "병역특례(전역(예정))",
        산업기능요원: "병역특례(전역(예정))",
        상근예비역: none("단기사병은 다른 제도"),
      },
    },
    "military.military.militaryBranch": {
      site: "군별",
      answers: {
        ...same("육군", "해군", "공군", "의무소방"),
        해병대: "해병",
        의무경찰: "의경",
        전투경찰: none(NO_OPTION),
        해양경찰: none(NO_OPTION),
      },
    },
    "military.military.militaryRank": { site: "계급", answers: militaryRank },
    "veteran.veteran.veteranStatus": {
      site: "veteransrate",
      answers: { 비대상: "비대상", 대상: none("5%와 10% 중 어느 것인지 모름") },
    },
    "veteran.veteran.veteranRelation": ABSENT,
    "disability.disability.disabilityStatus": {
      site: "defectyn",
      answers: eligibility,
    },
    "disability.disability.disabilityGrade": ABSENT,
    "military.military.dischargeType": ABSENT,
    "disability.disability.disabilityType": ABSENT,
  },
  // 아직 고치지 않은 제품 버그. 고쳐지면 검사가 그 줄을 지우라고 알린다.
  known: {
    "#635": [
      "military.military.militaryStatus",
      "military.military.militaryType 상근예비역",
    ],
    "#636": [
      "education.education.latestEducationType 고등학교",
      "education.education.latestEducationType 전문대학(전문학사)",
    ],
  },
  others: {
    "본인이 고르는 칸": ["지원경로", "question-", "lastestSchool"],
    "프로필에 항목이 없음": ["기업형태", "campuscd"],
    "프로필에서는 직접 쓰거나 검색하는 칸": [
      "병과",
      "국적",
      "점수/등급",
      "대륙",
      "대륙명",
      "국가명",
      "언어",
      "전공 대분류",
      "전공 중분류",
      "전문대학 전공 대계열",
      "전문대학 전공 중계열",
      "대학원(석사) 입학여부",
      "대학원(석사) 졸업여부",
      "대학원(석사) 기준만점",
      "대학원(박사) 입학여부",
      "대학원(박사) 졸업여부",
      "대학원(박사) 기준만점",
    ],
    "검색 창 안에서 고르는 조건": ["edulvlcd", "schtypecd"],
    "사이트가 처음부터 골라 두는 국내·해외": [
      "hs-region",
      "col-region",
      "univ-region",
      "ms-region",
      "dr-region",
    ],
    "전문대학 해당없음": ["collageEnable"],
  },
};
