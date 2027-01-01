import { render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type { FieldsAnalyzeRequest } from "../../api/types";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  lotteAnalysis,
  lottePersonalProfile,
  mountLottePersonal,
  removeLotteOptionalControls,
} from "./lotte.test-fixtures";

afterEach(resetHplacePage);

const input = (id: string) => document.getElementById(id) as HTMLInputElement;
const shown = (id: string) => {
  const select = document.getElementById(id) as HTMLSelectElement;
  return {
    native: select.options[select.selectedIndex].textContent,
    button:
      select.parentElement!.querySelector('[role="combobox"]')!.textContent,
  };
};

async function run(profile: Profile, adjustPage?: () => void) {
  const page = mountLottePersonal();
  adjustPage?.();
  const analyzeFields = vi.fn(async (request: FieldsAnalyzeRequest) =>
    lotteAnalysis(request),
  );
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
        analyzeFields,
      }}
    />,
  );
  expect(await screen.findByText("기입 결과")).toBeVisible();
  return page;
}

it("writes the personal step: service type first, then its details", async () => {
  const page = await run(lottePersonalProfile());

  expect(input("nmeng").value.toUpperCase()).toBe("TESTER SYNTH");
  expect(shown("armytypecd")).toEqual({
    native: "사병(전역(예정))",
    button: "사병(전역(예정))",
  });
  expect(shown("warloadcd").native).toBe("육군");
  expect(shown("armybranchcd").native).toBe("보병");
  expect(shown("armyrankcd")).toEqual({ native: "병장", button: "병장" });
  expect(input("armysta").value).toBe("20150302");
  expect(input("armyend").value).toBe("20161201");
  expect(input("veteransrate1").checked).toBe(true);
  expect(input("defectyn1").checked).toBe(true);
  expect(shown("nationcd").native).toBe("대한민국");
  expect(input("nm").value).toBe("합성이름");
  expect(input("sexM").checked).toBe(true);
  expect(page.forbiddenClicks()).toBe(0);
});

const address = () =>
  ["zipcd", "address", "addrdetail"].map((id) => input(id).value);

it("writes the searched address as the site's address window does", async () => {
  await run(lottePersonalProfile());

  expect(address()).toEqual([
    "63309",
    "제주특별자치도 제주시 첨단로 242",
    "101호",
  ]);
  expect(screen.getByLabelText("확인 필요 0개")).toBeVisible();
});

it("leaves an address the user typed without a search and reports it", async () => {
  const profile = lottePersonalProfile();
  delete profile.contact.addressVerified;
  await run(profile);

  expect(address()).toEqual(["", "", ""]);
  expect(screen.getByLabelText("확인 필요 2개")).toBeVisible();
});

it("keeps another address already on the page and reports it", async () => {
  const written = ["06236", "서울특별시 강남구 테헤란로 1", ""];
  await run(lottePersonalProfile(), () => {
    input("zipcd").value = written[0];
    input("address").value = written[1];
  });

  expect(address()).toEqual(written);
  expect(screen.getByLabelText("확인 필요 2개")).toBeVisible();
});

it("writes the remaining controls of a posting without the English-name input", async () => {
  const page = await run(lottePersonalProfile(), removeLotteOptionalControls);

  expect(input("veteransrate1").checked).toBe(true);
  expect(input("defectyn1").checked).toBe(true);
  expect(shown("armytypecd").native).toBe("사병(전역(예정))");
  expect(shown("warloadcd").native).toBe("육군");
  expect(shown("armybranchcd").native).toBe("보병");
  expect(shown("armyrankcd").native).toBe("병장");
  expect(input("armysta").value).toBe("20150302");
  expect(input("armyend").value).toBe("20161201");
  expect(page.forbiddenClicks()).toBe(0);
});

it("writes the specialty the profile spells with a trailing 병", async () => {
  const profile = lottePersonalProfile();
  profile.military.militarySpecialty = "통신병";
  await run(profile);

  expect(shown("armybranchcd").native).toBe("통신");
});

it("writes the branch the site names differently", async () => {
  const profile = lottePersonalProfile();
  profile.military.militaryBranch = "military-branch:marine-corps";
  await run(profile);

  expect(shown("warloadcd").native).toBe("해병");
});

it("leaves an unmatched option on its placeholder and still writes the rest", async () => {
  const profile = lottePersonalProfile();
  profile.military.militarySpecialty = "없는병과";
  await run(profile);

  expect(shown("armybranchcd").native).toBe("병과");
  expect(shown("armyrankcd").native).toBe("병장");
  expect(input("armysta").value).toBe("20150302");
});

it("writes the exemption without a service detail", async () => {
  const profile = lottePersonalProfile();
  Object.assign(profile.military, { militaryStatus: "면제", militaryType: "" });
  await run(profile);

  expect(shown("armytypecd").native).toBe("면제");
  expect(shown("warloadcd").native).toBe("군별");
  expect(shown("armybranchcd").native).toBe("병과");
  expect(shown("armyrankcd").native).toBe("계급");
  expect(input("armysta").value).toBe("");
  expect(input("armyend").value).toBe("");
  expect(input("defectyn1").checked).toBe(true);
});
