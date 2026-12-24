// 커리어링크 시나리오. 공용 가짜 프로필을 바탕으로 하고, 정답은 사람이 적은 값이다.
import { BLANK } from "../grade.mjs";
import { fullProfile, withValues } from "./profile.mjs";

const base = fullProfile();
const [highSchool, college, university, graduate] = base.education;
const [opic] = base.languages;
const [career] = base.careers;

// 주소 찾기 창은 저장하지 않았다. 우편번호와 주소를 비워 찾기 창을 열지 않는다.
const profile = (parts) => ({
  ...base,
  contact: { ...base.contact, postalCode: "", addressLine1: "" },
  ...parts,
});
// 이름, 휴대폰 번호, 이메일은 사이트가 로그인 계정으로 채우고 잠근다. 저장본에는 계정이 없어
// 비어 있고, 확장은 쓰지 않고 빈 필수 칸으로 알린다. 주소는 저장하지 않은 찾기 창으로만 넣는다.
const always = {
  이름: BLANK.notReplayed,
  "휴대폰 번호": BLANK.notReplayed,
  이메일: BLANK.notReplayed,
  우편번호: BLANK.notReplayed,
  주소: BLANK.notReplayed,
  "지원 직무": BLANK.applicant,
};
const notGiven = (...names) =>
  Object.fromEntries(names.map((name) => [name, BLANK.notGiven]));
// 장애와 보훈 대상이 아니면 묶음을 열지 않아 제목만 보인다.
const notEligible = notGiven("장애 여부", "보훈 대상 여부");
const person = {
  // 성 다음에 이름을 쓰고, 사이트가 대문자로 바꾼다.
  "영문 이름": "KIM GASANG",
  생년월일: "1996.03.15",
  성별: "남",
  상세주소: "101호",
};
const unfilled = ["지원 직무", "사진", "이름", "휴대폰 번호", "이메일"];
const noAddress = ["우편번호", "기본주소"];
const pendingOf = (...labels) =>
  Object.fromEntries([["length", labels.length], ...labels.entries()]);

const served = {
  병역: "군필",
  군별: "육군",
  계급: "병장",
  // 사이트의 병과 목록에는 '병'을 뗀 이름이 있다.
  병과: "통신",
  입대날짜: "2018/03/05",
  전역날짜: "2019/10/04",
  전역사유: "만기제대",
  면제사유: "",
};
const seoulHighSchool = {
  이름: "서울고등학교",
  기간: "2012.03.02~2015.02.10",
  상태: "졸업",
  학교소재지: "서울",
};
const dongyang = {
  이름: "동양미래대학교",
  기간: "2015.03.02~2017.02.20",
  상태: "졸업",
  주전공: "컴퓨터소프트웨어공학과",
  "부전공 구분": "해당없음",
  학점: "3.90/4.5",
  "주/야간": "주간",
  학교소재지: "서울",
};
const informationRow = {
  이름: "정보처리기사",
  발행처: "한국산업인력공단",
  취득일자: "2020.08.28",
  자격증번호: "FAKE-0001",
};
const testTrading = {
  이름: "테스트상사",
  기간: "2023.03.02~2024.02.29",
  // 사이트가 기간에서 계산한다.
  상태: "11개월",
  근무부서: "개발팀",
  고용형태: "정규직",
  "직책(직급)": "사원",
  담당업무: "가상 업무 1",
  "재직 여부": "퇴사",
  "퇴직 사유": "이직",
};

export const hanjucorp = {
  "모든 항목": {
    profile: profile(),
    blank: {
      ...always,
      ...notEligible,
      사진: BLANK.file,
      "전문대학.부전공/복수전공": BLANK.notGiven,
    },
    expected: {
      ...person,
      "한문 이름": "金假想",
      ...served,
      // 남성 군필이면 병역 확인을 누른다.
      "병역 확인": true,
      // 장애와 보훈 대상이 아니면 묶음을 열지 않는다.
      "장애 정도": null,
      "보훈 구분": null,
      고등학교: { length: 1, 0: seoulHighSchool },
      전문대학: { length: 1, 0: dongyang },
      대학교: {
        length: 1,
        0: {
          이름: "한양대학교",
          기간: "2017.03.02~2021.02.26",
          상태: "졸업, 편입",
          주전공: "경영학부",
          "부전공 구분": "복수전공",
          "부전공/복수전공": "경제금융학부",
          학점: "3.70/4.5",
          "주/야간": "주간",
          학교소재지: "서울",
        },
      },
      대학원: {
        length: 1,
        0: {
          이름: "건국대학교 건축전문대학원",
          기간: "2021.03.02~2023.02.24",
          상태: "졸업",
          "대학원 구분": "석사",
          주전공: "건축설계학과",
          학점: "4.20/4.5",
          "주/야간": "주간",
          학교소재지: "서울",
        },
      },
      어학능력: {
        length: 2,
        0: {
          이름: "OPIc",
          언어구분: "영어",
          등급: "Intermediate High",
          // 등급만 있는 시험이다.
          점수: "",
          취득일자: "2025.05.11",
        },
        // 주관사 조회 안내가 뜨는 시험은 마지막에 열고 창을 사용자에게 넘긴다. 창이 열린 동안
        // 화면은 빈 줄을 하나 보여 준다.
        1: {
          이름: "TOEIC",
          언어구분: "영어",
          점수: "",
          등급: "",
          취득일자: "",
        },
      },
      "필수 자격사항": { length: 1, 0: informationRow },
      // 필수 자격사항에 넣은 자격은 다시 넣지 않는다. 사이트는 취득일이 늦은 것부터 보여 준다.
      "추가 자격사항": {
        length: 3,
        0: {
          이름: "빅데이터분석기사",
          발행처: "한국데이터산업진흥원",
          취득일자: "2022.07.15",
          자격증번호: "FAKE-0003",
        },
        // 사이트는 괄호 안팎을 바꿔 적는다.
        1: {
          이름: "SQL개발자(SQLD자격)",
          발행처: "한국데이터산업진흥원",
          취득일자: "2021.06.25",
          자격증번호: "FAKE-0002",
        },
        2: {
          이름: "네트워크관리사2급",
          발행처: "한국정보통신자격협회",
          취득일자: "2019.11.20",
          자격증번호: "FAKE-0004",
        },
      },
      // 사이트는 늦게 시작한 경력부터 보여 준다.
      경력사항: {
        length: 2,
        0: {
          이름: "샘플테크",
          기간: "2024.04.01~2025.10.31",
          상태: "1년 7개월",
          근무부서: "운영팀",
          고용형태: "계약직",
          "직책(직급)": "대리",
          담당업무: "가상 업무 2",
          "재직 여부": "퇴사",
          "퇴직 사유": "계약 만료",
        },
        1: testTrading,
      },
      // 어학 입력 창과 주관사 안내 창
      openDialogs: 2,
      pending: pendingOf(
        "어학능력: 안내 창을 확인한 뒤 저장해 주세요.",
        ...unfilled,
        ...noAddress,
      ),
    },
  },
  "고를 수 없는 값": {
    profile: profile({
      education: [
        withValues(highSchool, { schoolName: "서울" }),
        college,
        withValues(university, { schoolName: "서울" }),
        withValues(graduate, { schoolName: "건국대학교" }),
      ],
      languages: [],
      certifications: [],
      careers: [career],
      military: {
        ...base.military,
        militaryBranch: "의무소방",
        militarySpecialty: "가상병과",
        dischargeType: "가상전역",
      },
    }),
    blank: {
      ...always,
      ...notEligible,
      ...notGiven("어학능력", "필수 자격사항", "추가 자격사항"),
      사진: BLANK.file,
      "전문대학.부전공/복수전공": BLANK.notGiven,
    },
    expected: {
      ...person,
      "한문 이름": "金假想",
      ...served,
      "병역 확인": true,
      군별: "의무소방",
      // 목록에 없는 병과는 화면의 직접입력으로 넣는다.
      병과: "가상병과",
      // 직접입력이 없는 전역사유는 비우고 알리며, 다른 병역 칸은 채운다.
      전역사유: "",
      계급: "병장",
      // 이름이 일부만 같은 학교는 고르지 않는다. 세 번 실패해도 사이의 전문대학과 맨 뒤의 경력은
      // 채운다. 학교를 고르지 못한 창은 마지막에 하나씩 다시 열어 아는 칸을 채워 두고, 사용자를
      // 기다린다.
      고등학교: { length: 1, 0: { ...seoulHighSchool, 이름: "" } },
      전문대학: { length: 1, 0: dongyang },
      대학교: { length: 0 },
      대학원: { length: 0 },
      경력사항: { length: 1, 0: testTrading },
      openDialogs: 1,
      pending: pendingOf(
        "고등학교: 열린 창에서 빈 필수 칸을 채워 저장해 주세요.",
        "대학교: 빈 필수 칸이 있어 마지막에 열어요.",
        "대학원: 빈 필수 칸이 있어 마지막에 열어요.",
        // pending은 패널의 항목 이름이다. 패널은 넣으려다 못 넣은 칸을 사이트와 관계없이 프로필
        // 항목 이름으로 적고, 손대지 않은 빈 필수 칸보다 먼저 보인다(양식의 라벨은 전역사유).
        "전역구분",
        ...unfilled,
        ...noAddress,
      ),
    },
  },
  "면제와 장애·보훈 대상": {
    profile: profile({
      personal: { ...base.personal, gender: "여성" },
      military: { militaryStatus: "면제", exemptionReason: "가상 면제 사유" },
      disability: {
        disabilityStatus: "disability-status:eligible",
        disabilityGrade: "disability-grade:mild",
        disabilityType: "지체장애",
        disabilityRegistrationNumber: "가상-1",
      },
      veteran: {
        veteranStatus: "veteran-status:eligible",
        veteranRelation: "veteran-relation:son",
        veteranNumber: "가상-2",
      },
      education: [],
      languages: [],
      certifications: [],
      careers: [],
    }),
    blank: {
      ...always,
      ...notGiven(
        "고등학교",
        "전문대학",
        "대학교",
        "대학원",
        "어학능력",
        "필수 자격사항",
        "추가 자격사항",
        "경력사항",
      ),
      사진: BLANK.file,
      "장애 여부 파일 첨부": BLANK.file,
      "보훈 대상 여부 파일 첨부": BLANK.file,
    },
    expected: {
      ...person,
      "한문 이름": "金假想",
      성별: "여",
      병역: "면제",
      면제사유: "가상 면제 사유",
      // 여성이거나 면제면 병역 확인을 누른다.
      "병역 확인": true,
      "장애 정도": "경증",
      "장애 종류": "지체장애",
      "장애 등록번호": "가상-1",
      "보훈 관계": "아들",
      "보훈 번호": "가상-2",
      // 보훈 비율은 프로필에 없어 사용자가 고른다.
      "보훈 구분": "",
      openDialogs: 0,
      pending: pendingOf(...unfilled, ...noAddress, "보훈 대상 여부 구분"),
    },
  },
  "사용자가 먼저 적은 값과 이미 있는 줄": {
    async before(page) {
      await page.locator('input[name="APLT_ENM"]').fill("LEE GASANG");
      await page.locator('input[name="adr_ptc"]').fill("가상동 1호");
      await page.locator("#center-SEX_GBCD button", { hasText: "여" }).click();
      // 지원자가 입력 창으로 자격 한 줄을 저장해 두었다. 저장은 가짜 응답만 받는다.
      await page
        .locator('#center-LCNS_INFO [class*="CardHeader-root"] button')
        .click();
      const dialog = page.getByRole("dialog");
      await dialog.getByRole("combobox").fill("정보보안기사");
      await page.getByRole("option", { name: /^정보보안기사/ }).click();
      await dialog.getByPlaceholder("YYYY/MM/DD").fill("2023/06/30");
      await dialog.getByRole("button", { name: "저장하기" }).click();
      await dialog.waitFor({ state: "detached" });
    },
    profile: profile({
      education: [],
      languages: [],
      careers: [],
    }),
    blank: {
      ...always,
      ...notEligible,
      ...notGiven(
        "고등학교",
        "전문대학",
        "대학교",
        "대학원",
        "어학능력",
        "경력사항",
      ),
      사진: BLANK.file,
    },
    expected: {
      ...person,
      ...served,
      "병역 확인": true,
      // 지원자가 먼저 적거나 고른 값은 바꾸지 않는다.
      "영문 이름": "LEE GASANG",
      상세주소: "가상동 1호",
      성별: "여",
      "한문 이름": "金假想",
      "필수 자격사항": { length: 1, 0: informationRow },
      // 확장이 만들지 않은 줄이 있는 구역에는 더하지 않는다.
      "추가 자격사항": {
        length: 1,
        0: {
          이름: "정보보안기사",
          발행처: "한국방송통신전파진흥원",
          취득일자: "2023.06.30",
          // 지원자가 비워 두었다.
          자격증번호: "",
        },
      },
      openDialogs: 0,
      pending: pendingOf(
        "추가 자격사항: 이미 줄이 있어 추가하지 않았어요.",
        // 지킨 값이 프로필과 다르면 확인하라고 알린다.
        "영문 이름",
        "성별",
        "상세주소",
        ...unfilled,
        ...noAddress,
      ),
    },
  },
};

// 학력, 경력, 자격은 한주에서 본다. 이 회사에만 국적, 긴급 연락처, 학내외활동, 어학 등록번호가 있다.
export const semes = {
  "인적사항, 어학, 자격, 활동": {
    profile: profile({
      education: [],
      languages: [opic],
      certifications: [],
      careers: [],
    }),
    blank: {
      ...always,
      ...notEligible,
      ...notGiven("전문대학", "대학교", "자격증"),
      "지원 경로": BLANK.notInProfile,
      교육이수사항: BLANK.notInProfile,
      "학내외활동.활동구분": BLANK.notInProfile,
    },
    expected: {
      ...person,
      국적: "대한민국",
      // 국내 번호라 국가번호는 +82다.
      "긴급 연락처 국가번호": "+82",
      "긴급 연락처": "01011112222",
      ...served,
      고등학교: { length: 0 },
      외국어시험: {
        length: 1,
        0: {
          이름: "OPIc",
          언어구분: "영어",
          등급: "Intermediate High",
          점수: "",
          등록번호: "FAKE-OPIC-01",
          취득시기: "2025.05.11",
        },
      },
      경력사항: { length: 0 },
      // 활동 구분은 프로필에 없다. 두 활동을 미뤄 두었다가 첫 활동을 다시 열어 아는 칸을
      // 채우고 사용자를 기다린다. 기관명이 있으면 기관명을 제목으로 쓴다.
      학내외활동: {
        length: 1,
        0: {
          이름: "가상기관 1",
          활동기간: "2022.03.02~2022.08.31",
          역할: "가상 역할 1",
          "상세 내용": "가상 프로젝트 1 가상 활동 내용 1",
        },
      },
      openDialogs: 1,
      pending: pendingOf(
        "학내외활동: 열린 창에서 빈 필수 칸을 채워 저장해 주세요.",
        "학내외활동: 빈 필수 칸이 있어 마지막에 열어요.",
        "지원 직무",
        "이름",
        "휴대폰 번호",
        "이메일",
      ),
    },
  },
};

// 연봉 칸은 이 회사에만 있고, 한문 이름은 취미 칸(HOB)의 라벨을 바꿔 받는다. 경력 창이 필수 칸
// 때문에 열린 채 남는 회사라 줄은 넣지 않는다.
export const kbam = {
  "연봉과 한문 이름": {
    profile: profile({
      education: [],
      languages: [],
      certifications: [],
      careers: [],
      compensation: {
        ...base.compensation,
        desiredSalary: "300-400",
        previousSalary: "3500만원",
      },
    }),
    blank: {
      ...always,
      ...notEligible,
      ...notGiven(
        "고등학교",
        "전문대학",
        "대학교",
        "대학원",
        "경력사항",
        "자격사항",
        "외국어시험",
      ),
      사진: BLANK.file,
      "신입/경력": BLANK.applicant,
      입사가능일자: BLANK.notInProfile,
      "이전 직장 징계내역 여부": BLANK.applicant,
    },
    expected: {
      ...person,
      ...served,
      "긴급 연락처 국가번호": "+82",
      "긴급 연락처": "01011112222",
      // 범위로 적은 연봉은 한 숫자로 정할 수 없어 비우고 알린다.
      "희망 연봉": "",
      // 만원 단위 칸이라 숫자만 쓴다.
      "직전 연봉": "3500",
      "이름(한문)": "金假想",
      openDialogs: 0,
      pending: pendingOf(
        // 넣으려다 못 넣은 칸이라 프로필 항목 이름이다(양식의 라벨은 희망 연봉).
        "희망연봉(만원)",
        "지원 직무",
        "신입/경력",
        "이름",
        "사진",
        "휴대폰 번호",
        "이메일",
        ...noAddress,
        "이전 직장 징계내역 여부",
      ),
    },
  },
};
