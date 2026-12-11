import { expect, it, vi } from "vitest";

vi.mock("../address/kakao-executor", () => ({
  runKakaoAddress: vi.fn(async () => ({
    status: "manual" as const,
    reason: "mocked",
  })),
}));
import { createEmptyProfile } from "../../profile/model";
import type { WorkflowAdapter } from "../adapters/workflow";
import type { FieldsAnalyzeResponse } from "../api/types";
import type { collectFieldsSnapshot } from "../dom/collect";
import { runAddressAnalysis } from "./address-analysis";

const names = [
  "personalInformation.currentAddress.postalCode",
  "personalInformation.currentAddress.address",
  "personalInformation.currentAddress.detailedAddress",
];
const keys = [
  "contact.contact.postalCode",
  "contact.contact.addressLine1",
  "contact.contact.addressLine2",
];

function setup(button?: Element, outcome: "written" | "manual" = "written") {
  const inputs = names.map((name, index) => {
    const input = document.createElement("input");
    input.name = name;
    input.readOnly = index < 2;
    return input;
  });
  const snapshot = {
    request: {
      sections: [
        {
          fields: names.map((name, index) => ({
            candidateId: `f${index}`,
            domName: name,
            element: "input",
            control: "text",
            visibility: "visible",
            readonly: index < 2,
          })),
        },
      ],
    },
    registry: {
      lookupField: (id: string) => ({
        status: "ready",
        handle: { elements: [inputs[Number(id.slice(1))]] },
      }),
    },
  } as unknown as ReturnType<typeof collectFieldsSnapshot>;
  const analysis = {
    mode: "ADAPTER",
    fields: [
      ...names.map((_, index) => ({
        candidateId: `f${index}`,
        matchType: "MATCH",
        mappingStatus: "ADAPTER_VERIFIED",
        valueBinding: { type: "DIRECT", profileFieldKey: keys[index] },
      })),
      { candidateId: "other", matchType: "MATCH" },
    ],
  } as unknown as FieldsAnalyzeResponse;
  const runAddress = vi.fn(async () => {
    if (outcome === "manual")
      return { status: "manual" as const, reason: "static reason" };
    inputs[0].value = "06152";
    inputs[1].value = "서울특별시 강남구 테헤란로 305";
    inputs[2].value = "10층";
    return { status: "written" as const, reason: "ok" };
  });
  const adapter = {
    runAddress,
    addressFieldNames: names,
    addressRequiresSearch: true,
  } as unknown as WorkflowAdapter;
  const onWriteResult = vi.fn();
  const setAddressResult = vi.fn();
  const run: Parameters<typeof runAddressAnalysis>[0]["run"] = {
    controller: new AbortController(),
    button,
  };
  const result = runAddressAnalysis({
    analysis,
    snapshot,
    adapter,
    run,
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult,
    setAddressResult,
  });
  return { result, runAddress, onWriteResult, setAddressResult, run };
}

function genericManualRun() {
  const button = document.createElement("button");
  button.setAttribute("aria-label", "검색");
  const scope = document.createElement("div");
  scope.append(button);
  document.body.append(scope);
  const rows = keys.map((key, index) => ({
    candidateId: `f${index}`,
    domName: `generic-${index}`,
    element: "input",
    control: "text",
    visibility: "visible",
    readonly: index < 2,
    disabled: false,
    inert: false,
  }));
  const inputs = rows.map((row) => {
    const input = document.createElement("input");
    input.name = row.domName;
    input.readOnly = row.readonly;
    scope.append(input);
    return input;
  });
  const snapshot = {
    request: { sections: [{ fields: rows }] },
    registry: {
      lookupField: (id: string) => ({
        status: "ready",
        handle: { elements: [inputs[Number(id.slice(1))]] },
      }),
    },
  } as unknown as ReturnType<typeof collectFieldsSnapshot>;
  const analysis = {
    mode: "GENERIC",
    fields: keys.map((key, index) => ({
      candidateId: `f${index}`,
      matchType: "MATCH",
      mappingStatus: "LLM_SUGGESTED",
      valueBinding: { type: "DIRECT", profileFieldKey: key },
    })),
  } as unknown as FieldsAnalyzeResponse;
  const setAddressResult = vi.fn();
  const run: Parameters<typeof runAddressAnalysis>[0]["run"] = {
    controller: new AbortController(),
    button,
  };
  const result = runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run,
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult,
  });
  return { result, run, setAddressResult };
}

it("turns a manual generic address result into review rows instead of the collapsed note", async () => {
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockResolvedValueOnce({
    status: "manual",
    reason: "generic reason",
  });
  const { result, run, setAddressResult } = genericManualRun();

  expect((await result)?.fields).toEqual([]);
  expect(run.genericAddressRows).toMatchObject(
    keys.map((key, index) => ({
      candidateId: `f${index}`,
      profileFieldKey: key,
      addressManualReason: "generic reason",
      selected: false,
      disabled: true,
    })),
  );
  expect(setAddressResult).not.toHaveBeenCalled();
});

it("adds no generic rows when the generic address was written", async () => {
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockResolvedValueOnce({
    status: "written",
    reason: "ok",
  });
  const { result, run, setAddressResult } = genericManualRun();

  await result;
  expect(run.genericAddressRows).toBeUndefined();
  expect(setAddressResult).toHaveBeenCalledWith({
    status: "written",
    reason: "ok",
  });
});

it("keeps a manual static address result out of the review rows", async () => {
  const { result, run, setAddressResult } = setup(
    document.createElement("button"),
    "manual",
  );

  await result;
  expect(run.genericAddressRows).toBeUndefined();
  expect(setAddressResult).toHaveBeenCalledWith({
    status: "manual",
    reason: "static reason",
  });
});

it("runs a search-only address whose fields are identified by name", async () => {
  const { result, runAddress, onWriteResult } = setup(
    document.createElement("button"),
  );

  expect((await result)?.fields.map((field) => field.candidateId)).toEqual([
    "other",
  ]);
  expect(runAddress).toHaveBeenCalledOnce();
  expect(onWriteResult).toHaveBeenCalledTimes(3);
});

it("runs the vendor address executor for a generic page with two visible fields", async () => {
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockClear();
  const button = document.createElement("button");
  button.setAttribute("aria-label", "검색");
  document.body.append(button);
  const rows = [
    {
      candidateId: "f1",
      domName: "roadAddress",
      element: "input",
      control: "text",
      visibility: "visible",
      readonly: true,
      disabled: false,
      inert: false,
    },
    {
      candidateId: "f2",
      domName: "detailAddress",
      element: "input",
      control: "text",
      visibility: "visible",
      readonly: false,
      disabled: false,
      inert: false,
    },
  ];
  const inputs = rows.map((row) => {
    const input = document.createElement("input");
    button.after(input);
    return input;
  });
  const snapshot = {
    request: { sections: [{ fields: rows }] },
    registry: {
      lookupField: (id: string) => ({
        status: "ready",
        handle: { elements: [inputs[Number(id.slice(1)) - 1]] },
      }),
    },
  } as unknown as ReturnType<typeof collectFieldsSnapshot>;
  const analysis = {
    mode: "GENERIC",
    fields: [
      {
        candidateId: "f1",
        matchType: "MATCH",
        mappingStatus: "LLM_SUGGESTED",
        valueBinding: { type: "DIRECT", profileFieldKey: keys[1] },
      },
      {
        candidateId: "f2",
        matchType: "MATCH",
        mappingStatus: "LLM_SUGGESTED",
        valueBinding: { type: "DIRECT", profileFieldKey: keys[2] },
      },
    ],
  } as unknown as FieldsAnalyzeResponse;

  const result = await runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run: { controller: new AbortController(), button },
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult: vi.fn(),
  });

  expect(runKakaoAddress).toHaveBeenCalledOnce();
  expect(vi.mocked(runKakaoAddress).mock.calls[0]![0].targets).toEqual({
    address: inputs[0],
    detail: inputs[1],
  });
  expect(result?.fields.map((field) => field.candidateId)).toEqual([]);
});

function detailLessGeneric(
  extraEditable: boolean,
  { iconOnly = false, extraBefore = false } = {},
) {
  const scope = document.createElement("div");
  document.body.append(scope);
  const button = document.createElement("button");
  if (iconOnly) button.innerHTML = "<svg></svg>";
  else button.textContent = "우편번호 찾기";
  const rows = [
    {
      candidateId: "f0",
      domName: "zip",
      element: "input",
      control: "text",
      visibility: "visible",
      readonly: true,
      disabled: false,
      inert: false,
    },
    {
      candidateId: "f1",
      domName: "road",
      element: "input",
      control: "text",
      visibility: "visible",
      readonly: true,
      disabled: false,
      inert: false,
    },
    ...(extraEditable
      ? [
          {
            candidateId: "f2",
            domName: "unmapped",
            element: "input",
            control: "text",
            visibility: "visible",
            readonly: false,
            disabled: false,
            inert: false,
          },
        ]
      : []),
  ];
  const inputs = rows.map((row) => {
    const input = document.createElement("input");
    input.name = row.domName;
    input.readOnly = row.readonly;
    return input;
  });
  scope.append(inputs[0]!, inputs[1]!, button);
  if (inputs[2])
    if (extraBefore) scope.before(inputs[2]);
    else document.body.append(inputs[2]);
  const snapshot = {
    request: { snapshotId: "s", sections: [{ fields: rows }] },
    registry: {
      lookupField: (id: string) => ({
        status: "ready",
        handle: { elements: [inputs[Number(id.slice(1))]] },
      }),
    },
  } as unknown as ReturnType<typeof collectFieldsSnapshot>;
  const analysis = {
    mode: "GENERIC",
    fields: [0, 1].map((index) => ({
      candidateId: `f${index}`,
      matchType: "MATCH",
      mappingStatus: "LLM_SUGGESTED",
      valueBinding: { type: "DIRECT", profileFieldKey: keys[index] },
      writePlan: { command: "SEARCH_SELECTION" },
    })),
  } as unknown as FieldsAnalyzeResponse;
  return { inputs, snapshot, analysis };
}

it("runs a generic address search without a detail field when the form has none", async () => {
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockClear();
  const { inputs, snapshot, analysis } = detailLessGeneric(false);

  const result = await runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run: { controller: new AbortController() },
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult: vi.fn(),
  });

  expect(runKakaoAddress).toHaveBeenCalledOnce();
  expect(vi.mocked(runKakaoAddress).mock.calls[0]![0].targets).toEqual({
    postalCode: inputs[0],
    address: inputs[1],
  });
  expect(result?.fields.map((field) => field.candidateId)).toEqual([]);
});

it("keeps a detail-less generic address manual when an editable text field could be its detail", async () => {
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockClear();
  const { snapshot, analysis } = detailLessGeneric(true);

  const result = await runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run: { controller: new AbortController() },
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult: vi.fn(),
  });

  expect(runKakaoAddress).not.toHaveBeenCalled();
  expect(result?.fields.map((field) => field.candidateId)).toEqual([]);
});

it("runs a detail-less generic address when the editable field sits before the address, not after it", async () => {
  document.body.replaceChildren();
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockClear();
  const { inputs, snapshot, analysis } = detailLessGeneric(true, {
    extraBefore: true,
  });

  await runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run: { controller: new AbortController() },
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult: vi.fn(),
  });

  expect(runKakaoAddress).toHaveBeenCalledOnce();
  expect(vi.mocked(runKakaoAddress).mock.calls[0]![0].targets).toEqual({
    postalCode: inputs[0],
    address: inputs[1],
  });
});

it("takes the single icon-only button in the address row as its search trigger", async () => {
  document.body.replaceChildren();
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockClear();
  const { snapshot, analysis } = detailLessGeneric(false, { iconOnly: true });

  await runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run: { controller: new AbortController() },
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult: vi.fn(),
  });

  expect(runKakaoAddress).toHaveBeenCalledOnce();
  expect(vi.mocked(runKakaoAddress).mock.calls[0]![0].button).toBe(
    document.querySelector("button:has(svg)"),
  );
});

it("removes only the address fields when the page controls carry no name or id", async () => {
  document.body.replaceChildren();
  const { runKakaoAddress } = await import("../address/kakao-executor");
  vi.mocked(runKakaoAddress).mockClear();
  const { snapshot, analysis } = detailLessGeneric(false);
  for (const field of snapshot.request.sections[0]!.fields)
    delete field.domName;
  snapshot.request.sections[0]!.fields.push({
    candidateId: "phone",
    element: "input",
    control: "text",
    visibility: "visible",
  });
  analysis.fields.push({
    candidateId: "phone",
    matchType: "MATCH",
    mappingStatus: "LLM_SUGGESTED",
    valueBinding: {
      type: "DIRECT",
      profileFieldKey: "contact.contact.phoneNumber",
    },
  } as unknown as (typeof analysis.fields)[number]);

  const result = await runAddressAnalysis({
    analysis,
    snapshot,
    adapter: {} as unknown as WorkflowAdapter,
    run: { controller: new AbortController() },
    pageDocument: document,
    profile: createEmptyProfile(),
    repository: { load: async () => createEmptyProfile() },
    addressSearch: vi.fn(),
    onWriteResult: vi.fn(),
    setAddressResult: vi.fn(),
  });

  expect(runKakaoAddress).toHaveBeenCalledOnce();
  expect(result?.fields.map((field) => field.candidateId)).toEqual(["phone"]);
});

it("never leaves a search-only detail address writable without its search", async () => {
  const { result, runAddress } = setup();

  expect((await result)?.fields.map((field) => field.candidateId)).toEqual([
    "other",
  ]);
  expect(runAddress).not.toHaveBeenCalled();
});
