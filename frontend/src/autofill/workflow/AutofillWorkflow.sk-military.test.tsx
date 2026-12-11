import { usePolicyFixture } from "../../test/fixtures/execution-policy";
usePolicyFixture("sk");
import { fixturePolicy } from "../../test/fixtures/execution-policy";
import { render, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";

import { createEmptyProfile } from "../../profile/model";
import type {
  AnalysisApiClient,
  FieldCandidate,
  FieldsAnalyzeRequest,
  FieldsAnalyzeResponse,
  PreparationAnalyzeRequest,
  PreparationPlan,
} from "../api/types";
import { AutofillWorkflow } from "./AutofillWorkflow";

afterEach(() => {
  document.body.replaceChildren();
  (
    globalThis as unknown as {
      jsdom: { reconfigure(options: { url: string }): void };
    }
  ).jsdom.reconfigure({ url: "http://localhost:3000" });
});

const militaryStatuses = ["군필", "복무중", "미필", "면제"] as const;
type MilitaryStatus = (typeof militaryStatuses)[number];
const militaryStatusCodes: Record<MilitaryStatus, string> = {
  군필: "302001",
  복무중: "302004",
  미필: "302002",
  면제: "302003",
};
const militaryDetails: Record<MilitaryStatus, Record<string, string>> = {
  군필: {
    militaryType: "현역병",
  },
  복무중: {
    militaryType: "현역병",
  },
  미필: {},
  면제: { exemptionReason: "가상 면제 사유" },
};
const militaryBindings: Record<string, string> = {
  prsMilitarySvcType: "military.military.militaryType",
  prsMilitarySvcTypeReason: "military.military.exemptionReason",
};

function fields(request: FieldsAnalyzeRequest): FieldCandidate[] {
  return request.sections.flatMap((section) => [
    ...section.fields,
    ...(section.items ?? []).flatMap((item) => item.fields),
  ]);
}
function action(
  request: PreparationAnalyzeRequest,
  domName: string,
  displayName: string,
) {
  const candidate = request.sections
    .flatMap((section) => section.actionCandidates)
    .find(
      (item) =>
        item.domName === domName &&
        (displayName === "" || item.displayName === displayName),
    );
  if (!candidate)
    throw new Error(`Missing action candidate: ${domName}=${displayName}`);
  return candidate;
}
function revealPlan(
  request: PreparationAnalyzeRequest,
  domName: string,
  displayName: string,
  profileFieldKey: string,
  extra: Partial<
    Extract<PreparationPlan, { command: "SELECT_OPTION_TO_REVEAL" }>
  > = {},
): Extract<PreparationPlan, { command: "SELECT_OPTION_TO_REVEAL" }> {
  const candidate = action(request, domName, displayName);
  const section = request.sections.find((item) =>
    item.actionCandidates.some(
      ({ candidateId }) => candidateId === candidate.candidateId,
    ),
  );
  if (!section)
    throw new Error(`Missing action section: ${candidate.candidateId}`);
  return {
    actionCandidateId: candidate.candidateId,
    command: "SELECT_OPTION_TO_REVEAL",
    expectedEffect: "TARGET_FIELDS_VISIBLE",
    profileFieldKey,
    optionDisplayName: displayName || undefined,
    targetSectionId: section.sectionId,
    ...extra,
  };
}
function fieldResponse(request: FieldsAnalyzeRequest): FieldsAnalyzeResponse {
  return {
    executionPolicy: fixturePolicy("sk"),
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    fields: fields(request).map((field) => {
      const profileFieldKey =
        field.domName === "prsMilitarySvcStatus"
          ? "military.military.militaryStatus"
          : field.domName === "prsVeteranBenefitNumber"
            ? "veteran.veteran.veteranNumber"
            : field.domName === "prsVeteranBenefitRelation"
              ? "veteran.veteran.veteranRelation"
              : field.domName
                ? militaryBindings[field.domName]
                : undefined;
      if (!profileFieldKey)
        return {
          candidateId: field.candidateId,
          matchType: "NO_MATCH" as const,
          mappingStatus: "ADAPTER_VERIFIED" as const,
          interactionStatus: "BLOCKED" as const,
          reasonCodes: ["NO_MATCH" as const],
        };
      if (field.domName === "prsMilitarySvcStatus")
        return {
          candidateId: field.candidateId,
          matchType: "MATCH" as const,
          valueBinding: {
            type: "DIRECT" as const,
            profileFieldKey,
          },
          autofillPolicy: "ALLOWED" as const,
          mappingStatus: "ADAPTER_VERIFIED" as const,
          interactionStatus: "READY" as const,
          writePlan: { command: "SELECT_OPTION" as const },
        };
      if (field.domName === "prsMilitarySvcType")
        return {
          candidateId: field.candidateId,
          matchType: "MATCH" as const,
          valueBinding: {
            type: "DIRECT" as const,
            profileFieldKey,
          },
          autofillPolicy: "ALLOWED" as const,
          mappingStatus: "ADAPTER_VERIFIED" as const,
          interactionStatus: "READY" as const,
          writePlan: { command: "SELECT_OPTION" as const },
        };
      return {
        candidateId: field.candidateId,
        matchType: "MATCH" as const,
        valueBinding: { type: "DIRECT" as const, profileFieldKey },
        autofillPolicy: "ALLOWED" as const,
        mappingStatus: "ADAPTER_VERIFIED" as const,
        interactionStatus: "READY" as const,
        writePlan: { command: "SET_TEXT" as const },
      };
    }),
  };
}

async function setup(
  militaryStatus: MilitaryStatus | "만기전역" | "비대상",
  veteranStatus: "대상" | "비대상",
  existing: {
    military?: "대상" | "비대상";
    militaryStatus?: MilitaryStatus;
    veteran?: "대상" | "비대상";
  } = {},
  rawMilitaryStatus?: string,
) {
  (
    globalThis as unknown as {
      jsdom: { reconfigure(options: { url: string }): void };
    }
  ).jsdom.reconfigure({
    url: "https://www.skcareers.com/Application/Index/synthetic",
  });
  document.body.innerHTML = `
    <section id="conditional-profile" aria-label="지원자 조건부 정보">
      <fieldset aria-label="병역"><legend>병역</legend>
        <label><input type="radio" name="prsMilitarySvcYN" value="0"> 비대상</label>
        <label><input type="radio" name="prsMilitarySvcYN" value="1"> 대상</label>
      </fieldset>
      <fieldset aria-label="보훈"><legend>보훈</legend>
        <label><input type="radio" name="prsVeteranBenefitYN" value="0"> 비대상</label>
        <label><input type="radio" name="prsVeteranBenefitYN" value="1"> 대상</label>
      </fieldset>
      <input name="prsMilitarySvcEtcReason" aria-label="기타 사유(검증되지 않은 필드)" />
      <input name="prsMilitarySvcUnfinishReason" aria-label="미필 사유(검증되지 않은 필드)" />
    </section>`;
  const militaryTarget = document.querySelector<HTMLInputElement>(
    "input[name='prsMilitarySvcYN'][value='1']",
  )!;
  const militaryNonTarget = document.querySelector<HTMLInputElement>(
    "input[name='prsMilitarySvcYN'][value='0']",
  )!;
  const militaryFieldset = militaryTarget.closest("fieldset")!;
  let militaryTargetClicks = 0;
  let militaryStatusChanges = 0;
  const revealMilitaryStatus = () => {
    if (militaryTarget.checked && !militaryFieldset.querySelector("select")) {
      militaryFieldset.insertAdjacentHTML(
        "beforeend",
        `<label for="prsMilitarySvcStatus">복무 상태
        <select id="prsMilitarySvcStatus" name="prsMilitarySvcStatus"><option value="">선택</option><option value="302001">군필</option><option value="302004">복무중</option><option value="302002">미필</option><option value="302003">면제</option></select></label>`,
      );
      militaryFieldset
        .querySelector<HTMLSelectElement>("#prsMilitarySvcStatus")!
        .addEventListener("change", (event) => {
          militaryStatusChanges += 1;
          const select = event.currentTarget as HTMLSelectElement;
          if (
            select.value &&
            !militaryFieldset.querySelector(".military-details")
          )
            militaryFieldset.insertAdjacentHTML(
              "beforeend",
              `<div class="military-details">
          ${["302001", "302004"].includes(select.value) ? '<label>병역 구분<select name="prsMilitarySvcType"><option value="">선택</option><option value="303001">현역병</option><option value="303002">상근예비역</option></select></label>' : ""}
          <input name="prsMilitarySvcEtcReason" aria-label="기타 사유(검증되지 않은 필드)" />
          <input name="prsMilitarySvcUnfinishReason" aria-label="미필 사유(검증되지 않은 필드)" />
          ${select.value === "302003" ? '<input name="prsMilitarySvcTypeReason" aria-label="면제 사유" />' : ""}
        </div>`,
            );
        });
    }
  };
  militaryTarget.addEventListener("click", () => {
    militaryTargetClicks += 1;
  });
  militaryTarget.addEventListener("change", revealMilitaryStatus);
  const veteranTarget = document.querySelector<HTMLInputElement>(
    "input[name='prsVeteranBenefitYN'][value='1']",
  )!;
  const veteranNonTarget = document.querySelector<HTMLInputElement>(
    "input[name='prsVeteranBenefitYN'][value='0']",
  )!;
  const veteranFieldset = veteranTarget.closest("fieldset")!;
  let veteranTargetClicks = 0;
  const revealVeteranDetails = () => {
    if (
      veteranTarget.checked &&
      !veteranFieldset.querySelector("[name='prsVeteranBenefitNumber']")
    )
      veteranFieldset.insertAdjacentHTML(
        "beforeend",
        `<input name="prsVeteranBenefitNumber" aria-label="보훈 번호" /><input name="prsVeteranBenefitRelation" aria-label="보훈 대상과의 관계" />`,
      );
  };
  veteranTarget.addEventListener("click", () => {
    veteranTargetClicks += 1;
  });
  veteranTarget.addEventListener("change", revealVeteranDetails);
  if (existing.military === "대상") {
    militaryTarget.checked = true;
    revealMilitaryStatus();
    if (existing.militaryStatus) {
      const status = militaryFieldset.querySelector<HTMLSelectElement>(
        "#prsMilitarySvcStatus",
      )!;
      status.value = militaryStatusCodes[existing.militaryStatus];
      status.dispatchEvent(new Event("change", { bubbles: true }));
    }
  } else if (existing.military === "비대상") {
    militaryNonTarget.checked = true;
  }
  if (existing.veteran === "대상") {
    veteranTarget.checked = true;
    revealVeteranDetails();
  } else if (existing.veteran === "비대상") {
    veteranNonTarget.checked = true;
  }
  militaryTargetClicks = 0;
  militaryStatusChanges = 0;
  veteranTargetClicks = 0;
  const profile = createEmptyProfile();
  profile.military =
    militaryStatus === "비대상"
      ? { militaryStatus }
      : {
          militaryStatus,
          ...militaryDetails[
            militaryStatus === "만기전역" ? "군필" : militaryStatus
          ],
        };
  if (rawMilitaryStatus !== undefined)
    profile.military.militaryStatus = rawMilitaryStatus;
  profile.veteran =
    veteranStatus === "대상"
      ? {
          veteranStatus,
          veteranNumber: "VET-DEMO-001",
          veteranRelation: "본인",
        }
      : { veteranStatus };
  let preparationCalls = 0;
  let fieldAnalysisCalls = 0;
  const preparationRequests: PreparationAnalyzeRequest[] = [];
  const apiClient: AnalysisApiClient = {
    loadExecutionPolicy: async () => fixturePolicy("sk"),
    analyzePreparation: async (request) => {
      preparationCalls += 1;
      preparationRequests.push(request);
      if (preparationCalls === 1)
        return {
          snapshotId: request.snapshotId,
          mode: "ADAPTER",
          analysisStatus: "COMPLETE",
          preparationPlans: [
            revealPlan(
              request,
              "prsMilitarySvcYN",
              "대상",
              "military.military.militaryStatus",
              {
                expectedFieldNames: ["prsMilitarySvcStatus"],
                selectableProfileValues: [...militaryStatuses],
              },
            ),
            revealPlan(
              request,
              "prsVeteranBenefitYN",
              "대상",
              "veteran.veteran.veteranStatus",
              { selectableProfileValues: ["대상"] },
            ),
          ],
        };
      const statusAction = request.sections
        .flatMap((section) => section.actionCandidates)
        .find((candidate) => candidate.domName === "prsMilitarySvcStatus");
      const statusPlan = statusAction
        ? revealPlan(
            request,
            "prsMilitarySvcStatus",
            "",
            "military.military.militaryStatus",
            {
              selectableProfileValues: [...militaryStatuses],
            },
          )
        : undefined;
      if (statusPlan)
        expect(statusPlan).not.toHaveProperty("expectedFieldNames");
      return {
        snapshotId: request.snapshotId,
        mode: "ADAPTER",
        analysisStatus: "COMPLETE",
        preparationPlans: statusPlan ? [statusPlan] : [],
      };
    },
    analyzeFields: async (request) => {
      fieldAnalysisCalls += 1;
      return fieldResponse(request);
    },
  };
  render(
    <AutofillWorkflow
      apiClient={apiClient}
      repository={{ load: async () => profile }}
      pageDocument={document}
      onExit={() => undefined}
    />,
  );
  return {
    preparationCalls: () => preparationCalls,
    fieldAnalysisCalls: () => fieldAnalysisCalls,
    preparationRequests,
    militaryTargetClicks: () => militaryTargetClicks,
    militaryStatusChanges: () => militaryStatusChanges,
    veteranTargetClicks: () => veteranTargetClicks,
  };
}

it.each(militaryStatuses)(
  "runs the SK military radio -> status -> details chain for %s",
  async (status) => {
    const run = await setup(status, "비대상");
    expect(
      screen.queryByRole("button", { name: /값 보기|포함하기/ }),
    ).toBeNull();
    await waitFor(() => {
      expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1);
      expect(
        document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcType']")
          ?.value ?? "",
      ).toBe(militaryDetails[status].militaryType ? "303001" : "");
      expect(
        document.querySelector<HTMLInputElement>(
          "[name='prsMilitarySvcTypeReason']",
        )?.value ?? "",
      ).toBe(militaryDetails[status].exemptionReason ?? "");
    });
    expect(
      document.querySelector<HTMLInputElement>(
        "[name='prsMilitarySvcYN'][value='1']",
      )?.checked,
    ).toBe(true);
    expect(
      document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcStatus']")
        ?.value,
    ).toBe(militaryStatusCodes[status]);
    expect(document.querySelector(".military-details")).not.toBeNull();
    expect(
      document.querySelector<HTMLInputElement>(
        "[name='prsMilitarySvcEtcReason']",
      )?.value,
    ).toBe("");
    expect(run.preparationCalls()).toBe(2);
    expect(
      run.preparationRequests[1]!.sections.flatMap(
        (section) => section.actionCandidates,
      ).some((candidate) => candidate.domName === "prsMilitarySvcStatus"),
    ).toBe(true);
  },
);

it("maps the exact SK military alias through preparation, status selection, and detail binding", async () => {
  const run = await setup("만기전역", "비대상");

  await waitFor(() => {
    expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1);
    expect(
      document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcStatus']")
        ?.value,
    ).toBe("302001");
    expect(
      document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcType']")
        ?.value,
    ).toBe("303001");
  });

  expect(run.preparationCalls()).toBe(2);
  expect(run.militaryTargetClicks()).toBe(1);
  expect(run.militaryStatusChanges()).toBe(1);
});

it("keeps an existing canonical SK military selection without redispatching the alias", async () => {
  const run = await setup("만기전역", "비대상", {
    military: "대상",
    militaryStatus: "군필",
  });

  await waitFor(() =>
    expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1),
  );
  expect(
    document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcStatus']")
      ?.value,
  ).toBe("302001");
  expect(run.militaryTargetClicks()).toBe(0);
  expect(run.militaryStatusChanges()).toBe(0);
});

it("keeps military details closed for a non-target status and leaves unsupported fields empty", async () => {
  const run = await setup("비대상", "비대상");
  await waitFor(() =>
    expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1),
  );
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsMilitarySvcYN'][value='1']",
    )?.checked,
  ).toBe(false);
  expect(document.querySelector("[name='prsMilitarySvcStatus']")).toBeNull();
  expect(document.querySelector(".military-details")).toBeNull();
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsMilitarySvcUnfinishReason']",
    )?.value,
  ).toBe("");
  expect(run.preparationCalls()).toBe(1);
});

it("connects veteran target to number and relation while preserving unsupported military fields", async () => {
  const run = await setup("비대상", "대상");
  await waitFor(() => {
    expect(document.body.textContent).toContain("기입 결과");
    expect(
      document.querySelector<HTMLInputElement>(
        "[name='prsVeteranBenefitNumber']",
      )?.value,
    ).toBe("VET-DEMO-001");
  });
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsVeteranBenefitYN'][value='1']",
    )?.checked,
  ).toBe(true);
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsVeteranBenefitRelation']",
    )?.value,
  ).toBe("본인");
  expect(document.querySelector("[name='prsMilitarySvcStatus']")).toBeNull();
  expect(
    document.querySelector<HTMLInputElement>("[name='prsMilitarySvcEtcReason']")
      ?.value,
  ).toBe("");
});

it("preserves an existing non-target military selection while continuing veteran preparation", async () => {
  const run = await setup("군필", "대상", { military: "비대상" });

  await waitFor(() => {
    expect(document.body.textContent).toContain("기입 결과");
    expect(
      document.querySelector<HTMLInputElement>(
        "[name='prsVeteranBenefitNumber']",
      )?.value,
    ).toBe("VET-DEMO-001");
  });
  expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1);
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsMilitarySvcYN'][value='0']",
    )?.checked,
  ).toBe(true);
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsMilitarySvcYN'][value='1']",
    )?.checked,
  ).toBe(false);
  expect(document.querySelector("[name='prsMilitarySvcStatus']")).toBeNull();
  expect(run.militaryTargetClicks()).toBe(0);
});

it("preserves a different existing military status", async () => {
  const run = await setup("군필", "비대상", {
    military: "대상",
    militaryStatus: "미필",
  });

  await waitFor(() => expect(document.body.textContent).toContain("기입 결과"));
  expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1);
  expect(
    document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcStatus']")
      ?.value,
  ).toBe("302002");
  expect(run.militaryStatusChanges()).toBe(0);
});

it("uses the profile veteran status over an existing non-target selection while preserving military rules", async () => {
  const run = await setup("군필", "대상", { veteran: "비대상" });

  await waitFor(() => {
    expect(document.body.textContent).toContain("기입 결과");
    expect(
      document.querySelector<HTMLSelectElement>("[name='prsMilitarySvcStatus']")
        ?.value,
    ).toBe("302001");
  });
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsVeteranBenefitYN'][value='0']",
    )?.checked,
  ).toBe(false);
  expect(
    document.querySelector<HTMLInputElement>(
      "[name='prsVeteranBenefitYN'][value='1']",
    )?.checked,
  ).toBe(true);
  expect(
    document.querySelector<HTMLInputElement>("[name='prsVeteranBenefitNumber']")
      ?.value,
  ).toBe("VET-DEMO-001");
  expect(run.veteranTargetClicks()).toBe(1);
});

it("does not re-dispatch already matching military and veteran selections", async () => {
  const run = await setup("군필", "대상", {
    military: "대상",
    militaryStatus: "군필",
    veteran: "대상",
  });

  await waitFor(() => expect(document.body.textContent).toContain("기입 결과"));
  expect(run.fieldAnalysisCalls()).toBeGreaterThanOrEqual(1);
  expect(run.militaryTargetClicks()).toBe(0);
  expect(run.militaryStatusChanges()).toBe(0);
  expect(run.veteranTargetClicks()).toBe(0);
});

it("normalizes the canonical military ID before SK preparation and reanalysis", async () => {
  const run = await setup("군필", "비대상", {}, "military-status:served");
  await waitFor(() => {
    expect(
      document.querySelector<HTMLSelectElement>("[name=prsMilitarySvcStatus]")
        ?.value,
    ).toBe("302001");
    expect(
      document.querySelector<HTMLSelectElement>("[name=prsMilitarySvcType]")
        ?.value,
    ).toBe("303001");
  });
  expect(run.preparationCalls()).toBe(2);
  expect(run.militaryTargetClicks()).toBe(1);
  expect(run.militaryStatusChanges()).toBe(1);
});
