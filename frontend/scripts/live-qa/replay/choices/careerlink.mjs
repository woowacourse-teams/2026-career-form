// 커리어링크의 정답표
import {
  ABSENT,
  NO_OPTION,
  REGIONS,
  TYPED,
  each,
  leave,
  none,
  same,
} from "./decision.mjs";
import { gender, militaryRank } from "./hplace-answers.mjs";

const status = {
  ...same("재학중", "졸업예정", "졸업", "중퇴", "수료"),
  휴학: "휴학중",
};
/** 한주는 졸업과 졸업예정만 켜 두었다. */
const statusExcept = {
  hanjucorp: each(["재학중", "중퇴", "수료", "휴학"], none("회사가 꺼 둠")),
};
const dayOrNight = same("주간", "야간");
const region = same(...REGIONS, "해외");
const majorField = {
  ...same(
    "인문계열",
    "사회계열",
    "교육계열",
    "공학계열",
    "자연과학계열",
    "예체능계열",
    "기타",
  ),
  의약학계열: "의학계열",
  "농수해양/생명자원계열": none("뜻이 같은 선택지 없음"),
};

export const careerlink = {
  title: "커리어링크",
  companies: ["hanjucorp", "semes", "kbam", "samsungmedison"],
  fields: {
    "personal.personal.gender": { site: "PSN_INFO.SEX_GBCD", answers: gender },
    "education.highSchool.academicProcess": {
      site: "HISC_INFO.GED_YN",
      answers: {
        "대입 검정고시": "검정고시",
        고등학교: leave("체크하지 않음"),
      },
    },
    "education.highSchool.attendanceType": ABSENT,
    "education.highSchool.completionStatus": {
      site: "HISC_INFO.GRDT_GBCD",
      answers: status,
      except: statusExcept,
    },
    "education.highSchool.schoolRegion": {
      site: "HISC_INFO.SIDO_GBCD",
      answers: region,
    },
    "education.university.schoolType": ABSENT,
    "education.university.degreeLevel": ABSENT,
    "education.university.attendanceType": {
      site: "UNIV_INFO.DNN_GBCD",
      also: ["COLLEGE_INFO.DNN_GBCD"],
      answers: dayOrNight,
    },
    "education.university.completionStatus": {
      site: "UNIV_INFO.GRDT_GBCD",
      also: ["COLLEGE_INFO.GRDT_GBCD"],
      answers: status,
      except: statusExcept,
    },
    "education.university.schoolRegion": {
      site: "UNIV_INFO.SIDO_GBCD",
      also: ["COLLEGE_INFO.SIDO_GBCD"],
      answers: region,
    },
    "education.university.gpaScale": {
      site: "UNIV_INFO.BSIC_GRD_SCRG_GBCD",
      also: ["COLLEGE_INFO.BSIC_GRD_SCRG_GBCD"],
      answers: { "4.00": "4.0", "4.30": "4.3", "4.50": "4.5", "100.00": "100" },
    },
    "education.university.majorField": {
      site: "UNIV_INFO.UNIV_LINE_GBCD",
      also: ["COLLEGE_INFO.UNIV_LINE_GBCD"],
      answers: majorField,
    },
    "education.university.transferStatus": {
      site: "UNIV_INFO.TSF_GBCD",
      also: ["COLLEGE_INFO.TSF_GBCD"],
      answers: { 비해당: "신규입학", 해당: "편입" },
    },
    // 한 칸에서 함께 고른다. 다른 쪽이 없을 때의 정답이고, 둘 다 있으면 고르지 않는다.
    "education.university.doubleMajorStatus": {
      site: "UNIV_INFO.SUB_DMJ_GBCD",
      also: ["COLLEGE_INFO.SUB_DMJ_GBCD"],
      answers: { 있음: "복수전공", 없음: "해당없음" },
    },
    "education.university.minorStatus": {
      site: "UNIV_INFO.SUB_DMJ_GBCD",
      also: ["COLLEGE_INFO.SUB_DMJ_GBCD"],
      answers: { 있음: "부전공", 없음: "해당없음" },
    },
    "education.university.additionalMajorField": ABSENT,
    "education.university.minorField": ABSENT,
    "education.graduateSchool.degreeLevel": {
      site: "GRDSCL_INFO.GRDSCL_GBCD",
      answers: same("석사", "박사", "석박사통합"),
    },
    "education.graduateSchool.combinedDegreeStatus": ABSENT,
    "education.graduateSchool.attendanceType": {
      site: "GRDSCL_INFO.DNN_GBCD",
      answers: dayOrNight,
    },
    "education.graduateSchool.schoolRegion": {
      site: "GRDSCL_INFO.SIDO_GBCD",
      answers: region,
    },
    "education.graduateSchool.majorField": {
      site: "GRDSCL_INFO.UNIV_LINE_GBCD",
      answers: majorField,
    },
    "education.graduateSchool.doubleMajorStatus": ABSENT,
    "education.graduateSchool.minorStatus": ABSENT,
    "education.graduateSchool.additionalMajorField": ABSENT,
    "education.graduateSchool.minorField": ABSENT,
    "education.education.latestEducationType": ABSENT,
    "careers.career.employmentType": {
      site: "CARR_INFO.HIRE_FORM_GBCD",
      answers: {
        정규: "정규직",
        계약: "계약직",
        인턴: "인턴직",
        파견: "파견직",
        기타: "기타",
        ...each(
          ["프리랜서", "아르바이트", "개인사업", "병역특례"],
          none(NO_OPTION),
        ),
      },
    },
    "careers.career.employmentStatus": {
      site: "CARR_INFO.HLOF_GBCD",
      answers: { 재직중: "재직 중", 퇴직: "퇴사" },
    },
    "publications.publicationPatent.type": ABSENT,
    "military.military.militaryStatus": {
      site: "PSN_INFO.MSRV[0]",
      answers: {
        ...same("군필", "미필", "면제"),
        비대상: "해당없음",
        복무중: none("전역 예정은 뜻이 다름"),
      },
      except: { hanjucorp: { 미필: none("회사가 꺼 둠") } },
    },
    "military.military.militaryType": ABSENT,
    "military.military.militaryBranch": {
      site: "PSN_INFO.MSRV[1]",
      answers: {
        ...same("육군", "해군", "공군", "의무소방"),
        해병대: "해병",
        전투경찰: "전경",
        해양경찰: "해경",
        의무경찰: "의경",
      },
    },
    "military.military.militaryRank": {
      site: "PSN_INFO.MSRV[2]",
      answers: militaryRank,
    },
    // 이름 있는 단추가 없다. 대상이면 묶음을 열고, 비대상이면 열지 않는다.
    "veteran.veteran.veteranStatus": {
      site: "ADD_PNT_INFO.VTRN_GBCD 묶음",
      answers: { 대상: "대상", 비대상: leave("묶음을 열지 않음") },
    },
    "veteran.veteran.veteranRelation": TYPED,
    "disability.disability.disabilityStatus": {
      site: "ADD_PNT_INFO.DSB_GBCD 묶음",
      answers: { 대상: "대상", 비대상: leave("묶음을 열지 않음") },
    },
    "disability.disability.disabilityGrade": {
      site: "ADD_PNT_INFO.DSB_GBCD[0]",
      answers: same("중증", "경증"),
    },
    "military.military.dischargeType": {
      site: "PSN_INFO.MSRV[4]",
      answers: {
        만기전역: "만기제대",
        의가사전역: "의가사제대",
        의병전역: "의병제대",
        불명예전역: "불명예제대",
        소집해제: "소집해제",
        상이전역: none(NO_OPTION),
      },
    },
    "disability.disability.disabilityType": {
      site: "ADD_PNT_INFO.DSB_GBCD[1]",
      answers: same(
        "지체장애",
        "뇌병변장애",
        "시각장애",
        "청각장애",
        "언어장애",
        "안면장애",
        "신장장애",
        "심장장애",
        "간장애",
        "호흡기장애",
        "장루·요루장애",
        "뇌전증장애",
        "지적장애",
        "자폐성장애",
        "정신장애",
        "췌장장애",
      ),
      except: {
        semes: { 췌장장애: none(NO_OPTION) },
        samsungmedison: { 췌장장애: none(NO_OPTION) },
      },
    },
  },
  // 아직 고치지 않은 제품 버그. 고쳐지면 검사가 그 줄을 지우라고 알린다.
  known: {
    "#637": [
      "education.university.majorField 의약학계열",
      "education.graduateSchool.majorField 의약학계열",
    ],
  },
  others: {
    "본인이 고르는 칸": ["APPLY_INFO.AFE_PATH_GBCD", "ADD_1_INFO.QITM"],
    "소재지와 함께 고르는 국내·국외": [
      "COLLEGE_INFO.FRGN_YN",
      "UNIV_INFO.FRGN_YN",
      "GRDSCL_INFO.FRGN_YN",
    ],
    "프로필에 항목이 없음": [
      "ADD_PNT_INFO.VTRN_GBCD",
      "EDU_INFO.EDU_GBCD",
      "EXPC_INFO.EXPC_GBCD",
      "FILE_INFO.FILE_GBCD",
      "VTWRK_INFO.VT_ISTN_GBCD",
      "CARR_INFO.BIZTP_GBCD",
      "CARR_INFO.CARR_ADD",
      "LCNS_INFO.PASS_GBCD",
      "PSN_INFO.EMGY_HP_NO",
    ],
    "프로필에서는 직접 쓰거나 검색하는 칸": [
      "PSN_INFO.EMAIL_GBCD",
      "PSN_INFO.MSRV[3]",
      "GRDSCL_INFO.GRDT_GBCD",
      "GRDSCL_INFO.BSIC_GRD_SCRG_GBCD",
      "COLLEGE_INFO.SCHL_BRN_GBCD",
      "UNIV_INFO.SCHL_BRN_GBCD",
      "GRDSCL_INFO.SCHL_BRN_GBCD",
      "LANG_EXAM_INFO.LANG_GBCD",
      "LANG_USE_INFO.LANG_USE_GBCD",
    ],
  },
};
