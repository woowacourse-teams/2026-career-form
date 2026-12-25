import { afterEach, expect, it } from "vitest";
import {
  educationProfile,
  mountEducation,
} from "./__fixtures__/hplace-mrs2-education.synthetic";
import { disposeLinkedForms } from "./__fixtures__/hplace-mrs2-linked-form";
import { nativeOwnership } from "./native-form-collection";
import { collectFieldsSnapshot } from "../dom/collect";
import { buildReviewPlan } from "../review/review-plan";
import { installExecutionPolicy } from "../workflow/execution-policy";
import type { FieldsAnalyzeResponse } from "../api/types";

afterEach(() => {
  disposeLinkedForms();
  document.body.replaceChildren();
  installExecutionPolicy(document);
});

/** The review of one 입학구분 radio for a typed profile value. */
function admission(admissionType: string, chosen?: string) {
  mountEducation(1, 1, false, { liveGating: true });
  // The page opens the radios once a school is picked.
  for (const radio of document.querySelectorAll<HTMLInputElement>(
    '[name="graduateSchool[0].entranceTypeCode"]',
  ))
    Object.assign(radio, { disabled: false, checked: radio.value === chosen });
  const { request, registry } = collectFieldsSnapshot(document);
  const field = request.sections
    .flatMap((s) => [...s.fields, ...(s.items ?? []).flatMap((i) => i.fields)])
    .find((f) => f.domName === "hplace.mrs2.graduateSchool.entranceTypeCode");
  const lookup = field && registry.lookupField(field.candidateId);
  if (!field || !lookup || !("handle" in lookup))
    throw new Error("admission radio not collected");
  const profile = educationProfile();
  const entry = profile.education.find((e) => e.sectionId === "graduateSchool");
  entry!.values.admissionType = admissionType;
  const analysis = {
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    fields: [
      {
        candidateId: field.candidateId,
        matchType: "MATCH",
        mappingStatus: "ADAPTER_VERIFIED",
        interactionStatus: "READY",
        autofillPolicy: "ALLOWED",
        valueBinding: nativeOwnership(lookup.handle)!.field.binding,
        writePlan: { command: "CHECK_RADIO" },
      },
    ],
  } as FieldsAnalyzeResponse;
  return buildReviewPlan({ registry, profile, analysis }).items[0];
}

it.each([
  ["신입학", "입학"],
  ["편입학", "편입"],
  ["입학", "입학"],
])("reviews a graduate %s as the page's %s", (typed, label) => {
  expect(admission(typed)).toMatchObject({
    status: "available",
    selected: true,
    profileValue: label,
  });
});

it("does not choose a graduate admission the page has no label for", () => {
  const item = admission("재입학");
  expect(item).toMatchObject({ status: "unavailable", selected: false });
  expect(item.failureCode).toBe("OPTION_UNMATCHED");
});

it("leaves an admission the applicant already chose", () => {
  expect(admission("신입학", "02")).toMatchObject({ selected: false });
});
