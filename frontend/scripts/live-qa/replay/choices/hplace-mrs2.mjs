// 에이치닷 옛 방식의 정답표
import { ABSENT, TYPED, leave } from "./decision.mjs";
import * as A from "./hplace-answers.mjs";

export const hplaceMrs2 = {
  title: "에이치닷 옛 방식",
  companies: ["gsenc", "ahnlab"],
  fields: {
    "personal.personal.gender": { site: "성별", answers: A.gender },
    "education.highSchool.academicProcess": {
      site: "고등학교졸업구분",
      answers: {
        고등학교: leave("재학 상태로 졸업구분을 고름"),
        "대입 검정고시": "검정고시",
      },
    },
    "education.highSchool.attendanceType": {
      site: "주간야간",
      answers: A.dayOrNight,
    },
    "education.highSchool.completionStatus": {
      site: "고등학교졸업구분",
      answers: { ...A.schoolStatus, 수료: A.graduateDegree.석박사통합 },
    },
    "education.highSchool.schoolRegion": {
      site: "고등학교소재지",
      answers: A.region,
    },
    "education.university.schoolType": ABSENT,
    "education.university.degreeLevel": {
      site: "대학교학위구분",
      answers: { 전문학사: "전문학사", 학사: "학사" },
    },
    "education.university.attendanceType": {
      site: "대학교전공명 주야간",
      answers: A.dayOrNight,
    },
    "education.university.completionStatus": {
      site: "대학교졸업구분",
      answers: { ...A.schoolStatus, 수료: "수료" },
    },
    "education.university.schoolRegion": {
      site: "대학교소재지",
      answers: A.region,
    },
    "education.university.gpaScale": {
      site: "대학교성적",
      answers: A.gpaScale,
    },
    "education.university.majorField": {
      site: "대학교전공명 계열",
      answers: A.majorField,
    },
    "education.university.transferStatus": {
      site: "대학교입학구분",
      answers: A.transfer,
    },
    "education.university.doubleMajorStatus": {
      site: "대학교전공명 구분",
      answers: A.secondMajor("복수전공"),
    },
    "education.university.minorStatus": {
      site: "대학교전공명 구분",
      answers: A.secondMajor("부전공"),
    },
    "education.university.additionalMajorField": {
      site: "대학교전공명 계열",
      answers: A.majorField,
    },
    "education.university.minorField": {
      site: "대학교전공명 계열",
      answers: A.majorField,
    },
    "education.graduateSchool.degreeLevel": {
      site: "대학원학위구분",
      answers: A.graduateDegree,
    },
    "education.graduateSchool.combinedDegreeStatus": ABSENT,
    "education.graduateSchool.attendanceType": {
      site: "대학원전공명 주야간",
      answers: A.dayOrNight,
    },
    "education.graduateSchool.schoolRegion": {
      site: "대학원소재지",
      answers: A.region,
    },
    "education.graduateSchool.majorField": {
      site: "대학원전공명 계열",
      answers: A.majorField,
    },
    "education.graduateSchool.doubleMajorStatus": {
      site: "대학원전공명 구분",
      answers: A.secondMajor("복수전공"),
    },
    "education.graduateSchool.minorStatus": {
      site: "대학원전공명 구분",
      answers: A.secondMajor("부전공"),
    },
    "education.graduateSchool.additionalMajorField": {
      site: "대학원전공명 계열",
      answers: A.majorField,
    },
    "education.graduateSchool.minorField": {
      site: "대학원전공명 계열",
      answers: A.majorField,
    },
    "education.education.latestEducationType": ABSENT,
    "careers.career.employmentType": {
      site: "고용형태",
      answers: A.employmentType,
    },
    "careers.career.employmentStatus": {
      site: "재직기간",
      answers: A.employmentStatus,
    },
    "publications.publicationPatent.type": ABSENT,
    "military.military.militaryStatus": {
      site: "병역구분",
      answers: A.militaryStatus,
    },
    "military.military.militaryType": ABSENT,
    "military.military.militaryBranch": {
      site: "군별",
      answers: {
        육군: "육군",
        해군: "해군",
        공군: "공군",
        해병대: "해병",
        전투경찰: "전경",
        해양경찰: "해경",
        의무경찰: "의경",
        의무소방: "의무소방",
      },
    },
    "military.military.militaryRank": { site: "계급", answers: A.militaryRank },
    "veteran.veteran.veteranStatus": {
      site: "보훈여부",
      answers: A.eligibility,
    },
    "veteran.veteran.veteranRelation": TYPED,
    "disability.disability.disabilityStatus": {
      site: "장애여부",
      answers: A.eligibility,
    },
    "disability.disability.disabilityGrade": {
      site: "장애여부 정도",
      answers: A.disabilityGrade,
    },
    "military.military.dischargeType": {
      site: "제대구분",
      answers: A.dischargeType,
    },
    "disability.disability.disabilityType": {
      site: "장애여부 유형",
      answers: { ...A.disabilityType, 췌장장애: "췌장장애" },
    },
  },
  // 프로필의 고르는 칸과 이어지지 않는 목록. 여기에도 정답에도 없는 목록이 저장본에 있으면 실패한다.
  // 아직 고치지 않은 제품 버그. 고쳐지면 검사가 그 줄을 지우라고 알린다.
  known: {
    "#632": ["education.highSchool.academicProcess 대입 검정고시"],
    "#633": [
      "disability.disability.disabilityType 뇌전증장애",
      "disability.disability.disabilityType 장루·요루장애",
      "disability.disability.disabilityType 지적장애",
      "disability.disability.disabilityType 자폐성장애",
    ],
  },
  others: {
    "본인이 고르는 칸": ["지원분야", "지원경로"],
    "프로필에 항목이 없음": [
      "보훈여부 비율",
      "계열",
      "대학교학과계열",
      "대학원학과계열",
      "사용기간",
      "해외경험목적",
      "활용능력구분",
      "활용수준",
    ],
    "프로필에서는 직접 쓰거나 검색하는 칸": [
      "대학교본교분교구분",
      "대학원본교분교구분",
      "대학원성적",
      "대학원졸업구분",
      "대학원입학구분",
      "외국어활용능력",
      "회화수준",
      "작문수준",
      "독해수준",
    ],
  },
};
