// 삼성 경력 지원서의 정답표
import { ABSENT, NO_OPTION, REGIONS, leave, none, same } from "./decision.mjs";
import * as A from "./hplace-answers.mjs";

const SERVED = "복무완료(병역필)/복무중(완료예정)";
const status = {
  ...same("졸업", "수료", "중퇴"),
  졸업예정: "졸업 예정",
  재학중: none(NO_OPTION),
  휴학: none(NO_OPTION),
};
const country = {
  ...Object.fromEntries(
    REGIONS.map((region) => [region, `대한민국(${region})`]),
  ),
  // 사이트는 두 지역을 묶었다.
  광주: "대한민국(전남광주)",
  전남: "대한민국(전남광주)",
  해외: none("어느 나라인지 모름"),
};

export const samsung = {
  title: "삼성",
  companies: ["samsung-electronics"],
  fields: {
    "personal.personal.gender": ABSENT,
    "education.highSchool.academicProcess": {
      site: "고등학교 졸업구분",
      answers: {
        고등학교: leave("재학 상태로 졸업구분을 고름"),
        "대입 검정고시": "검정고시",
      },
    },
    "education.highSchool.attendanceType": ABSENT,
    "education.highSchool.completionStatus": {
      site: "고등학교 졸업구분",
      answers: status,
    },
    // 학교 이름 뒤의 지역으로 가린다. 고르는 칸은 없다.
    "education.highSchool.schoolRegion": ABSENT,
    "education.university.schoolType": {
      site: "학력 학력",
      answers: { 전문대학: "전문학사", 대학교: "학사" },
    },
    "education.university.degreeLevel": {
      site: "학력 학력",
      answers: same("전문학사", "학사"),
    },
    "education.university.attendanceType": ABSENT,
    "education.university.completionStatus": {
      site: "학력 졸업구분",
      answers: status,
    },
    "education.university.schoolRegion": {
      site: "학력 학교소재국가",
      answers: country,
    },
    "education.university.gpaScale": ABSENT,
    "education.university.majorField": ABSENT,
    "education.university.transferStatus": ABSENT,
    "education.university.doubleMajorStatus": {
      site: "학력 학위구분",
      answers: A.secondMajor("복수전공"),
    },
    "education.university.minorStatus": {
      site: "학력 학위구분",
      answers: A.secondMajor("부전공"),
    },
    "education.university.additionalMajorField": ABSENT,
    "education.university.minorField": ABSENT,
    "education.graduateSchool.degreeLevel": {
      site: "학력 학력",
      answers: {
        ...same("석사", "박사"),
        석박사통합: none("석사인지 박사인지 정할 수 없음"),
      },
    },
    "education.graduateSchool.combinedDegreeStatus": ABSENT,
    "education.graduateSchool.attendanceType": ABSENT,
    "education.graduateSchool.schoolRegion": {
      site: "학력 학교소재국가",
      answers: country,
    },
    "education.graduateSchool.majorField": ABSENT,
    "education.graduateSchool.doubleMajorStatus": {
      site: "학력 학위구분",
      answers: A.secondMajor("복수전공"),
    },
    "education.graduateSchool.minorStatus": {
      site: "학력 학위구분",
      answers: A.secondMajor("부전공"),
    },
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
    "careers.career.employmentType": ABSENT,
    "careers.career.employmentStatus": {
      site: "경력 현재 근무여부",
      answers: { 재직중: "예", 퇴직: "아니요" },
    },
    "publications.publicationPatent.type": ABSENT,
    "military.military.militaryStatus": {
      site: "병역사항",
      answers: {
        군필: SERVED,
        복무중: SERVED,
        ...same("미필", "면제", "비대상"),
      },
    },
    "military.military.militaryType": ABSENT,
    "military.military.militaryBranch": {
      site: "군별구분",
      answers: {
        ...same("육군", "해군", "공군", "의무소방"),
        해병대: "해병",
        전투경찰: "전경",
        의무경찰: "의경",
        해양경찰: none(NO_OPTION),
      },
    },
    "military.military.militaryRank": {
      site: "제대계급",
      answers: A.militaryRank,
    },
    "military.military.dischargeType": {
      site: "병역구분",
      answers: A.dischargeType,
    },
    "veteran.veteran.veteranStatus": {
      site: "보훈구분",
      answers: {
        비대상: "해당없음",
        대상: none("보훈 종류로 나뉘어 있어 어느 것인지 모름"),
      },
    },
    "veteran.veteran.veteranRelation": ABSENT,
    "disability.disability.disabilityStatus": {
      site: "장애 여부",
      answers: {
        비대상: "해당없음",
        대상: none("장애 유형으로 나뉘어 있어 어느 것인지 모름"),
      },
    },
    "disability.disability.disabilityType": {
      site: "장애 여부",
      answers: {
        ...same(
          "간장애",
          "뇌병변장애",
          "뇌전증장애",
          "시각장애",
          "신장장애",
          "심장장애",
          "안면장애",
          "언어장애",
          "자폐성장애",
          "정신장애",
          "지적장애",
          "지체장애",
          "청각장애",
          "호흡기장애",
        ),
        "장루·요루장애": "장루/요루장애",
      },
    },
    "disability.disability.disabilityGrade": {
      site: "장애정도",
      answers: { 중증: "심한 장애", 경증: "심하지 않은 장애" },
    },
  },
  known: {
    "#666": [
      "education.highSchool.academicProcess 대입 검정고시",
      "disability.disability.disabilityType 장루·요루장애",
    ],
  },
  others: {
    "재직 경력과 재학 여부로 정하는 칸": ["현재 상태"],
    "전공 이름으로 정하는 칸": ["학력 전공계열"],
    "프로필에 항목이 없음": ["어학 응시장소", "활동구분"],
    "목록에 없는 학교를 적을 때만 고르는 칸": ["기타 학교 소재지"],
  },
};
