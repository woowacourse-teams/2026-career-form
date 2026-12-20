import { describe, expect, it, vi } from "vitest";

import {
  OPEN_AUTOFILL_OVERLAY_MESSAGE,
  TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE,
  TOP_FRAME_LAUNCHER_MESSAGE,
  frameDeclinedPanelCommand,
  isTopFramePanelMessage,
} from "../autofill-demo/messages";
import { createFrameDeclinedPanelHandler } from "./frame-declined-panel";

const EXTENSION_ID = "career-form-test";
const sender = {
  id: EXTENSION_ID,
  origin: "https://apply.example.test",
  frameId: 3,
  tab: { id: 9, url: "https://apply.example.test/frameset" },
};

function tabsApi() {
  return { sendMessage: vi.fn(async () => "handled") };
}

describe("createFrameDeclinedPanelHandler", () => {
  it("hands a declined panel command back to the top frame of the tab", async () => {
    const tabs = tabsApi();
    const handle = createFrameDeclinedPanelHandler(tabs, EXTENSION_ID);

    await expect(
      handle(frameDeclinedPanelCommand("autofill"), sender),
    ).resolves.toBe("handled");

    expect(tabs.sendMessage).toHaveBeenCalledWith(
      9,
      { ...OPEN_AUTOFILL_OVERLAY_MESSAGE, topFrame: true },
      { frameId: 0 },
    );
    const [, forwarded] = tabs.sendMessage.mock.calls[0]! as unknown[];
    expect(isTopFramePanelMessage(forwarded)).toBe(true);
  });

  it("hands the launcher back to the top frame of the tab", async () => {
    const tabs = tabsApi();
    const handle = createFrameDeclinedPanelHandler(tabs, EXTENSION_ID);

    await handle(frameDeclinedPanelCommand("launcher"), sender);

    expect(tabs.sendMessage).toHaveBeenCalledWith(
      9,
      TOP_FRAME_LAUNCHER_MESSAGE,
      { frameId: 0 },
    );
  });

  it("refuses a launcher hand-back from a frame of another origin", async () => {
    const tabs = tabsApi();
    const handle = createFrameDeclinedPanelHandler(tabs, EXTENSION_ID);

    await expect(
      handle(frameDeclinedPanelCommand("launcher"), {
        ...sender,
        origin: "https://ads.example.test",
      }),
    ).resolves.toBeNull();
    expect(tabs.sendMessage).not.toHaveBeenCalled();
  });

  it("ignores other messages", () => {
    const handle = createFrameDeclinedPanelHandler(tabsApi(), EXTENSION_ID);

    expect(
      handle(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE, sender),
    ).toBeUndefined();
    expect(
      handle(
        { type: frameDeclinedPanelCommand("open").type, command: "launch" },
        sender,
      ),
    ).toBeUndefined();
  });

  it.each([
    ["another extension", { ...sender, id: "another-extension" }],
    ["no tab id", { ...sender, tab: { url: sender.tab.url } }],
    ["the top frame", { ...sender, frameId: 0 }],
    [
      "a frame of another origin",
      { ...sender, origin: "https://ads.example.test" },
    ],
    ["a tab without a url", { ...sender, tab: { id: 9 } }],
  ])("refuses a request from %s", async (_, untrusted) => {
    const tabs = tabsApi();
    const handle = createFrameDeclinedPanelHandler(tabs, EXTENSION_ID);

    await expect(
      handle(frameDeclinedPanelCommand("open"), untrusted),
    ).resolves.toBeNull();
    expect(tabs.sendMessage).not.toHaveBeenCalled();
  });
});
