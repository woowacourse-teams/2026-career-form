import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { expect, it, vi } from "vitest";
import type { TrackEvent } from "../../../src/analytics/events";
import type { ProfileRepository } from "../../../src/profile/profile-repository";
import { OnboardingFlow } from "./OnboardingFlow";
import {
  createStepStore,
  ONBOARDING_STEP_KEY,
  type OnboardingStep,
  type StepStore,
} from "./steps";
import {
  createPushClient,
  createRepository,
  createStepMemory,
} from "./test-support";

function renderFlow(
  options: {
    repository?: ProfileRepository;
    step?: OnboardingStep;
    stepStore?: StepStore;
    track?: TrackEvent;
  } = {},
) {
  const repository = options.repository ?? createRepository();
  // Most cases start past the privacy step; `step: undefined` is a first install.
  const steps = createStepMemory("step" in options ? options.step : "name");
  const track = options.track ?? vi.fn();
  const onOpenProfile = vi.fn();
  const onOpenPostings = vi.fn();
  render(
    <OnboardingFlow
      repository={repository}
      pushClient={createPushClient()}
      track={track}
      stepStore={options.stepStore ?? steps.store}
      onOpenProfile={onOpenProfile}
      onOpenPostings={onOpenPostings}
    />,
  );
  return {
    repository,
    steps,
    track,
    onOpenProfile,
    onOpenPostings,
  };
}
const rail = () => screen.getByRole("navigation", { name: "진행 상황" });
const current = () =>
  within(rail())
    .getAllByRole("listitem")
    .find((item) => item.getAttribute("aria-current") === "step");

it("처음 설치하면 개인정보 안내부터 보이고 다음을 누르면 이름 입력으로 간다", async () => {
  const { steps, track } = renderFlow({ step: undefined });
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "내 정보가 어디에 있는지 먼저 알려드려요",
    }),
  ).toBeVisible();
  expect(current()).toHaveTextContent("개인정보");
  expect(within(rail()).getByText("1 / 6")).toBeInTheDocument();
  expect(track).toHaveBeenCalledWith("onboarding_step_viewed", {
    surface: "extension_onboarding",
    step: "privacy",
  });
  expect(screen.queryByRole("button", { name: "이전" })).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  expect(await screen.findByLabelText("성")).toBeVisible();
  expect(steps.written).toEqual(["name"]);
});

it("이름 입력 단계에서 여섯 단계를 진행 바에 보인다", async () => {
  renderFlow();
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "이름부터 알려 주세요",
    }),
  ).toBeVisible();
  expect(
    within(rail())
      .getAllByRole("listitem")
      .map((item) => item.textContent),
  ).toEqual(
    ["이름", "3이메일", "4직무 선택", "5알림 안내", "6사용법"].flatMap(
      (label, index) => (index === 0 ? ["개인정보", "2이름"] : [label]),
    ),
  );
  expect(current()).toHaveTextContent("이름");
  expect(within(rail()).getByText("2 / 6")).toBeInTheDocument();
  expect(screen.queryByText("등록 묶음")).toBeNull();
  expect(screen.queryByText("설치 완료")).toBeNull();
});

it("아래 이동 버튼은 늘 다음이고 칸이 비면 카드 안에 건너뛰는 링크가 보인다", async () => {
  renderFlow();
  const family = await screen.findByLabelText("성");
  expect(family).toHaveAttribute("placeholder", "예: 홍");
  expect(screen.getByLabelText("이름")).toHaveAttribute(
    "placeholder",
    "예: 길동",
  );
  const bar = document.querySelector<HTMLElement>("[data-step-bar]")!;
  const skip = () =>
    screen.queryByRole("button", { name: "나중에 입력할게요" });
  expect(within(bar).getByRole("button", { name: "다음" })).toBeVisible();
  expect(screen.queryByRole("button", { name: "건너뛰기" })).toBeNull();
  expect(skip()).toBeVisible();
  expect(bar).not.toContainElement(skip());
  fireEvent.change(family, { target: { value: "김" } });
  expect(within(bar).getByRole("button", { name: "다음" })).toBeVisible();
  expect(skip()).toBeNull();
  fireEvent.change(family, { target: { value: "" } });
  fireEvent.click(skip()!);
  expect(await screen.findByLabelText("이메일")).toBeVisible();
});

it("이름 단계는 이력서 가져오기를 카드 밖 안내에서 그림과 함께 설명한다", async () => {
  renderFlow();
  await screen.findByLabelText("성");
  const guide = screen.getByRole("complementary", { name: "이력서로 채우기" });
  expect(
    within(guide).getByRole("img", {
      name: /이력서 파일을 고르면 프로필 칸이 채워지는/,
    }),
  ).toBeVisible();
  expect(guide).toHaveTextContent("PDF, Markdown, TXT");
  expect(guide).toHaveTextContent("스캔한 PDF는 가져올 수 없어요");
  expect(
    within(guide).getByRole("button", { name: "이력서 파일로 가져오기" }),
  ).toBeVisible();
  expect(screen.queryByText("또는")).toBeNull();
  expect(screen.queryByText(/입력은 이름과 이메일뿐/)).toBeNull();
});

it("이메일 단계는 적은 값이 지원서 칸에 들어가는 그림을 보인다", async () => {
  renderFlow({ step: "email" });
  fireEvent.change(await screen.findByLabelText("이메일"), {
    target: { value: "sky@example.test" },
  });
  const guide = screen.getByRole("complementary", { name: "입력 안내" });
  expect(
    within(guide).getByRole("img", { name: /자동 기입을 누르면/ }),
  ).toBeVisible();
  expect(screen.queryByText("지원서에서는 이렇게 들어가요")).toBeNull();
});

it("이름과 이메일 단계에 저장 상태와 자동 저장 안내를 보이지 않는다", async () => {
  renderFlow();
  const family = await screen.findByLabelText("성");
  expect(screen.queryByText(/자동 저장돼요/)).toBeNull();
  fireEvent.change(family, { target: { value: "김" } });
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  await screen.findByLabelText("이메일");
  expect(screen.queryByText("저장됨")).toBeNull();
  expect(screen.queryByText(/자동 저장돼요/)).toBeNull();
});

it("이름과 이메일을 기존 프로필 저장 형식으로 저장하고 직무 선택으로 넘어간다", async () => {
  const { repository, steps } = renderFlow();
  fireEvent.change(await screen.findByLabelText("성"), {
    target: { value: "김" },
  });
  fireEvent.change(screen.getByLabelText("이름"), {
    target: { value: "하늘" },
  });
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  const email = await screen.findByLabelText("이메일");
  expect(current()).toHaveTextContent("이메일");
  expect(
    screen.getByRole("button", { name: "나중에 입력할게요" }),
  ).toBeVisible();
  fireEvent.change(email, { target: { value: "haneul@example.com" } });
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  await waitFor(() => expect(current()).toHaveTextContent("직무 선택"));
  const saved = await repository.load();
  expect(saved.personal.koreanFamilyName).toBe("김");
  expect(saved.personal.koreanGivenName).toBe("하늘");
  expect(saved.contact.email).toBe("haneul@example.com");
  expect(steps.written).toEqual(["email", "roles"]);
});

it("이전 버튼으로 앞 단계로 돌아간다", async () => {
  renderFlow({ step: "email" });
  await screen.findByLabelText("이메일");
  fireEvent.click(screen.getByRole("button", { name: "이전" }));
  expect(await screen.findByLabelText("성")).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "이전" }));
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "내 정보가 어디에 있는지 먼저 알려드려요",
    }),
  ).toBeVisible();
});

it("저장해 둔 단계에서 다시 시작한다", async () => {
  renderFlow({ step: "alerts" });
  await waitFor(() => expect(current()).toHaveTextContent("알림 안내"));
  expect(screen.queryByLabelText("성")).toBeNull();
  expect(within(rail()).getByText("5 / 6")).toBeInTheDocument();
});

it("단계에 들어갈 때마다 단계 이름을 기록한다", async () => {
  const track = vi.fn();
  renderFlow({ track });
  await screen.findByLabelText("성");
  expect(track).toHaveBeenCalledWith("onboarding_step_viewed", {
    surface: "extension_onboarding",
    step: "name",
  });
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  await screen.findByLabelText("이메일");
  expect(track).toHaveBeenCalledWith("onboarding_step_viewed", {
    surface: "extension_onboarding",
    step: "email",
  });
});

it("머리글에 전체 프로필 편집 버튼을 두지 않는다", async () => {
  renderFlow();
  await screen.findByLabelText("성");
  expect(screen.queryByRole("button", { name: "전체 프로필 편집" })).toBeNull();
  expect(within(screen.getByRole("banner")).queryByRole("button")).toBeNull();
});

it("진행 바의 단계를 누르면 입력을 저장한 뒤 그 단계로 간다", async () => {
  const { repository, steps, track } = renderFlow();
  fireEvent.change(await screen.findByLabelText("성"), {
    target: { value: "김" },
  });
  fireEvent.click(screen.getByRole("button", { name: "5단계 알림 안내" }));
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "새 공고가 뜨면 알려드려요",
    }),
  ).toBeVisible();
  expect(current()).toHaveTextContent("알림 안내");
  expect((await repository.load()).personal.koreanFamilyName).toBe("김");
  expect(steps.written).toEqual(["alerts"]);
  fireEvent.click(screen.getByRole("button", { name: "2단계 이름, 완료" }));
  expect(await screen.findByLabelText("성")).toHaveValue("김");
  expect(track).not.toHaveBeenCalledWith("onboarding_completed", {
    surface: "extension_onboarding",
  });
  fireEvent.click(screen.getByRole("button", { name: "6단계 사용법" }));
  await screen.findByRole("heading", {
    level: 1,
    name: "이제 지원서에서 써 보세요",
  });
  expect(track).toHaveBeenCalledWith("onboarding_completed", {
    surface: "extension_onboarding",
  });
});

it("프로필을 불러오지 못하면 알리고 입력 칸을 보이지 않는다", async () => {
  const repository = createRepository();
  repository.load = async () => {
    throw new Error("storage");
  };
  renderFlow({ repository });
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "프로필을 불러오지 못했어요",
  );
  expect(screen.queryByLabelText("성")).toBeNull();
});

it("이메일 다음은 직무 선택, 그다음은 알림 안내로 이어진다", async () => {
  renderFlow({ step: "email" });
  await screen.findByLabelText("이메일");
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "어떤 공고를 받을까요?",
    }),
  ).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "새 공고가 뜨면 알려드려요",
    }),
  ).toBeVisible();
  expect(current()).toHaveTextContent("알림 안내");
});

it("알림 안내를 마치면 사용법으로 가며 완료를 기록한다", async () => {
  const { steps, track } = renderFlow({ step: "alerts" });
  for (const title of [
    "새 공고가 뜨면 알려드려요",
    "마감 전에 다시 알려드려요",
    "지원을 마치면 알림이 멈춰요",
  ]) {
    await screen.findByRole("heading", { level: 1, name: title });
    fireEvent.click(screen.getByRole("button", { name: "다음" }));
  }
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "이제 지원서에서 써 보세요",
    }),
  ).toBeVisible();
  expect(steps.written).toEqual(["usage"]);
  expect(track).toHaveBeenCalledWith("onboarding_completed", {
    surface: "extension_onboarding",
  });
});

it("없어진 Greeting 단계에 머물던 사용자는 사용법에서 이어 간다", async () => {
  const stored: Record<string, unknown> = {
    [ONBOARDING_STEP_KEY]: "greeting",
  };
  renderFlow({
    stepStore: createStepStore({
      get: async (key) => ({ [key]: stored[key] }),
      set: async (items) => {
        Object.assign(stored, items);
      },
    }),
  });
  expect(
    await screen.findByRole("heading", {
      level: 1,
      name: "이제 지원서에서 써 보세요",
    }),
  ).toBeVisible();
  expect(current()).toHaveTextContent("사용법");
  expect(within(rail()).getByText("6 / 6")).toBeInTheDocument();
});

// The bar is pinned by CSS (measured in a real browser); here every step must
// put its moves in that one bar, and steps 1 and 2 keep 다음 in their form.
it("모든 단계가 이전과 다음을 화면 아래의 같은 이동 막대에 둔다", async () => {
  renderFlow();
  const bar = () => {
    const bars = document.querySelectorAll<HTMLElement>("[data-step-bar]");
    expect(bars).toHaveLength(1);
    return bars[0];
  };
  const moves = () =>
    within(bar())
      .getAllByRole("button")
      .map((button) => button.textContent);
  const press = (name: string) =>
    fireEvent.click(within(bar()).getByRole("button", { name }));
  const reach = (name: string) =>
    screen.findByRole("heading", { level: 1, name });

  await screen.findByLabelText("성");
  expect(bar()).toHaveAccessibleName("단계 이동");
  expect(moves()).toEqual(["이전", "다음"]);
  expect(
    within(bar()).getByRole<HTMLButtonElement>("button", { name: "다음" }).form,
  ).not.toBeNull();
  press("다음");
  await screen.findByLabelText("이메일");
  expect(moves()).toEqual(["이전", "다음"]);
  press("다음");
  await reach("어떤 공고를 받을까요?");
  expect(moves()).toEqual(["이전", "다음"]);
  press("다음");
  for (const title of [
    "새 공고가 뜨면 알려드려요",
    "마감 전에 다시 알려드려요",
    "지원을 마치면 알림이 멈춰요",
  ]) {
    await reach(title);
    expect(moves()).toEqual(["이전", "다음"]);
    press("다음");
  }
  await reach("이제 지원서에서 써 보세요");
  expect(bar()).toHaveAccessibleName("다음에 할 일");
  expect(moves()).toEqual([
    "이전",
    "지금 채용 중인 회사 보기",
    "전체 프로필 입력하기",
  ]);
});

it("사용법 단계의 버튼이 전체 프로필과 진행 중인 회사(새 공고 탭)를 열고 단계형 추가 등록은 열지 않는다", async () => {
  const { onOpenProfile, onOpenPostings } = renderFlow({ step: "usage" });
  await screen.findByRole("heading", {
    level: 1,
    name: "이제 지원서에서 써 보세요",
  });
  expect(
    screen.queryByRole("button", { name: "추가 정보 더 등록하기" }),
  ).toBeNull();
  fireEvent.click(
    screen.getByRole("button", {
      name: "지금 채용 중인 회사 보기",
    }),
  );
  await waitFor(() => expect(onOpenPostings).toHaveBeenCalledTimes(1));
  fireEvent.click(screen.getByRole("button", { name: "전체 프로필 입력하기" }));
  await waitFor(() => expect(onOpenProfile).toHaveBeenCalledTimes(1));
  expect(screen.queryByText("추가 정보 등록")).toBeNull();
});

it("이동 막대는 화면에 떠 있지 않고 단계 카드의 마지막 줄이다", async () => {
  renderFlow();
  await screen.findByLabelText("성");
  const bar = document.querySelector<HTMLElement>("[data-step-bar]")!;
  // Beside the question and its picture, as the card's own row.
  expect(bar.parentElement).toContainElement(screen.getByLabelText("성"));
  expect(bar.parentElement).toContainElement(
    screen.getByRole("complementary", { name: "이력서로 채우기" }),
  );
  expect(bar.closest("form")).toBeNull();
  // Enter in a field still moves on.
  fireEvent.submit(screen.getByLabelText("성").closest("form")!);
  expect(await screen.findByLabelText("이메일")).toBeVisible();
});
