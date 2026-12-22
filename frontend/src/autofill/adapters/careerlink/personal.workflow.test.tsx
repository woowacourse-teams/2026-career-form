import { render, screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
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

async function run(profile: Profile, mode: "ADAPTER" | "GENERIC" = "ADAPTER") {
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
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
  expect(value('[name="APLT_NM"]')).toBe("");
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
