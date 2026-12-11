import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { createEmptyProfile } from "../../src/profile/model";
import type { ProfileRepository } from "../../src/profile/profile-repository";
import { App } from "./App";

const close = () => screen.getByRole("button", { name: "닫기" });
/** Waits for the profile, which settles after the shortcut read has been answered. */
const profileLoaded = () => {
  fireEvent.click(screen.getByRole("tab", { name: "내 정보" }));
  return screen.findByText("copy@example.com");
};

function repository(): ProfileRepository {
  const profile = createEmptyProfile();
  profile.contact.email = "copy@example.com";
  return {
    load: vi.fn(async () => profile),
    save: vi.fn(async () => undefined),
    loadLayout: vi.fn(async () => "a" as const),
    saveLayout: vi.fn(async () => undefined),
  };
}

describe("panel header", () => {
  it("로고 옆에 서비스 이름을 보인다", async () => {
    render(<App repository={repository()} />);
    const name = screen.getByText("Career Form");
    expect(name.closest("header")).not.toBeNull();
    expect(name.previousElementSibling?.tagName).toBe("IMG");
    await profileLoaded();
  });

  it("설정 버튼은 메뉴 없이 바로 프로필 관리를 연다", async () => {
    const openOptions = vi.fn(async () => undefined);
    render(<App repository={repository()} openOptions={openOptions} />);
    const manage = screen.getByRole("button", { name: "프로필 관리" });
    expect(manage).not.toHaveAttribute("aria-expanded");
    fireEvent.click(manage);
    await waitFor(() => expect(openOptions).toHaveBeenCalledOnce());
    expect(screen.queryByRole("button", { name: "설정" })).toBeNull();
    expect(
      screen.queryByRole("button", { name: "프로필 가져오기" }),
    ).toBeNull();
    expect(screen.queryByLabelText("이력서 파일 선택")).toBeNull();
  });

  it("프로필 관리를 열지 못하면 알린다", async () => {
    render(
      <App
        repository={repository()}
        openOptions={async () => {
          throw new Error("blocked");
        }}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "프로필 관리" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "프로필 관리 화면을 열지 못했습니다. 다시 시도해 주세요.",
    );
  });
});

describe("panel shortcut hint", () => {
  it("현재 할당된 패널 단축키를 닫기 버튼의 도움말에 보여 준다", async () => {
    render(
      <App
        repository={repository()}
        readPanelShortcut={async () => "Alt+Shift+C"}
      />,
    );
    await waitFor(() =>
      expect(close()).toHaveAttribute(
        "title",
        "닫기 · Alt+Shift+C로 열고 닫을 수 있어요",
      ),
    );
    expect(close()).toHaveAccessibleName("닫기");
  });

  it("단축키가 없으면 지정 위치를 안내한다", async () => {
    render(
      <App repository={repository()} readPanelShortcut={async () => ""} />,
    );
    await waitFor(() =>
      expect(close()).toHaveAttribute(
        "title",
        "닫기 · 단축키 없음: chrome://extensions/shortcuts",
      ),
    );
  });

  it("단축키를 읽지 못하면 처리되지 않은 거부 없이 도움말을 닫기로 둔다", async () => {
    const readPanelShortcut = vi.fn(async () => {
      throw new Error("background unavailable");
    });
    render(
      <App repository={repository()} readPanelShortcut={readPanelShortcut} />,
    );
    await profileLoaded();
    expect(readPanelShortcut).toHaveBeenCalled();
    expect(close()).toHaveAttribute("title", "닫기");
  });

  it("단축키 값을 알 수 없거나 읽기 함수가 없으면 도움말을 닫기로 둔다", async () => {
    const { unmount } = render(
      <App
        repository={repository()}
        readPanelShortcut={async () => undefined}
      />,
    );
    await profileLoaded();
    expect(close()).toHaveAttribute("title", "닫기");
    unmount();

    render(<App repository={repository()} />);
    await profileLoaded();
    expect(close()).toHaveAttribute("title", "닫기");
  });

  it("자동 기입 화면에서도 닫기 버튼에 단축키를 보인다", async () => {
    render(
      <App
        repository={repository()}
        readPanelShortcut={async () => "Alt+Shift+C"}
        autofillView={<p>자동 기입 진행</p>}
      />,
    );
    await screen.findByText("자동 기입 진행");
    await waitFor(() =>
      expect(close()).toHaveAttribute(
        "title",
        "닫기 · Alt+Shift+C로 열고 닫을 수 있어요",
      ),
    );
    expect(screen.queryByRole("button", { name: "프로필 관리" })).toBeNull();
  });
});

it("반짝이 그림을 받으면 자동 기입 버튼 글자 앞에 붙이고, 없으면 그리지 않는다", async () => {
  const first = render(<App repository={repository()} />);
  expect(
    (await screen.findByRole("button", { name: "자동 기입" })).querySelector(
      "img",
    ),
  ).toBeNull();
  first.unmount();
  render(<App repository={repository()} sparkleUrl="/autofill-sparkle.webp" />);
  // Decorative: the button keeps its name.
  expect(
    (await screen.findByRole("button", { name: "자동 기입" })).querySelector(
      "img",
    ),
  ).toHaveAttribute("src", "/autofill-sparkle.webp");
});
