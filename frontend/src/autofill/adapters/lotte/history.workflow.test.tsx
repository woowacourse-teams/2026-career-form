import { render, screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type {
  FieldsAnalyzeRequest,
  PreparationAnalyzeRequest,
} from "../../api/types";
import type { Profile } from "../../../profile/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  lotteHistoryAnalysis,
  lotteHistoryPreparation,
  lotteHistoryProfile,
  mountLotteHistory,
} from "./history.test-fixtures";

afterEach(resetHplacePage);

async function run(profile: Profile) {
  const page = mountLotteHistory();
  const fields: FieldsAnalyzeRequest[] = [];
  const preparations: PreparationAnalyzeRequest[] = [];
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => {
          preparations.push(request);
          return lotteHistoryPreparation(request);
        },
        analyzeFields: async (request) => {
          fields.push(request);
          return lotteHistoryAnalysis(request);
        },
      }}
    />,
  );
  expect(
    await screen.findByText("기입 결과", {}, { timeout: 20_000 }),
  ).toBeVisible();
  return { page, fields, preparations };
}

const rows = (name: string) => [
  ...document.querySelectorAll<HTMLElement>(
    `fieldset.form-field-body[name="${name}"]`,
  ),
];
const value = (row: Element, name: string) =>
  row.querySelector<HTMLInputElement | HTMLTextAreaElement>(
    `[name="${name}"]:is(input, textarea)`,
  )!.value;
const chosen = (row: Element, name: string) => {
  const select = row.querySelector<HTMLSelectElement>(
    `div.select-custom-group[name="${name}"] > select`,
  )!;
  return {
    native: select.options[select.selectedIndex].textContent,
    button: select.parentElement!.querySelector('[role="combobox"]')!
      .textContent,
  };
};

it("turns each section on, adds one row per profile entry and writes every mapped field", async () => {
  const { page, fields, preparations } = await run(lotteHistoryProfile());

  expect(page.addClicks()).toEqual([
    "career.enable",
    "career.add",
    "project.enable",
  ]);
  expect(
    preparations[0].sections[0].actionCandidates.map((a) => a.domName),
  ).toEqual(["lotte.career.add", "lotte.project.add"]);
  const sent = fields.at(-1)!.sections[0];
  expect(sent.sectionId).toBe("lotte-history");
  expect(sent.fields.map((f) => f.domName)).toContain(
    "lotte.career.1.companyName",
  );

  const [c0, c1] = rows("career");
  expect(value(c0, "compnm")).toBe("합성상사");
  expect(chosen(c0, "inofficecd")).toEqual({ native: "퇴직", button: "퇴직" });
  expect(value(c0, "workstayyyymm")).toBe("201903");
  expect(value(c0, "workendyyyymm")).toBe("202102");
  expect(value(c0, "changereason")).toBe("합성 이직");
  expect(chosen(c0, "hiretypecd").native).toBe("정규직");
  expect(value(c0, "deptnm")).toBe("합성팀");
  expect(value(c0, "detaildesc")).toBe("합성 업무 내용");
  // 최종직위는 직급·직책 중 어느 칸인지 정할 수 없어 비워 둔다.
  expect(value(c0, "jobgreadnm")).toBe("");
  expect(value(c0, "jobrespnm")).toBe("");
  expect(value(c0, "yearsalary")).toBe("");

  expect(value(c1, "compnm")).toBe("합성기업");
  expect(chosen(c1, "inofficecd").native).toBe("재직");
  expect(chosen(c1, "hiretypecd").native).toBe("계약직");
  expect(value(c1, "workendyyyymm")).toBe("");

  const [p0] = rows("project");
  expect(rows("project")).toHaveLength(1);
  expect(value(p0, "projectnm")).toBe("합성 프로젝트");
  expect(value(p0, "performdesc")).toBe("합성 활동");
  expect(value(p0, "projectorgnm")).toBe("합성기관");
  expect(value(p0, "workstayyyymm")).toBe("202001");
  expect(value(p0, "workendyyyymm")).toBe("202006");
  expect(value(p0, "role")).toBe("합성역할");
  expect(page.forbiddenClicks()).toBe(0);
});

it("leaves sections off when the profile has no career or project", async () => {
  const profile = lotteHistoryProfile();
  profile.careers = [];
  profile.projects = [];
  const { page } = await run(profile);

  expect(page.addClicks()).toEqual([]);
  for (const button of document.querySelectorAll<HTMLElement>(
    'button[name="enableBtn"]',
  ))
    expect(button.style.display).toBe("");
});

it("skips an unmatched employment type and an over-long reason but writes the rest of the row", async () => {
  const profile = lotteHistoryProfile();
  profile.careers = [
    {
      ...profile.careers[0],
      values: {
        ...profile.careers[0].values,
        employmentType: "아르바이트",
        terminationReason: "합성".repeat(11),
      },
    },
  ];
  await run(profile);

  const [c0] = rows("career");
  expect(chosen(c0, "hiretypecd").native).toBe("hiretypecd");
  expect(value(c0, "changereason")).toBe("");
  expect(value(c0, "compnm")).toBe("합성상사");
  expect(value(c0, "detaildesc")).toBe("합성 업무 내용");
});
