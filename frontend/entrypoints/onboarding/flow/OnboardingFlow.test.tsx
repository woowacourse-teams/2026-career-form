import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { createEmptyProfile } from "../../../src/profile/model";
import type { ProfileRepository } from "../../../src/profile/profile-repository";
import { OnboardingFlow } from "./OnboardingFlow";
import type { OnboardingStep } from "./steps";
import {
  createPushClient,
  createRepository,
  createStepMemory,
  registeredState,
} from "./test-support";

const surface = "extension_onboarding";

function renderFlow({
  step,
  repository = createRepository(),
  pushClient = createPushClient(),
}: {
  step?: OnboardingStep;
  repository?: ProfileRepository;
  pushClient?: ReturnType<typeof createPushClient>;
} = {}) {
  const steps = createStepMemory(step);
  const track = vi.fn();
  const open = {
    onOpenProfile: vi.fn(),
    onOpenTrial: vi.fn(),
    onOpenPostings: vi.fn(),
    onOpenAlerts: vi.fn(),
  };
  render(
    <OnboardingFlow
      repository={repository}
      pushClient={pushClient}
      track={track}
      stepStore={steps.store}
      {...open}
    />,
  );
  return { repository, steps, track, open };
}
const title = (name: string | RegExp) =>
  screen.findByRole("heading", { level: 1, name });
const press = (name: string) =>
  fireEvent.click(screen.getByRole("button", { name }));
const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const rail = () =>
  within(screen.getByRole("navigation", { name: "진행 상황" }));
const railStates = () =>
  rail()
    .getAllByRole("listitem")
    .map((item) => item.dataset.state);
function savedProfile() {
  const profile = createEmptyProfile();
  profile.personal = { koreanFamilyName: "김", koreanGivenName: "하늘" };
  return profile;
}

it("처음 설치하면 인사와 이력서 질문을 보이고 첫 단계를 기록한다", async () => {
  const { track } = renderFlow();
  expect(await title("안녕하세요, Career Form이에요")).toBeVisible();
  expect(
    screen.getByRole("group", { name: /자동 기입을 누르면 칸이 채워지는/ }),
  ).toBeVisible();
  expect(
    screen.getByRole("button", { name: "네, 이력서로 채울게요" }),
  ).toBeVisible();
  expect(
    screen.getByRole("button", { name: "아니요, 직접 입력할게요" }),
  ).toBeVisible();
  expect(rail().getByText("1 / 4")).toBeInTheDocument();
  await waitFor(() =>
    expect(track).toHaveBeenCalledWith("onboarding_step_viewed", {
      surface,
      step: "intro",
    }),
  );
});

it("직접 입력한 다섯 항목을 프로필에 저장하고 완료를 기록한다", async () => {
  const { repository, steps, track } = renderFlow();
  await title("안녕하세요, Career Form이에요");
  press("아니요, 직접 입력할게요");
  await title("5칸만 채워 주세요");
  expect(rail().getByText("2 / 3")).toBeInTheDocument();
  type("성", "남궁");
  type("이름", "하늘");
  type("휴대전화", "010-1234-5678");
  type("이메일", "sky@example.test");
  type("생년월일", "2000-02-23");
  fireEvent.change(screen.getByRole("combobox", { name: "최종 학교" }), {
    target: { value: "한빛대학교" },
  });
  press("저장");
  expect(await title("프로필이 준비됐어요")).toBeVisible();
  const saved = await repository.load();
  expect(saved.personal).toEqual({
    koreanFamilyName: "남궁",
    koreanGivenName: "하늘",
    birthDate: "2000-02-23",
  });
  expect(saved.contact).toMatchObject({
    phoneNumber: "01012345678",
    email: "sky@example.test",
  });
  expect(saved.education).toEqual([
    expect.objectContaining({
      sectionId: "university",
      values: { schoolName: "한빛대학교" },
    }),
  ]);
  expect(steps.written).toEqual(["manual", "done"]);
  expect(track).toHaveBeenCalledWith("onboarding_completed", { surface });
  expect(railStates()).toEqual(["done", "done", "now"]);
});

it("학교를 찾다가 Enter를 눌러도 폼을 저장하지 않는다", async () => {
  renderFlow({ step: "manual" });
  await title("5칸만 채워 주세요");
  const school = screen.getByRole("combobox", { name: "최종 학교" });
  // A prevented Enter is what keeps the browser from submitting the form.
  expect(fireEvent.keyDown(school, { key: "Enter" })).toBe(false);
  expect(fireEvent.keyDown(screen.getByLabelText("성"), { key: "Enter" })).toBe(
    true,
  );
});

it("학교 구분을 바꾸면 그 구분의 학력에 저장하고 기존 학력은 남긴다", async () => {
  const profile = savedProfile();
  profile.education = [
    { id: "u", sectionId: "university", values: { schoolName: "가대학교" } },
  ];
  const { repository } = renderFlow({
    step: "manual",
    repository: createRepository(profile),
  });
  await title("5칸만 채워 주세요");
  const school = () => screen.getByRole("combobox", { name: "최종 학교" });
  expect(school()).toHaveValue("가대학교");
  fireEvent.change(screen.getByRole("combobox", { name: "학교 구분" }), {
    target: { value: "graduateSchool" },
  });
  expect(school()).toHaveValue("");
  fireEvent.change(school(), { target: { value: "나대학원" } });
  press("저장");
  await title("프로필이 준비됐어요");
  expect(
    (await repository.load()).education.map(({ sectionId, values }) => [
      sectionId,
      values.schoolName,
    ]),
  ).toEqual([
    ["university", "가대학교"],
    ["graduateSchool", "나대학원"],
  ]);
});

it("건너뛰면 준비됐다고 하지 않고 완료로 세지 않는다", async () => {
  const { steps, track } = renderFlow({ step: "resume" });
  await title("이력서를 넣어 주세요");
  press("건너뛰기");
  expect(await title("나중에 채워도 돼요")).toBeVisible();
  expect(railStates()).toEqual(["done", "missed", "missed", "now"]);
  expect(steps.written).toEqual(["skipped"]);
  await waitFor(() =>
    expect(track).toHaveBeenCalledWith("onboarding_step_viewed", {
      surface,
      step: "skipped",
    }),
  );
  expect(track).not.toHaveBeenCalledWith("onboarding_completed", { surface });
  press("5칸만 입력하기");
  expect(await title("5칸만 채워 주세요")).toBeVisible();
});

it("아무것도 적지 않고 저장하면 건너뛴 것과 같다", async () => {
  const { steps } = renderFlow({ step: "manual" });
  await title("5칸만 채워 주세요");
  press("저장");
  expect(await title("나중에 채워도 돼요")).toBeVisible();
  expect(steps.written).toEqual(["skipped"]);
});

it("입력 화면마다 이전과 건너뛰기를 같은 이동 줄에 둔다", async () => {
  renderFlow({ step: "resume" });
  const moves = () =>
    within(screen.getByRole("group", { name: "단계 이동" }))
      .getAllByRole("button")
      .map((button) => button.textContent);
  await title("이력서를 넣어 주세요");
  expect(moves()).toEqual(["이전", "건너뛰기", "다음"]);
  press("글 붙여넣기");
  await title("글을 붙여넣어 주세요");
  expect(moves()).toEqual(["이전", "건너뛰기", "프로필 만들기"]);
  press("이전");
  await title("이력서를 넣어 주세요");
  press("이전");
  await title("안녕하세요, Career Form이에요");
  press("아니요, 직접 입력할게요");
  await title("5칸만 채워 주세요");
  expect(moves()).toEqual(["이전", "건너뛰기", "저장"]);
});

it("저장 후 화면에서 체험, 채용 공고, 알림 설정, 전체 프로필을 연다", async () => {
  const { open } = renderFlow({
    step: "done",
    repository: createRepository(savedProfile()),
  });
  await title("프로필이 준비됐어요");
  press("예시 지원서로 체험하기");
  expect(open.onOpenTrial).toHaveBeenCalledOnce();
  press("채용 중인 회사 보기");
  expect(open.onOpenPostings).toHaveBeenCalledOnce();
  press("프로필 더 채우기");
  expect(open.onOpenProfile).toHaveBeenCalledOnce();
  fireEvent.click(await screen.findByRole("button", { name: "직무 고르기" }));
  expect(open.onOpenAlerts).toHaveBeenCalledOnce();
});

it("새 공고 알림이 꺼져 있으면 켜져 있다고 말하지 않는다", async () => {
  const pushClient = createPushClient({ ...registeredState, enabled: false });
  renderFlow({
    step: "done",
    repository: createRepository(savedProfile()),
    pushClient,
  });
  await title("프로필이 준비됐어요");
  await waitFor(() => expect(pushClient.state).toHaveBeenCalled());
  expect(screen.queryByText(/알림이 켜져 있어요/)).toBeNull();
});

it("저장된 프로필이 없으면 저장 후 위치로 다시 열어도 준비됐다고 하지 않는다", async () => {
  renderFlow({ step: "done" });
  expect(await title("나중에 채워도 돼요")).toBeVisible();
});

it("반복 장면을 일시정지하고 다시 재생할 수 있다", async () => {
  renderFlow({ step: "paste" });
  await title("글을 붙여넣어 주세요");
  press("일시정지");
  press("계속 재생");
  expect(screen.getByRole("button", { name: "일시정지" })).toBeVisible();
});

it("프로필을 불러오지 못하면 알리고 입력 칸을 보이지 않는다", async () => {
  const repository = createRepository();
  repository.load = async () => {
    throw new Error("storage");
  };
  renderFlow({ repository, step: "manual" });
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "프로필을 불러오지 못했어요",
  );
  expect(screen.queryByLabelText("성")).toBeNull();
});
