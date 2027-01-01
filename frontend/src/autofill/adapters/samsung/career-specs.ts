import type { SamsungSpec } from "./spec";

const military = "military.military.";

/** 경력사항의 병역. 병역사항을 골라야 나머지 칸이 나타난다. */
export const careerSpecs: readonly SamsungSpec[] = [
  {
    key: "militaryStatus",
    selector: "#militaryDropdown",
    kind: "select",
    label: "병역사항",
    binding: { profile: `${military}militaryStatus` },
  },
  // 복무중인 사람은 전역구분이 없고, 화면의 병역구분에는 군복무중이 있다.
  {
    key: "dischargeType",
    selector: "#etscdDeropdown",
    kind: "select",
    label: "병역구분",
    binding: {
      profile: `${military}dischargeType`,
      fallback: `${military}militaryStatus`,
    },
  },
  {
    key: "militaryBranch",
    selector: "#milcdDropdown",
    kind: "select",
    label: "군별구분",
    binding: { profile: `${military}militaryBranch` },
  },
  {
    key: "militaryRank",
    selector: "#rankcdDropdown",
    kind: "select",
    label: "제대계급",
    binding: { profile: `${military}militaryRank` },
  },
  {
    key: "serviceStart",
    selector: "#milstartdt",
    kind: "text",
    label: "병역 시작일",
    binding: { profile: `${military}serviceStartDate` },
  },
  {
    key: "serviceEnd",
    selector: "#milenddt",
    kind: "text",
    label: "병역 종료일",
    binding: { profile: `${military}serviceEndDate` },
  },
  {
    key: "exemptionReason",
    selector: "#milreason",
    kind: "text",
    label: "면제사유",
    binding: { profile: `${military}exemptionReason` },
  },
];
