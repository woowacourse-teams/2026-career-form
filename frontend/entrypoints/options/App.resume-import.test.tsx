import { fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { createEmptyProfile, type Profile } from "../../src/profile/model";
import type { ProfileRepository } from "../../src/profile/profile-repository";
import { readResumeText } from "../../src/profile/resume-import/resume-file";
import type { ResumeDraftResult } from "../../src/profile/resume-import/resume-import-client";
import { App } from "./App";

function setup() {
  let stored: Profile = createEmptyProfile();
  const repository: ProfileRepository = {
    load: async () => structuredClone(stored),
    save: vi.fn(async (next: Profile) => {
      stored = structuredClone(next);
    }),
    loadLayout: async () => "a",
    saveLayout: async () => {},
  };
  const requestResumeDraft = vi.fn(async (): Promise<ResumeDraftResult> => ({
    ok: true,
    profile: {
      ...createEmptyProfile(),
      personal: { koreanFamilyName: "합", koreanGivenName: "성" },
      contact: { email: "synthetic.options@example.test" },
      education: [],
    } as never,
  }));
  const track = vi.fn();
  render(
    <App
      repository={repository}
      track={track}
      readResumeText={(file) => readResumeText(file, async () => "")}
      requestResumeDraft={requestResumeDraft}
    />,
  );
  return { requestResumeDraft, track, stored: () => stored };
}
const fileInput = () => screen.getByLabelText<HTMLInputElement>("이력서 파일");
const pick = () => screen.getByRole("button", { name: "이력서에서 가져오기" });

afterEach(() => vi.restoreAllMocks());

it("이력서에서 프로필 가져오기를 한 줄 설명과 함께 두고 누르면 OS 파일 창을 연다", async () => {
  const click = vi
    .spyOn(HTMLInputElement.prototype, "click")
    .mockImplementation(() => {});
  setup();
  await screen.findByRole("heading", { name: "프로필 관리" });
  const group = screen.getByRole("region", {
    name: "이력서에서 프로필 가져오기",
  });
  expect(group).toHaveTextContent(
    "PDF, Markdown, TXT 이력서를 읽어 프로필을 채워요.",
  );
  // Above the form, so it needs no scroll.
  const main = screen.getByRole("main");
  expect(main).not.toContainElement(group);
  expect(
    group.compareDocumentPosition(main) & Node.DOCUMENT_POSITION_FOLLOWING,
  ).toBeTruthy();
  expect(fileInput()).toHaveAttribute("tabindex", "-1");
  fireEvent.click(
    within(group).getByRole("button", { name: "이력서에서 가져오기" }),
  );
  expect(click).toHaveBeenCalledOnce();
  expect(click.mock.instances[0]).toBe(fileInput());
});

it("고른 이력서를 확인하고 저장하면 편집 화면에 채워진 값이 보인다", async () => {
  vi.spyOn(HTMLInputElement.prototype, "click").mockImplementation(() => {});
  const state = setup();
  await screen.findByRole("heading", { name: "프로필 관리" });
  fireEvent.click(pick());
  fireEvent.change(fileInput(), {
    target: { files: [new File(["합성 이력서 본문"], "합성.txt")] },
  });
  await screen.findByText("프로필에 가져올 정보");
  expect(state.requestResumeDraft).toHaveBeenCalledOnce();
  expect(
    screen.queryByRole("group", { name: "프로필 레이아웃 선택" }),
  ).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: /프로필에 저장하기/ }));
  expect(
    await screen.findByRole("status", { name: "이력서 가져오기 결과" }),
  ).toHaveTextContent(/이력서에서 \d+개 항목을 프로필에 채웠습니다\./);
  expect(screen.getByRole("textbox", { name: "국문 성" })).toHaveValue("합");
  expect(state.stored().personal).toMatchObject({
    koreanFamilyName: "합",
    koreanGivenName: "성",
  });
  expect(state.track).toHaveBeenCalledWith("resume_import_saved", {
    surface: "options",
  });
});

it("가져오기를 닫으면 편집 화면으로 돌아온다", async () => {
  vi.spyOn(HTMLInputElement.prototype, "click").mockImplementation(() => {});
  const state = setup();
  state.requestResumeDraft.mockImplementation(() => new Promise(() => {}));
  await screen.findByRole("heading", { name: "프로필 관리" });
  fireEvent.click(pick());
  fireEvent.change(fileInput(), {
    target: { files: [new File(["합성 이력서 본문"], "합성.txt")] },
  });
  fireEvent.click(await screen.findByRole("button", { name: "취소" }));
  expect(
    await screen.findByRole("group", { name: "프로필 레이아웃 선택" }),
  ).toBeVisible();
  expect(pick()).toBeVisible();
});
