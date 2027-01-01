import { fireEvent, render, screen } from "@testing-library/react";
import type { Profile } from "../../../profile/model";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import { samsungAnalysis } from "./samsung.test-fixtures";

const shown = (element: Element) =>
  element instanceof HTMLSelectElement
    ? element.value && element.selectedOptions[0].textContent
    : (element as HTMLInputElement).value;
export const value = (selector: string) =>
  shown(document.querySelector(selector)!);
export const rows = (form: string) =>
  [...document.querySelectorAll(`${form} tbody tr`)].map((row) =>
    [
      ...row.querySelectorAll(
        "select, textarea, input:not(.searchHandlerText)",
      ),
    ].map(shown),
  );

/** 자동 기입을 끝까지 돌린다. `approves`면 줄을 더하는 승인도 누른다. */
export async function runSamsung(profile: Profile, approves = true) {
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
  if (approves)
    fireEvent.click(
      await screen.findByRole("button", { name: /줄 기입하기$/ }),
    );
  await screen.findByText("기입 결과");
}
