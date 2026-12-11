import { createRef } from "react";
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { expect, it, vi } from "vitest";
import type { PushStateView } from "../../../src/job-postings/push-messages";
import { RolesStep } from "./RolesStep";
import { createPushClient, registeredState } from "./test-support";

function renderStep(state: PushStateView = registeredState) {
  const client = createPushClient(state);
  const track = vi.fn();
  const onBack = vi.fn();
  const onNext = vi.fn();
  render(
    <RolesStep
      client={client}
      track={track}
      heading={createRef<HTMLHeadingElement>()}
      onBack={onBack}
      onNext={onNext}
    />,
  );
  return { client, track, onBack, onNext };
}
const option = (name: string | RegExp) => screen.getByRole("button", { name });
const all = () => option(/모든 직무의 공고 받기/);
const pick = () => option(/직무를 골라 받기/);
const summary = () => screen.getByTestId("role-summary");
// The alert switch is usable once the push state has loaded.
const ready = () =>
  waitFor(() =>
    expect(screen.getByRole("button", { name: "알림 끄기" })).toBeEnabled(),
  );

it("직무 고르기가 먼저 열려 있고 고르지 않으면 전체를 받는다고 알린다", async () => {
  const { client } = renderStep();
  expect(
    screen.getByRole("heading", { level: 1, name: "어떤 공고를 받을까요?" }),
  ).toBeVisible();
  await ready();
  // The picker leads and is open on arrival; nothing chosen means every posting.
  expect(pick()).toHaveAttribute("aria-pressed", "true");
  expect(all()).toHaveAttribute("aria-pressed", "false");
  expect(
    pick().compareDocumentPosition(all()) & Node.DOCUMENT_POSITION_FOLLOWING,
  ).toBeTruthy();
  expect(await screen.findByRole("button", { name: "백엔드" })).toBeVisible();
  expect(pick()).toHaveTextContent("고르지 않으면 모든 공고를 받아요.");
  expect(summary()).toHaveTextContent(
    "고른 직무가 없어요. 이대로 두면 모든 공고를 받아요.",
  );
  expect(client.setRoles).not.toHaveBeenCalled();
  fireEvent.click(all());
  expect(summary()).toHaveTextContent("지금 설정: 모든 공고를 받아요.");
  expect(screen.queryByRole("button", { name: "백엔드" })).toBeNull();
});

it("직무를 골라 받기를 누르면 분류를 불러와 고른 직무를 바로 저장한다", async () => {
  const { client, track } = renderStep();
  await ready();
  fireEvent.click(pick());
  const backend = await screen.findByRole("button", { name: "백엔드" });
  expect(client.categories).toHaveBeenCalledTimes(1);
  expect(summary()).toHaveTextContent(
    "고른 직무가 없어요. 이대로 두면 모든 공고를 받아요.",
  );
  fireEvent.click(backend);
  await waitFor(() =>
    expect(client.setRoles).toHaveBeenCalledWith(["IT.BACKEND"]),
  );
  await waitFor(() => expect(backend).toHaveAttribute("aria-pressed", "true"));
  expect(summary()).toHaveTextContent(
    "고른 1개 직무의 공고만 받아요. 모두 해제하면 모든 공고를 받아요.",
  );
  expect(track).toHaveBeenCalledWith("push_roles_saved", {
    surface: "extension_onboarding",
    role_count: 1,
  });
  fireEvent.click(backend);
  await waitFor(() => expect(client.setRoles).toHaveBeenLastCalledWith([]));
  await waitFor(() =>
    expect(summary()).toHaveTextContent(
      "고른 직무가 없어요. 이대로 두면 모든 공고를 받아요.",
    ),
  );
});

it("대분류마다 맨 앞의 전체로 그 분류의 직무를 한 번에 고르고 해제한다", async () => {
  const { client, track } = renderStep();
  await ready();
  fireEvent.click(pick());
  const all = await screen.findByRole("button", { name: "IT/개발 전체" });
  const group = screen.getByRole("group", { name: "IT/개발" });
  expect(within(group).getAllByRole("button")[0]).toBe(all);
  expect(all).toHaveTextContent("전체");
  expect(all).toHaveAttribute("aria-pressed", "false");
  expect(screen.getByRole("button", { name: "디자인 전체" })).toBeVisible();
  fireEvent.click(all);
  await waitFor(() =>
    expect(client.setRoles).toHaveBeenLastCalledWith([
      "IT.BACKEND",
      "IT.FRONTEND",
    ]),
  );
  await waitFor(() => expect(all).toHaveAttribute("aria-pressed", "true"));
  expect(screen.getByRole("button", { name: "백엔드" })).toHaveAttribute(
    "aria-pressed",
    "true",
  );
  expect(summary()).toHaveTextContent("고른 2개 직무의 공고만 받아요.");
  expect(track).toHaveBeenCalledWith("push_roles_saved", {
    surface: "extension_onboarding",
    role_count: 2,
  });
  fireEvent.click(all);
  await waitFor(() => expect(client.setRoles).toHaveBeenLastCalledWith([]));
  await waitFor(() => expect(all).toHaveAttribute("aria-pressed", "false"));
});

it("분류의 직무를 일부만 고르면 전체가 일부 선택으로 보이고, 누르면 다른 분류 선택은 두고 나머지를 고른다", async () => {
  const { client } = renderStep({
    ...registeredState,
    roles: ["DESIGN.UX_UI", "IT.BACKEND"],
  });
  const all = await screen.findByRole("button", { name: "IT/개발 전체" });
  expect(all).toHaveAttribute("aria-pressed", "mixed");
  expect(screen.getByRole("button", { name: "디자인 전체" })).toHaveAttribute(
    "aria-pressed",
    "true",
  );
  fireEvent.click(all);
  await waitFor(() =>
    expect(client.setRoles).toHaveBeenLastCalledWith([
      "DESIGN.UX_UI",
      "IT.BACKEND",
      "IT.FRONTEND",
    ]),
  );
  await waitFor(() => expect(all).toHaveAttribute("aria-pressed", "true"));
});

it("이미 직무를 골랐으면 골라 받기로 열리고 모든 직무를 누르면 선택을 비운다", async () => {
  const { client } = renderStep({ ...registeredState, roles: ["IT.BACKEND"] });
  const backend = await screen.findByRole("button", { name: "백엔드" });
  expect(pick()).toHaveAttribute("aria-pressed", "true");
  expect(backend).toHaveAttribute("aria-pressed", "true");
  fireEvent.click(all());
  await waitFor(() => expect(client.setRoles).toHaveBeenCalledWith([]));
  await waitFor(() =>
    expect(summary()).toHaveTextContent("지금 설정: 모든 공고를 받아요."),
  );
  expect(screen.queryByRole("button", { name: "백엔드" })).toBeNull();
});

it("직무 분류를 불러오지 못하면 이유와 다시 시도를 보인다", async () => {
  // The picker is open on arrival, so the first request already fails.
  const client = createPushClient(registeredState);
  client.categories.mockResolvedValue({ categories: null, error: "NETWORK" });
  render(
    <RolesStep
      client={client}
      track={vi.fn()}
      heading={createRef<HTMLHeadingElement>()}
      onBack={vi.fn()}
      onNext={vi.fn()}
    />,
  );
  await ready();
  expect(
    await screen.findByText("직무 분류를 불러오지 못했어요"),
  ).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "다시 시도" }));
  await waitFor(() => expect(client.categories).toHaveBeenCalledTimes(2));
});

it("테스트 알림과 켜짐 배지를 두지 않는다", async () => {
  renderStep();
  await ready();
  expect(
    screen.queryByRole("button", { name: "테스트 알림 보내기" }),
  ).toBeNull();
  expect(screen.queryByText("알림 켜짐")).toBeNull();
  expect(screen.queryByText("알림 꺼짐")).toBeNull();
});

it("알림 상태를 확인하지 못하면 배지로 알린다", async () => {
  const client = createPushClient();
  client.state.mockRejectedValue(new Error("offline"));
  render(
    <RolesStep
      client={client}
      track={vi.fn()}
      heading={createRef<HTMLHeadingElement>()}
      onBack={vi.fn()}
      onNext={vi.fn()}
    />,
  );
  expect(await screen.findByText("알림 상태 확인 실패")).toBeVisible();
});

it("알림을 끄고 다시 켤 수 있다", async () => {
  const { client, track } = renderStep();
  await ready();
  fireEvent.click(screen.getByRole("button", { name: "알림 끄기" }));
  await waitFor(() => expect(client.setEnabled).toHaveBeenCalledWith(false));
  expect(await screen.findByText("알림 꺼짐")).toBeVisible();
  expect(track).toHaveBeenCalledWith("push_subscription_disabled", {
    surface: "extension_onboarding",
  });
  fireEvent.click(screen.getByRole("button", { name: "알림 켜기" }));
  await waitFor(() => expect(client.setEnabled).toHaveBeenLastCalledWith(true));
  await ready();
  expect(screen.queryByText("알림 꺼짐")).toBeNull();
  expect(track).toHaveBeenCalledWith("push_subscription_enabled", {
    surface: "extension_onboarding",
  });
});

it("알림이 설치 때 켜졌다고 알리고 테스트 알림은 다음 단계에 있다고 안내한다", async () => {
  renderStep();
  expect(screen.getByText(/설치할 때 새 공고 알림이 켜졌어요/)).toBeVisible();
  expect(
    screen.getByText("다음 단계에서 테스트 알림을 받아 볼 수 있어요."),
  ).toBeVisible();
});

it("Chrome 종료, 절전, 꺼진 알림에 대한 안내를 옆에 둔다", async () => {
  renderStep();
  expect(
    screen.getByRole("img", { name: /직무를 고르면 그 직무의 새 공고만/ }),
  ).toBeVisible();
  expect(
    screen.getByText("Chrome이 완전히 꺼져 있으면 알림이 오지 않아요."),
  ).toBeVisible();
  expect(
    screen.getByText("절전이나 방해 금지 모드에서는 늦거나 막힐 수 있어요."),
  ).toBeVisible();
});

it("이전과 다음으로 단계를 옮긴다", async () => {
  const { onBack, onNext } = renderStep();
  fireEvent.click(screen.getByRole("button", { name: "이전" }));
  fireEvent.click(screen.getByRole("button", { name: "다음" }));
  expect(onBack).toHaveBeenCalledTimes(1);
  expect(onNext).toHaveBeenCalledTimes(1);
});
