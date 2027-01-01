import { writtenAddressMatchesProfile } from "../../address/profile-address-check";
import type { SamsungSpec } from "./spec";

/** 영문 이름 칸은 영문자만 남기고 첫 글자만 대문자로 바꾼다. */
const englishName = {
  target: (value: string) => value.replace(/[^a-zA-Z]/g, "") || undefined,
  same: (shown: string, target: string) =>
    shown.toLowerCase() === target.toLowerCase(),
};

const phoneDigits = (value: string) =>
  value.replace(/\D/g, "").replace(/^82/, "0");

/** 사이트는 `-`가 있는 번호만 저장한다. 끊는 자리를 아는 국내 휴대폰 번호만 쓴다. */
function koreanMobile(value: string): string | undefined {
  const parts = /^(01[016789])(\d{3,4})(\d{4})$/.exec(phoneDigits(value));
  return parts?.slice(1).join("-");
}

const disability = "disability.disability.";
const veteran = "veteran.veteran.";

export const basicSpecs: readonly SamsungSpec[] = [
  {
    key: "familyName",
    selector: "#name2",
    kind: "text",
    label: "국문 성",
    binding: { profile: "personal.personal.koreanFamilyName" },
  },
  {
    key: "givenName",
    selector: "#name1",
    kind: "text",
    label: "국문 이름",
    binding: { profile: "personal.personal.koreanGivenName" },
  },
  {
    key: "englishFamilyName",
    selector: "#ename2",
    kind: "text",
    label: "영문 성",
    binding: { profile: "personal.personal.englishFamilyName" },
    ...englishName,
  },
  {
    key: "englishGivenName",
    selector: "#ename1",
    kind: "text",
    label: "영문 이름",
    binding: { profile: "personal.personal.englishGivenName" },
    ...englishName,
  },
  {
    key: "occupation",
    selector: "#rsctypecd",
    kind: "select",
    label: "현재 상태",
    binding: { recipe: "CURRENT_OCCUPATION_STATUS" },
  },
  {
    key: "disability",
    selector: "#disabilitycd",
    kind: "select",
    label: "장애 여부",
    binding: {
      profile: `${disability}disabilityType`,
      fallback: `${disability}disabilityStatus`,
    },
  },
  {
    key: "disabilityGrade",
    selector: "#disabilitygrdcd",
    kind: "select",
    label: "장애정도",
    binding: { profile: `${disability}disabilityGrade` },
  },
  {
    key: "veteran",
    selector: "#vetcd",
    kind: "select",
    label: "보훈구분",
    binding: {
      profile: `${veteran}veteranType`,
      fallback: `${veteran}veteranStatus`,
    },
  },
  {
    key: "veteranNumber",
    selector: "#vetno",
    kind: "text",
    label: "보훈번호",
    binding: { profile: `${veteran}veteranNumber` },
    // 사이트는 숫자와 `-`만 저장한다.
    target: (value) => (/^[\d-]+$/.test(value) ? value : undefined),
  },
  {
    key: "postalCode",
    selector: "#zipcd1",
    kind: "locked",
    label: "우편번호",
    binding: { profile: "contact.contact.postalCode" },
    second: true,
  },
  {
    key: "address",
    selector: "#addr1",
    kind: "address",
    label: "주소",
    binding: { profile: "contact.contact.addressLine1" },
    same: (shown, target) =>
      writtenAddressMatchesProfile(
        { address: shown, postalCode: "" },
        { address: target, postalCode: "" },
      ),
  },
  {
    key: "addressDetail",
    selector: "#addr2",
    kind: "text",
    label: "나머지 주소",
    binding: { profile: "contact.contact.addressLine2" },
    second: true,
  },
  {
    key: "phoneCountry",
    selector: "#mptelcountry",
    kind: "select",
    label: "휴대폰 국가번호",
    binding: { profile: "contact.contact.phoneNumber" },
    target: (value) => koreanMobile(value) && "대한민국 +82",
  },
  {
    key: "phone",
    selector: "#mptel",
    kind: "text",
    label: "휴대폰 번호",
    binding: { profile: "contact.contact.phoneNumber" },
    target: koreanMobile,
    same: (shown, target) => phoneDigits(shown) === phoneDigits(target),
  },
];
