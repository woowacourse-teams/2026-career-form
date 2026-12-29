import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

import { createApiClient } from "../autofill-demo/AutofillOverlay.test-fixtures";
import { createEmptyProfile } from "../profile/model";
import { InPageProfilePanel } from "./InPageProfilePanel";
import { createProfilePanelController } from "./profile-panel-controller";

afterEach(() => cleanup());

it("페이지 안 패널은 주입한 단축키 읽기로 닫기 버튼에서 안내한다", async () => {
  const readPanelShortcut = vi.fn(async () => "Alt+Shift+C");
  render(
    <InPageProfilePanel
      pageDocument={document}
      repository={{
        load: async () => createEmptyProfile(),
        save: async () => undefined,
        loadLayout: async () => "a",
        saveLayout: async () => undefined,
      }}
      apiClient={createApiClient()}
      controller={createProfilePanelController()}
      closePanel={() => {}}
      openOptions={() => {}}
      logoUrl="/logo.png"
      readPanelShortcut={readPanelShortcut}
    />,
  );

  await waitFor(() =>
    expect(screen.getByRole("button", { name: "닫기" })).toHaveAttribute(
      "title",
      "닫기 · Alt+Shift+C로 열고 닫을 수 있어요",
    ),
  );
  expect(readPanelShortcut).toHaveBeenCalled();
});
