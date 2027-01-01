import { render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Profile } from "../../../profile/model";
import {
  collectFieldsSnapshot,
  collectPreparationSnapshot,
} from "../../dom/collect";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { resolveDocumentCompany } from "../company";
import {
  mountSamsungBasic,
  samsungAnalysis,
  samsungProfile,
  samsungUrl,
} from "./samsung.test-fixtures";

afterEach(resetHplacePage);

const value = (id: string) =>
  (document.getElementById(id) as HTMLInputElement).value;
const chosen = (id: string) => {
  const select = document.getElementById(id) as HTMLSelectElement;
  return select.value && select.selectedOptions[0].textContent;
};
const fill = (id: string, text: string) => {
  (document.getElementById(id) as HTMLInputElement).value = text;
};

async function run(profile: Profile) {
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => ({
          snapshotId: request.snapshotId,
          mode: "ADAPTER",
          analysisStatus: "COMPLETE",
          preparationPlans: [],
        }),
        analyzeFields: async (request) => samsungAnalysis(request),
      }}
    />,
  );
  await screen.findByText("기입 결과");
}
const pendingCount = (count: number) =>
  expect(screen.getByLabelText(`확인 필요 ${count}개`)).toBeVisible();

describe("삼성 지원서 판별", () => {
  it("recognizes the career form and sends its basic step only", () => {
    mountSamsungBasic();

    expect(resolveDocumentCompany(document)).toBe("samsung");
    expect(collectPreparationSnapshot(document).request.sections).toEqual([
      { sectionId: "samsung-basic", actionCandidates: [] },
    ]);
    const [section] = collectFieldsSnapshot(document).request.sections;
    expect(section.sectionId).toBe("samsung-basic");
    expect(section.fields.map((field) => field.domName)).toEqual(
      [
        "familyName",
        "givenName",
        "englishFamilyName",
        "englishGivenName",
        "occupation",
        "disability",
        "veteran",
        "postalCode",
        "address",
        "addressDetail",
        "phoneCountry",
        "phone",
      ].map((key) => `samsung.basic.${key}`),
    );
  });

  it.each([
    ["https://www.samsungcareers.com/resume/list", "car_basic"],
    ["https://www.samsungcareers.com.example.com/resume/modify", "car_basic"],
    [samsungUrl, "fre_basic"],
    [samsungUrl, "en_car_basic"],
  ])("leaves %s at %s to the generic route", (url, step) => {
    mountSamsungBasic(url, step);

    expect(resolveDocumentCompany(document)).toBe("generic");
  });
});

it("fills the basic step and reports only the telephone the profile does not have", async () => {
  const page = mountSamsungBasic();
  await run(samsungProfile());

  expect(["name2", "name1", "ename2", "ename1"].map(value)).toEqual([
    "합",
    "성이름",
    "Tester",
    "Synth",
  ]);
  expect(
    ["rsctypecd", "disabilitycd", "vetcd", "mptelcountry"].map(chosen),
  ).toEqual(["기업체인력", "해당없음", "해당없음", "대한민국 +82"]);
  expect(page.saved).toEqual({
    rsctypecd: "1",
    disabilitycd: "1",
    vetcd: "1",
    mptelcountry: "1",
  });
  expect(["zipcd1", "addr1", "addr2"].map(value)).toEqual([
    "12345",
    "합성특별자치도 합성시 합성로 10 (합성동)",
    "101호",
  ]);
  expect(page.searches).toEqual(["합성특별자치도 합성시 합성로 10"]);
  expect(value("mptel")).toBe("010-0000-0000");
  expect([chosen("telcountry"), value("tel")]).toEqual(["", ""]);
  pendingCount(2);
  const pending = screen.getByRole("region", { name: "확인 필요한 항목" });
  expect(pending).toHaveTextContent("전화번호 국가번호");
  expect(pending).toHaveTextContent(/전화번호(?! 국가번호)/);
  expect(page.forbiddenClicks()).toBe(0);
});

it("fills the details that appear for a disability and a veteran type", async () => {
  mountSamsungBasic();
  const profile = samsungProfile();
  profile.disability = {
    disabilityStatus: "disability-status:eligible",
    disabilityType: "시각장애",
    disabilityGrade: "disability-grade:severe",
  };
  profile.veteran = {
    veteranStatus: "veteran-status:eligible",
    veteranType: "순국선열",
    veteranNumber: "12-345678",
  };
  await run(profile);

  expect(["disabilitycd", "disabilitygrdcd", "vetcd"].map(chosen)).toEqual([
    "시각장애",
    "심한 장애",
    "순국선열",
  ]);
  expect(value("vetno")).toBe("12-345678");
  pendingCount(2);
});

it("chooses no type the site does not list and reports it", async () => {
  mountSamsungBasic();
  const profile = samsungProfile();
  profile.disability = {
    disabilityStatus: "disability-status:eligible",
    disabilityType: "없는유형",
  };
  profile.veteran = { veteranStatus: "veteran-status:eligible" };
  await run(profile);

  expect(["disabilitycd", "vetcd"].map(chosen)).toEqual(["", ""]);
  pendingCount(4);
});

it.each([
  ["neither works nor studies", "퇴직", "졸업", ""],
  ["works and studies", "재직중", "재학중", ""],
  ["only studies", "퇴직", "재학중", "학생"],
])(
  "decides the current status of a person who %s",
  async (_case, employmentStatus, completionStatus, expected) => {
    mountSamsungBasic();
    const profile = samsungProfile();
    profile.careers[0].values = { employmentStatus };
    profile.education = [
      { id: "u1", sectionId: "university", values: { completionStatus } },
    ];
    await run(profile);

    expect(chosen("rsctypecd")).toBe(expected);
    pendingCount(expected ? 2 : 3);
  },
);

it.each([
  ["another postal code", { postalCode: "11111" }],
  ["a road the search does not find", { addressLine1: "없는로 1" }],
])("leaves no address behind for %s", async (_case, contact) => {
  mountSamsungBasic();
  const profile = samsungProfile();
  Object.assign(profile.contact, contact);
  await run(profile);

  expect(["zipcd1", "addr1", "addr2"].map(value)).toEqual(["", "", ""]);
  pendingCount(5);
});

it("keeps what the applicant already wrote and chose", async () => {
  mountSamsungBasic();
  fill("name2", "김");
  fill("mptel", "010-9999-8888");
  fill("addr2", "202호");
  (document.getElementById("rsctypecd") as HTMLSelectElement).value = "2";
  await run(samsungProfile());

  expect(["name2", "mptel", "addr2"].map(value)).toEqual([
    "김",
    "010-9999-8888",
    "202호",
  ]);
  expect(chosen("rsctypecd")).toBe("학생");
  pendingCount(6);
});

it("writes no phone number whose grouping it cannot tell", async () => {
  mountSamsungBasic();
  const profile = samsungProfile();
  profile.contact.phoneNumber = "0212345678";
  await run(profile);

  expect([chosen("mptelcountry"), value("mptel")]).toEqual(["", ""]);
  pendingCount(4);
});
