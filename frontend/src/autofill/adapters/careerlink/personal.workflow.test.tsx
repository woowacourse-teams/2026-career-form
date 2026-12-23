import { render, screen, within } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type { AddressSearch } from "../../address/types";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  careerlinkAnalysis,
  careerlinkProfile,
  mountPersonal,
} from "./careerlink.test-fixtures";

afterEach(resetHplacePage);

const value = (selector: string) =>
  document.querySelector<HTMLInputElement>(selector)!.value;
const toggles = (code: string) => [
  ...document.querySelectorAll<HTMLButtonElement>(`#center-${code} button`),
];
const pressed = (code: string) =>
  toggles(code)
    .filter((button) => button.getAttribute("aria-pressed") === "true")
    .map((button) => button.textContent);

async function run(
  profile: Profile,
  mode: "ADAPTER" | "GENERIC" = "ADAPTER",
  addressSearch?: AddressSearch,
) {
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
      addressSearch={addressSearch}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => ({
          snapshotId: request.snapshotId,
          mode,
          analysisStatus: "COMPLETE",
          preparationPlans: [],
        }),
        analyzeFields: async (request) => careerlinkAnalysis(request),
      }}
    />,
  );
}
const finished = () => screen.findByText("기입 결과");

it("writes the names, birth date, detail address, gender and military status", async () => {
  const page = mountPersonal();
  await run(careerlinkProfile());
  await finished();

  expect(value('[name="APLT_ENM"]')).toBe("Tester Synth");
  expect(value('[name="APLT_CNM"]')).toBe("假名");
  expect(value("#center-BYMD input")).toBe("1999.01.02");
  expect(value('[name="adr_ptc"]')).toBe("합성동 101호");
  expect(pressed("SEX_GBCD")).toEqual(["여"]);
  expect(pressed("MSRV")).toEqual(["해당없음"]);
  expect(value('[name="APLT_NM"]')).toBe("합성");
  expect(page.forbiddenClicks()).toBe(0);
});

it("counts an English name the page turned into capitals as written", async () => {
  mountPersonal(["englishName"]);
  const input = document.querySelector<HTMLInputElement>('[name="APLT_ENM"]')!;
  input.addEventListener("input", () => {
    input.value = input.value.toUpperCase();
  });
  await run(careerlinkProfile());
  await finished();

  expect(value('[name="APLT_ENM"]')).toBe("TESTER SYNTH");
  expect(screen.getByRole("tab", { name: "입력 완료 1개" })).toBeVisible();
});

const shown = (name: string) =>
  document
    .querySelector(`[name="${name}"]`)!
    .previousElementSibling!.textContent!.replace("\u200b", "");
const militaryDates = () =>
  [
    ...document.querySelectorAll<HTMLInputElement>(
      '#center-MSRV input[placeholder^="YYYY"]',
    ),
  ].map((input) => input.value);
const tab = (name: string) => screen.getByRole("tab", { name });
const pendingNames = () =>
  within(screen.getByRole("region", { name: "확인 필요한 항목" }))
    .getAllByTitle("필드로 이동")
    .map((name) => name.textContent!.replace("↗", ""));

function served(values: Record<string, string> = {}): Profile {
  const profile = careerlinkProfile();
  profile.military = {
    militaryStatus: "military-status:served",
    militaryBranch: "military-branch:marine-corps",
    militaryRank: "military-rank:byeongjang",
    militarySpecialty: "통신병",
    serviceStartDate: "2018-03-05",
    serviceEndDate: "2019-10-04",
    dischargeType: "만기전역",
    ...values,
  };
  return profile;
}

it("fills the military fields that appear after 군필", async () => {
  const page = mountPersonal(["militaryDetails"]);
  await run(served());
  await finished();

  expect(pressed("MSRV")).toEqual(["군필"]);
  expect(shown("amft_gbcd")).toBe("해병");
  expect(shown("mlh_gbcd")).toBe("병장");
  expect(value("#center-MSRV [role=combobox]")).toBe("통신");
  expect(militaryDates()).toEqual(["2018/03/05", "2019/10/04"]);
  expect(shown("dcms_rsn_gbcd")).toBe("만기제대");
  expect(value('[name="exmt_rsn"]')).toBe("");
  expect(tab("입력 완료 7개")).toBeVisible();
  expect(page.forbiddenClicks()).toBe(0);
});

it.each(["military-status:served", "군필", "만기전역"])(
  "fills the military fields when the stored status is %s",
  async (militaryStatus) => {
    mountPersonal(["militaryDetails"]);
    await run(served({ militaryStatus }));
    await finished();

    expect(pressed("MSRV")).toEqual(["군필"]);
    expect(shown("amft_gbcd")).toBe("해병");
    expect(shown("dcms_rsn_gbcd")).toBe("만기제대");
    expect(tab("입력 완료 7개")).toBeVisible();
  },
);

it("fills the military fields although another basic field failed", async () => {
  mountPersonal(["englishName", "militaryDetails"]);
  const profile = served();
  profile.personal.englishGivenName = "Synth".repeat(10);
  await run(profile);
  await finished();

  expect(value('[name="APLT_ENM"]')).toBe("");
  expect(shown("mlh_gbcd")).toBe("병장");
});

it("fills only the reason after 면제", async () => {
  mountPersonal(["militaryDetails"]);
  await run(
    served({ militaryStatus: "면제", exemptionReason: "합성 면제 사유" }),
  );
  await finished();

  expect(value('[name="exmt_rsn"]')).toBe("합성 면제 사유");
  expect(shown("amft_gbcd")).toBe("");
  expect(militaryDates()).toEqual(["", ""]);
});

it("leaves a select empty and in 확인 필요 when no option means the same", async () => {
  mountPersonal(["militaryDetails"]);
  await run(served({ militaryBranch: "의무소방" }));
  await finished();

  expect(shown("amft_gbcd")).toBe("");
  expect(shown("mlh_gbcd")).toBe("병장");
  expect(tab("확인 필요 1개")).toBeVisible();
});

it("fills nationality, emergency contact and salaries", async () => {
  mountPersonal([
    "nationality",
    "emergency",
    "desiredSalary",
    "previousSalary",
  ]);
  const profile = careerlinkProfile();
  profile.personal.nationality = "대한민국";
  Object.assign(profile.contact, {
    residenceCountry: "대한민국",
    emergencyPhoneNumber: "010-0000-1111",
  });
  profile.compensation = { desiredSalary: "4,000", previousSalary: "3500만원" };
  await run(profile);
  await finished();

  expect(value("#center-NTNL input")).toBe("대한민국");
  expect(value("#center-EMGY_HP_NO [role=combobox]")).toBe("+82");
  expect(value('[name="emgy_hp_no"]')).toBe("01000001111");
  expect(value('[name="HOPE_ANIC"]')).toBe("4000");
  expect(value('[name="BEF_ANIC"]')).toBe("3500");
  expect(tab("입력 완료 5개")).toBeVisible();
});

it.each([
  ["010-0000-1111", "+82"],
  ["02 000 1111", "+82"],
  ["+82 10-0000-1111", "+82"],
  ["+1 213-000-1111", ""],
  ["001-1-213-000-1111", ""],
  ["12130001111", ""],
  ["", ""],
])(
  "with the emergency number '%s' the country code becomes '%s'",
  async (emergencyPhoneNumber, code) => {
    mountPersonal(["emergency"]);
    const profile = careerlinkProfile();
    Object.assign(profile.contact, {
      residenceCountry: "대한민국",
      emergencyPhoneNumber,
    });
    await run(profile);
    await finished();

    expect(value("#center-EMGY_HP_NO [role=combobox]")).toBe(code);
    if (!code)
      expect(pendingNames()).toContainEqual(
        expect.stringMatching(/거주 국가|국가번호/),
      );
  },
);

it("does not guess a salary from a range or a country code from nothing", async () => {
  mountPersonal(["emergency", "desiredSalary"]);
  const profile = careerlinkProfile();
  profile.contact.emergencyPhoneNumber = "01000001111";
  profile.compensation = { desiredSalary: "300-400" };
  await run(profile);
  await finished();

  expect(value('[name="HOPE_ANIC"]')).toBe("");
  expect(value("#center-EMGY_HP_NO [role=combobox]")).toBe("");
  expect(value('[name="emgy_hp_no"]')).toBe("01000001111");
});

it("presses no disability or veteran card for an applicant who is not eligible", async () => {
  mountPersonal(["disability", "veteran"]);
  let clicks = 0;
  for (const card of document.querySelectorAll(".point-hover-target"))
    card.addEventListener("click", () => clicks++);
  const profile = careerlinkProfile();
  profile.disability = { disabilityStatus: "disability-status:not-eligible" };
  profile.veteran = { veteranStatus: "비대상" };
  await run(profile);
  await finished();

  expect(clicks).toBe(0);
  expect(tab("확인 필요 0개")).toBeVisible();
});

it("opens the cards of an eligible applicant and leaves the veteran rate empty", async () => {
  mountPersonal(["disability", "veteran"]);
  const profile = careerlinkProfile();
  profile.disability = {
    disabilityStatus: "disability-status:eligible",
    disabilityGrade: "disability-grade:mild",
    disabilityType: "지체장애",
    disabilityRegistrationNumber: "합성-1",
  };
  profile.veteran = {
    veteranStatus: "veteran-status:eligible",
    veteranRelation: "veteran-relation:son",
    veteranNumber: "합성-2",
  };
  await run(profile);
  await finished();

  expect(shown("dsb_gbcd")).toBe("경증");
  expect(shown("dsb_ptc_gbcd")).toBe("지체장애");
  expect(value('[name="dsb_reg_no"]')).toBe("합성-1");
  expect(value('[name="vtrn_rel_gbcd"]')).toBe("아들");
  expect(value('[name="vtrn_reg_no"]')).toBe("합성-2");
  expect(shown("vtrn_gbcd")).toBe("");
  expect(tab("입력 완료 7개")).toBeVisible();
  expect(tab("확인 필요 1개")).toBeVisible();
  expect(pendingNames()).toEqual(["보훈 대상 여부 구분"]);
});

const road = "제주특별자치도 제주시 첨단로 242";

function mountAddress() {
  mountPersonal(["gender", "address"]);
  let searches = 0;
  document
    .querySelector("#center-ADR button")!
    .addEventListener("click", () => searches++);
  const profile = careerlinkProfile();
  Object.assign(profile.contact, {
    postalCode: "63309",
    addressLine1: `${road} (영평동)`,
  });
  return { profile, searches: () => searches };
}

/** 결과를 고르면 화면이 두 칸을 채우고 검색 창을 닫는다. */
const selectsAddress: AddressSearch = async (
  _expected,
  maySelect,
  _signal,
  onSelected,
) => {
  if (!(await maySelect())) return false;
  onSelected?.({ address: road, postalCode: "63309" });
  document.querySelector<HTMLInputElement>('[name="zip_no"]')!.value = "63309";
  document.querySelector<HTMLInputElement>('[name="adr"]')!.value =
    `${road} (영평동, 합성빌딩)`;
  document
    .querySelector<HTMLButtonElement>('[role="dialog"] [aria-label="닫기"]')!
    .click();
  return true;
};

it("fills the postcode and address through one search and keeps the detail", async () => {
  const { profile, searches } = mountAddress();
  await run(profile, "ADAPTER", selectsAddress);
  await finished();

  expect(value('[name="zip_no"]')).toBe("63309");
  expect(value('[name="adr"]')).toBe(`${road} (영평동, 합성빌딩)`);
  expect(value('[name="adr_ptc"]')).toBe("합성동 101호");
  expect(searches()).toBe(1);
  expect(tab("입력 완료 4개")).toBeVisible();
  expect(tab("확인 필요 0개")).toBeVisible();
});

it("closes an undecided search, reports both fields and writes the rest", async () => {
  const { profile, searches } = mountAddress();
  await run(profile, "ADAPTER", async () => false);
  await finished();

  expect(searches()).toBe(1);
  expect(document.querySelector('[role="dialog"]')).toBeNull();
  expect(pressed("SEX_GBCD")).toEqual(["여"]);
  expect(value('[name="adr_ptc"]')).toBe("합성동 101호");
  expect(tab("확인 필요 2개")).toBeVisible();
});

it.each([
  ["the same", `${road} (영평동, 합성빌딩)`, 0],
  ["another", "합성시 다른로 1", 1],
])("does not search when %s address is there", async (_case, address, asks) => {
  const { profile, searches } = mountAddress();
  document.querySelector<HTMLInputElement>('[name="zip_no"]')!.value = "63309";
  document.querySelector<HTMLInputElement>('[name="adr"]')!.value = address;
  await run(profile, "ADAPTER", selectsAddress);
  await finished();

  expect(searches()).toBe(0);
  expect(value('[name="adr"]')).toBe(address);
  expect(tab(`확인 필요 ${asks}개`)).toBeVisible();
});

it("drops a required field once the applicant fills it", async () => {
  mountPersonal([
    "gender",
    "entryPath",
    "desiredSalary",
    "previousSalary",
    "confirmation",
  ]);
  const profile = careerlinkProfile();
  profile.personal.gender = "";
  await run(profile);
  await finished();
  const left = (count: number) =>
    screen.findByRole("tab", { name: `확인 필요 ${count}개` });
  expect(pendingNames()).toEqual([
    "성별",
    "신입/경력",
    "희망 연봉",
    "직전 연봉",
    "병역사항",
  ]);

  const salary =
    document.querySelector<HTMLInputElement>('[name="HOPE_ANIC"]')!;
  salary.value = "4000";
  salary.dispatchEvent(new Event("input", { bubbles: true }));
  await left(4);
  toggles("SEX_GBCD")[1].click();
  await left(3);
  document
    .querySelector('#center-AFE_PATH_GBCD [role="button"]')!
    .dispatchEvent(new MouseEvent("mousedown", { bubbles: true }));
  document.querySelector<HTMLElement>('[role="option"]')!.click();
  await left(2);
  document.querySelector<HTMLInputElement>("#center-QITM input")!.click();
  await left(1);
  expect(pendingNames()).toEqual(["직전 연봉"]);
});

it("lists every empty required field, also the ones it never tried", async () => {
  const page = mountPersonal([
    "koreanName",
    "englishName",
    "job",
    "entryPath",
    "photo",
    "gender",
    "militaryDetails",
    "address",
    "confirmation",
    "question",
    "optional",
  ]);
  const profile = served({ dischargeType: "" });
  profile.personal.gender = "";
  await run(profile);
  await finished();

  expect(pendingNames()).toEqual([
    "지원 직무",
    "신입/경력",
    "사진",
    "성별",
    "전역사유",
    "우편번호",
    "기본주소",
    "병역사항",
    "추가 질문",
  ]);
  expect(tab("확인 필요 9개")).toBeVisible();
  expect(page.forbiddenClicks()).toBe(0);
});

it("matches a toggle label that differs only in spacing", async () => {
  mountPersonal(["military"]);
  toggles("MSRV")[0].textContent = "해당 없음";
  await run(careerlinkProfile());
  await finished();

  expect(pressed("MSRV")).toEqual(["해당 없음"]);
});

it.each([
  ["two buttons match", "해당없음"],
  ["no button matches", "기타"],
])("presses nothing when %s", async (_case, label) => {
  mountPersonal(["englishName", "military"]);
  const [first, second] = toggles("MSRV");
  second.textContent = label;
  if (label === "기타") first.textContent = "선택 안 함";
  await run(careerlinkProfile());
  await finished();

  expect(pressed("MSRV")).toEqual([]);
  expect(value('[name="APLT_ENM"]')).toBe("Tester Synth");
});

it("does not map 복무중 to a button", async () => {
  mountPersonal(["englishName", "military"]);
  const profile = careerlinkProfile();
  profile.military.militaryStatus = "복무중";
  await run(profile);
  await finished();

  expect(pressed("MSRV")).toEqual([]);
});

it("keeps a choice the applicant already made", async () => {
  mountPersonal();
  toggles("SEX_GBCD")[0].click();
  await run(careerlinkProfile());
  await finished();

  expect(pressed("SEX_GBCD")).toEqual(["남"]);
});

it("stops before writing when the server answers with the generic mode", async () => {
  mountPersonal();
  await run(careerlinkProfile(), "GENERIC");
  await screen.findByRole("button", { name: /다시/ });

  expect(value('[name="APLT_ENM"]')).toBe("");
  expect(pressed("SEX_GBCD")).toEqual([]);
});
