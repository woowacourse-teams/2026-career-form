import { act, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type {
  AttachmentMeta,
  AttachmentStore,
} from "../../../attachments/model";
import type { Profile } from "../../../profile/model";
import { UNVERIFIED_ATTACH_REASON } from "../../attachments/attach-file";
import {
  fieldBlockReason,
  FILLED_FIELD_REASON,
} from "../../attachments/file-fields";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  entries,
  mountApplication,
  pageShapes,
  type PageOptions,
} from "./application.test-fixtures";
import {
  careerlinkAnalysis,
  careerlinkProfile,
} from "./careerlink.test-fixtures";

/** 브라우저처럼 값을 비우면 고른 파일도 사라진다. */
function setFiles(input: HTMLInputElement, files: File[]) {
  Object.defineProperties(input, {
    files: { configurable: true, value: files },
    value: { configurable: true, set: () => setFiles(input, []) },
  });
}

// jsdom에는 DataTransfer가 없어 파일을 넣는 한 줄만 바꾼다.
const attached = vi.hoisted(() => ({ names: [] as string[] }));
vi.mock("../../attachments/attach-file", async (original) => ({
  ...(await original<typeof import("../../attachments/attach-file")>()),
  attachFile: (input: HTMLInputElement, file: File) => {
    const reason = fieldBlockReason(input);
    if (reason) return { status: "blocked", reason };
    attached.names.push(`${input.name}:${file.name}`);
    setFiles(input, [file]);
    input.dispatchEvent(new Event("change", { bubbles: true }));
    return { status: "attached" };
  },
}));

beforeEach(() => {
  vi.useFakeTimers();
  attached.names = [];
});
afterEach(() => {
  vi.useRealTimers();
  resetHplacePage();
});

function storeOf(name?: string): AttachmentStore {
  const meta: AttachmentMeta = {
    name: name ?? "",
    type: "image/png",
    size: 4,
    updatedAt: "2026-12-01T09:00:00.000Z",
  };
  return {
    list: async () => (name ? { photo: meta } : {}),
    loadFile: async () => new File(["png"], meta.name, { type: meta.type }),
    loadLinks: async () => ({}),
    save: vi.fn(),
    remove: vi.fn(),
    pruneEvidence: vi.fn(),
    saveLink: vi.fn(),
    removeLink: vi.fn(),
  };
}

async function appears<T>(find: () => T | null): Promise<T> {
  for (let step = 0; step < 2000; step++) {
    const found = find();
    if (found) return found;
    await act(async () => void (await vi.advanceTimersByTimeAsync(25)));
  }
  throw new Error("화면에 나타나지 않았습니다");
}
const wait = (ms: number) =>
  act(async () => void (await vi.advanceTimersByTimeAsync(ms)));

function start(
  file: string | undefined,
  personal: NonNullable<PageOptions["personal"]> = ["photo"],
  stored: Profile = careerlinkProfile(),
  prepare: () => void = () => undefined,
) {
  const page = mountApplication(
    { CARR_INFO: pageShapes.datesFirst.CARR_INFO },
    { personal },
  );
  prepare();
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => stored }}
      attachmentStore={storeOf(file)}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => ({
          snapshotId: request.snapshotId,
          mode: "ADAPTER",
          analysisStatus: "COMPLETE",
          preparationPlans: [],
        }),
        analyzeFields: async (request) => careerlinkAnalysis(request),
      }}
    />,
  );
  return page;
}
const result = () => screen.queryByText("기입 결과");
const pendingPhoto = () =>
  screen.queryByRole("button", { name: "사진 필드로 이동" });
const picture = () => document.querySelector("#center-PHOTO img");

it("attaches the stored photo once and drops 사진 from 확인 필요", async () => {
  start("face.png");
  await appears(result);
  await appears(picture);
  await wait(500);

  expect(attached.names).toEqual(["PHOTO:face.png"]);
  expect(pendingPhoto()).toBeNull();
  expect(screen.queryByRole("region", { name: "첨부 파일" })).toBeNull();
});

it("attaches while an entry dialog is open and covers the page", async () => {
  const page = start("face.png", ["photo"], {
    ...careerlinkProfile(),
    careers: [entries.career({ department: "" })],
  });
  fireEvent.click(
    await appears(() => screen.queryByRole("button", { name: "1줄 기입하기" })),
  );
  await appears(picture);
  await wait(500);

  expect(page.dialog()).not.toBeNull();
  expect(document.getElementById("root")).toHaveAttribute("aria-hidden");
  expect(attached.names).toEqual(["PHOTO:face.png"]);
  expect(pendingPhoto()).toBeNull();
});

it("keeps 사진 in 확인 필요 when the page never shows the picture", async () => {
  start("rejected.png");
  await appears(result);
  await wait(30_000);

  expect(attached.names).toEqual(["PHOTO:rejected.png"]);
  expect(screen.getByText(UNVERIFIED_ATTACH_REASON)).toBeVisible();
  expect(pendingPhoto()).not.toBeNull();
});

const retry = () =>
  fireEvent.click(screen.getByRole("button", { name: "사진에 증명사진 첨부" }));

it("attaches again when the user retries after a rejection", async () => {
  start("rejected-once.png");
  await appears(() => screen.queryByText(UNVERIFIED_ATTACH_REASON));
  retry();
  await appears(picture);
  await wait(500);

  expect(attached.names).toHaveLength(2);
  expect(pendingPhoto()).toBeNull();
});

it("does not replace a picture that appeared after the wait", async () => {
  start("late.png");
  await appears(() => screen.queryByText(UNVERIFIED_ATTACH_REASON));
  await appears(picture);
  retry();
  await appears(() => screen.queryByText(FILLED_FIELD_REASON));

  expect(attached.names).toHaveLength(1);
});

it("keeps a file the applicant chose after the rejection", async () => {
  start("rejected.png");
  await appears(() => screen.queryByText(UNVERIFIED_ATTACH_REASON));
  const input = document.querySelector<HTMLInputElement>(
    '#center-PHOTO input[type="file"]',
  )!;
  const own = new File(["own"], "own.png", { type: "image/png" });
  setFiles(input, [own]);
  retry();
  await appears(() => screen.queryByText(FILLED_FIELD_REASON));

  expect(input.files![0]).toBe(own);
  expect(attached.names).toHaveLength(1);
});

it("never replaces a photo the page already shows", async () => {
  start("face.png", ["photo"], undefined, () => {
    document.querySelector('#center-PHOTO [class*="Box-root"]')!.innerHTML =
      '<img src="data:image/png;base64,BB==" alt="">';
  });
  await appears(result);
  await wait(1000);

  expect(attached.names).toEqual([]);
  expect(pendingPhoto()).toBeNull();
});

it("changes nothing without a stored photo", async () => {
  start(undefined);
  await appears(result);
  await wait(1000);

  expect(attached.names).toEqual([]);
  expect(pendingPhoto()).not.toBeNull();
  expect(screen.queryByRole("region", { name: "첨부 파일" })).toBeNull();
});

it("leaves the company form's file input to the user", async () => {
  start("face.png", ["companyForm"]);
  await appears(result);
  await wait(1000);

  expect(attached.names).toEqual([]);
});
