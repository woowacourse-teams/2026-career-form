import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { createEmptyProfile, type Profile } from "../../../src/profile/model";
import { readResumeText } from "../../../src/profile/resume-import/resume-file";
import type { ResumeDraftResult } from "../../../src/profile/resume-import/resume-import-client";
import { OnboardingFlow } from "./OnboardingFlow";
import {
  createPushClient,
  createRepository,
  createStepMemory,
} from "./test-support";

const surface = "extension_onboarding";
const draft = {
  ...createEmptyProfile(),
  personal: { koreanFamilyName: "합", koreanGivenName: "성" },
  contact: { email: "synthetic.onboarding@example.test" },
} as unknown as Profile;

async function setup(profile = draft) {
  const repository = createRepository();
  const send = vi.fn(async (): Promise<ResumeDraftResult> => ({
    ok: true,
    profile: profile as never,
  }));
  const track = vi.fn();
  const steps = createStepMemory("resume");
  render(
    <OnboardingFlow
      repository={repository}
      pushClient={createPushClient()}
      track={track}
      stepStore={steps.store}
      onOpenProfile={() => {}}
      onOpenTrial={() => {}}
      onOpenPostings={() => {}}
      onOpenAlerts={() => {}}
      readResumeText={(file) => readResumeText(file, async () => "")}
      requestResumeDraft={send}
    />,
  );
  await title("이력서를 넣어 주세요");
  return { repository, send, track, steps };
}
const title = (name: string | RegExp) =>
  screen.findByRole("heading", { level: 1, name });
const press = (name: string) =>
  fireEvent.click(screen.getByRole("button", { name }));
const choose = (name: string, text = "합성 이력서 본문") =>
  fireEvent.change(screen.getByLabelText("이력서 파일 선택"), {
    target: { files: [new File([text], name)] },
  });

beforeEach(() => {
  vi.spyOn(HTMLInputElement.prototype, "click").mockImplementation(() => {});
});
afterEach(() => vi.restoreAllMocks());

it("파일을 고르면 이름만 보이고 다음을 눌러야 글자를 보낸다", async () => {
  const { send, repository, steps, track } = await setup();
  expect(screen.getByRole("button", { name: "다음" })).toBeDisabled();
  press("파일 고르기");
  expect(HTMLInputElement.prototype.click).toHaveBeenCalledOnce();
  choose("합성.txt");
  expect(await screen.findByText("합성.txt")).toBeVisible();
  expect(send).not.toHaveBeenCalled();
  press("다음");
  await title("3개 찾았어요");
  expect(send).toHaveBeenCalledExactlyOnceWith("합성 이력서 본문");
  press("프로필에 저장");
  expect(await title("프로필이 준비됐어요")).toBeVisible();
  expect(await repository.load()).toMatchObject({
    personal: draft.personal,
    contact: draft.contact,
  });
  expect(steps.written.at(-1)).toBe("done");
  expect(track).toHaveBeenCalledWith("resume_import_saved", { surface });
  expect(track).toHaveBeenCalledWith("onboarding_completed", { surface });
  expect(JSON.stringify(track.mock.calls)).not.toContain("합성");
});

it("끌어다 놓은 파일도 고른 파일과 같이 다룬다", async () => {
  await setup();
  fireEvent.drop(screen.getByTestId("resume-drop"), {
    dataTransfer: { files: [new File(["본문"], "끌어온.md")] },
  });
  expect(await screen.findByText("끌어온.md")).toBeVisible();
  expect(screen.getByRole("button", { name: "다음" })).toBeEnabled();
});

it("붙여넣은 글을 파일과 같은 확인 화면으로 보낸다", async () => {
  const { send } = await setup();
  press("글 붙여넣기");
  await title("글을 붙여넣어 주세요");
  const next = () => screen.getByRole("button", { name: "프로필 만들기" });
  const text = (value: string) =>
    fireEvent.change(screen.getByLabelText("마크다운도, 일반 글도 괜찮아요"), {
      target: { value },
    });
  expect(next()).toBeDisabled();
  text("가".repeat(20_001));
  expect(screen.getByRole("alert")).toHaveTextContent("20,000자까지");
  expect(next()).toBeDisabled();
  text("# 합성\n- 본문");
  fireEvent.click(next());
  await title("3개 찾았어요");
  expect(send).toHaveBeenCalledExactlyOnceWith("# 합성\n- 본문");
  press("이전");
  await title("글을 붙여넣어 주세요");
  expect(screen.getByLabelText("마크다운도, 일반 글도 괜찮아요")).toHaveValue(
    "# 합성\n- 본문",
  );
  expect(send).toHaveBeenCalledOnce();
});

it("이력서에 없는 휴대전화와 생년월일을 적으면 함께 저장한다", async () => {
  const { repository } = await setup();
  choose("합성.txt");
  press("다음");
  await title("3개 찾았어요");
  // The draft has an email, so only the two gaps are asked for.
  expect(screen.queryByRole("button", { name: "이메일 입력" })).toBeNull();
  press("휴대전화 입력");
  fireEvent.change(screen.getByLabelText("휴대전화"), {
    target: { value: "010-1234-5678" },
  });
  press("생년월일 입력");
  fireEvent.change(screen.getByLabelText("생년월일"), {
    target: { value: "2000-02-23" },
  });
  press("프로필에 저장");
  await title("프로필이 준비됐어요");
  const saved = await repository.load();
  expect(saved.contact.phoneNumber).toBe("01012345678");
  expect(saved.personal.birthDate).toBe("2000-02-23");
});

it("찾은 정보가 없어도 적은 값은 저장할 수 있다", async () => {
  const { repository } = await setup(createEmptyProfile());
  choose("합성.txt");
  press("다음");
  await title("찾은 정보가 없어요");
  const save = () => screen.getByRole("button", { name: "프로필에 저장" });
  expect(save()).toBeDisabled();
  press("이메일 입력");
  fireEvent.change(screen.getByLabelText("이메일"), {
    target: { value: "typed@example.test" },
  });
  fireEvent.click(save());
  await title("프로필이 준비됐어요");
  expect((await repository.load()).contact.email).toBe("typed@example.test");
});

it.each([
  ["이력서.hwp", "본문", "PDF로 저장해서 넣어도 돼요"],
  ["스캔.pdf", "본문", "글자를 선택할 수 있는 PDF만 읽을 수 있어요"],
  ["빈글.txt", "  ", "글자가 없는 파일이에요"],
])(
  "읽을 수 없는 %s는 보내지 않고 이유를 알린다",
  async (name, text, reason) => {
    const { send, track } = await setup();
    choose(name, text);
    // A type that can never be read is answered without 다음.
    if (!name.endsWith(".hwp")) press("다음");
    await title("이 파일은 읽을 수 없어요");
    expect(screen.getByText(name)).toBeVisible();
    expect(screen.getByText(reason)).toBeVisible();
    expect(send).not.toHaveBeenCalled();
    expect(track).toHaveBeenCalledWith("resume_import_failed", { surface });
    press("글 붙여넣기");
    expect(await title("글을 붙여넣어 주세요")).toBeVisible();
  },
);

it("변환에 실패하면 다시 시도할 수 있고 이전으로 돌아갈 수 있다", async () => {
  const { send } = await setup();
  send.mockResolvedValueOnce({ ok: false, code: "UNAVAILABLE" });
  choose("합성.txt");
  press("다음");
  await screen.findByText("초안을 만들지 못했어요");
  press("다시 시도");
  await title("3개 찾았어요");
  expect(send).toHaveBeenCalledTimes(2);
  press("이전");
  await title("이력서를 넣어 주세요");
  await waitFor(() => expect(screen.getByText("합성.txt")).toBeVisible());
});
