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
