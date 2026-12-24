// 에이치닷 새 방식의 정답표
import { ABSENT, NO_OPTION, leave, none, same } from "./decision.mjs";
import * as A from "./hplace-answers.mjs";

const major = (group) => `${group} > 전공 > 전공계열`;
const kind = (group) => `${group} > 전공 > 전공구분`;

export const hplaceV1 = {
  title: "에이치닷 새 방식",
  companies: ["wonik-qnc", "hyundai-glovis"],
  fields: {
    "personal.personal.gender": { site: "기본정보 > 성별", answers: A.gender },
    "education.highSchool.academicProcess": {
      site: "고등학교 > 졸업구분",
      answers: {
        고등학교: leave("재학 상태로 졸업구분을 고름"),
        "대입 검정고시": none(NO_OPTION),
      },
    },
    "education.highSchool.attendanceType": {
      site: "고등학교 > 학교정보 > 주간/야간",
      answers: A.dayOrNight,
    },
    "education.highSchool.completionStatus": {
      site: "고등학교 > 졸업구분",
      answers: { ...A.schoolStatus, 수료: none(NO_OPTION) },
    },
    "education.highSchool.schoolRegion": {
      site: "고등학교 > 학교정보 > 소재지",
      answers: A.region,
    },
    "education.university.schoolType": ABSENT,
    "education.university.degreeLevel": {
      site: "대학교 > 학위구분",
      answers: same("전문학사", "학사"),
    },
    "education.university.attendanceType": {
      site: "대학교 > 전공 > 주간야간",
      answers: A.dayOrNight,
    },
    "education.university.completionStatus": {
      site: "대학교 > 졸업구분",
      answers: { ...A.schoolStatus, 수료: "수료" },
    },
    "education.university.schoolRegion": {
      site: "대학교 > 학교정보 > 소재지",
      answers: A.region,
    },
    "education.university.gpaScale": {
      site: "대학교 > 학업성적 > 만점기준",
      answers: A.gpaScale,
    },
    "education.university.majorField": {
      site: major("대학교"),
      answers: A.majorField,
    },
    "education.university.transferStatus": {
      site: "대학교 > 입학구분",
      answers: A.transfer,
    },
    "education.university.doubleMajorStatus": {
      site: kind("대학교"),
      answers: A.secondMajor("복수전공"),
    },
    "education.university.minorStatus": {
      site: kind("대학교"),
      answers: A.secondMajor("부전공"),
    },
    "education.university.additionalMajorField": {
      site: major("대학교"),
      answers: A.majorField,
    },
    "education.university.minorField": {
      site: major("대학교"),
      answers: A.majorField,
    },
    "education.graduateSchool.degreeLevel": {
      site: "대학원 > 학위구분",
      answers: A.graduateDegree,
    },
    "education.graduateSchool.combinedDegreeStatus": ABSENT,
    "education.graduateSchool.attendanceType": {
      site: "대학원 > 전공 > 주간야간",
      answers: A.dayOrNight,
    },
    "education.graduateSchool.schoolRegion": {
      site: "대학원 > 학교정보 > 소재지",
      answers: A.region,
    },
    "education.graduateSchool.majorField": {
      site: major("대학원"),
      answers: A.majorField,
    },
    "education.graduateSchool.doubleMajorStatus": {
      site: kind("대학원"),
      answers: A.secondMajor("복수전공"),
    },
    "education.graduateSchool.minorStatus": {
      site: kind("대학원"),
      answers: A.secondMajor("부전공"),
    },
    "education.graduateSchool.additionalMajorField": {
      site: major("대학원"),
      answers: A.majorField,
    },
    "education.graduateSchool.minorField": {
      site: major("대학원"),
      answers: A.majorField,
    },
    "education.education.latestEducationType": ABSENT,
    "careers.career.employmentType": {
      site: "직장경력 > 고용형태",
      answers: A.employmentType,
    },
    "careers.career.employmentStatus": {
      site: "직장경력 > 근무기간 > 재직상태",
      answers: A.employmentStatus,
    },
    "publications.publicationPatent.type": ABSENT,
    "military.military.militaryStatus": {
      site: "병역사항 > 병역 > 병역구분",
      answers: A.militaryStatus,
    },
    "military.military.militaryType": ABSENT,
    "military.military.militaryBranch": ABSENT,
    "military.military.militaryRank": {
      site: "병역사항 > 병역 > 계급",
      answers: A.militaryRank,
    },
    "veteran.veteran.veteranStatus": {
      site: "취업우대 > 보훈여부 > 보훈대상",
      answers: A.eligibility,
    },
    "veteran.veteran.veteranRelation": {
      site: "취업우대 > 보훈여부 > 보훈관계",
      answers: {
        ...same("배우자", "부", "모", "조부", "조모"),
        아들: "자녀",
        딸: "자녀",
        본인: none(NO_OPTION),
        기타: none(NO_OPTION),
        "형제·자매": none("형제, 자매, 남매로 나뉘어 어느 것인지 모름"),
      },
    },
    "disability.disability.disabilityStatus": {
      site: "취업우대 > 장애여부 > 장애구분",
      answers: A.eligibility,
    },
    "disability.disability.disabilityGrade": {
      site: "취업우대 > 장애여부 > 장애인 등록번호 > 장애정도",
      answers: A.disabilityGrade,
    },
    "military.military.dischargeType": {
      site: "병역사항 > 병역 > 제대구분",
      answers: A.dischargeType,
    },
    "disability.disability.disabilityType": {
      site: "취업우대 > 장애여부 > 장애인 등록번호 > 장애내용",
      answers: { ...A.disabilityType, 췌장장애: none(NO_OPTION) },
    },
  },
  // 아직 고치지 않은 제품 버그. 고쳐지면 검사가 그 줄을 지우라고 알린다.
  known: {
    "#628": ["education.university.doubleMajorStatus"],
    "#632": ["education.highSchool.academicProcess 대입 검정고시"],
    "#633": [
      "disability.disability.disabilityType 뇌전증장애",
      "disability.disability.disabilityType 장루·요루장애",
      "disability.disability.disabilityType 지적장애",
      "disability.disability.disabilityType 자폐성장애",
    ],
    "#634": [
      "education.university.attendanceType",
      "education.university.majorField",
      "education.university.additionalMajorField",
      "education.university.minorStatus",
      "education.university.minorField",
      "education.graduateSchool.attendanceType",
      "education.graduateSchool.majorField",
      "education.graduateSchool.additionalMajorField",
      "education.graduateSchool.minorStatus",
      "education.graduateSchool.minorField",
      "education.graduateSchool.doubleMajorStatus",
    ],
  },
  others: {
    "프로필에 항목이 없음": [
      "기본정보 > 긴급연락처 > 관계",
      "지원정보 > 지원경로",
      "취업우대 > 보훈여부 > 보훈비율",
      "기타정보 > URL > URL 타입",
      "고등학교 > 학교정보 > 계열",
      "프로젝트 > 기여도 > 기여도 단위",
      "컴퓨터 활용능력 > 컴퓨터활용능력 > 활용구분",
      "컴퓨터 활용능력 > 컴퓨터활용능력 > 활용수준",
      "컴퓨터 활용능력 > 컴퓨터활용능력 > 사용기간",
      "학내외활동 > 활동구분",
      "해외경험 > 해외경험 목적",
      "해외경험 > 국가선택",
      "봉사활동 > 봉사구분",
      "봉사활동 > 봉사지역",
      "대학교 > 전공 > 평점 > 만점기준",
      "대학원 > 전공 > 평점 > 만점기준",
    ],
    "프로필에서는 직접 쓰거나 검색하는 칸": [
      "기타정보 > 국적",
      "대학교 > 학교정보 > 본교분교",
      "대학원 > 학교정보 > 본교분교",
      "대학원 > 졸업구분",
      "대학원 > 입학구분",
      "대학원 > 학업성적 > 만점기준",
      "어학 능력 > 외국어활용능력 > 활용언어",
      "어학 능력 > 외국어활용능력 > 회화수준",
      "어학 능력 > 외국어활용능력 > 작문수준",
      "어학 능력 > 외국어활용능력 > 독해수준",
    ],
  },
};
