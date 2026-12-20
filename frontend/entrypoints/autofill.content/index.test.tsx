import { act, fireEvent, waitFor, within } from "@testing-library/react";
import type { Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { createEmptyProfile } from "../../src/profile/model";
import type { PreparationAnalyzeResponse } from "../../src/autofill/api/types";
import type { CompanyId } from "../../src/autofill/adapters/company";
import { FRAME_DELEGATION_CHANNEL } from "../../src/extension/frame-delegation";
import {
  OPEN_AUTOFILL_OVERLAY_MESSAGE,
  OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE,
  TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE,
} from "../../src/autofill-demo/messages";

const boundary = vi.hoisted(() => ({
  createUi: vi.fn(),
  addListener: vi.fn(),
  removeListener: vi.fn(),
  preparation: vi.fn(),
  fields: vi.fn(),
  load: vi.fn(),
  loadPanelFont: vi.fn(),
  isSubFrame: vi.fn(),
  delegate: vi.fn(),
  delegateWhenReady: vi.fn(),
  company: vi.fn<(document: Document) => CompanyId>(),
}));
vi.mock("wxt/browser", () => ({
  browser: {
    runtime: {
      id: "test-extension",
      onMessage: {
        addListener: boundary.addListener,
        removeListener: boundary.removeListener,
      },
    },
  },
}));
vi.mock("wxt/utils/define-content-script", () => ({
  defineContentScript: (value: unknown) => value,
}));
vi.mock("wxt/utils/content-script-ui/shadow-root", () => ({
  createShadowRootUi: boundary.createUi,
}));
vi.mock("../../src/extension/panel-font", () => ({
  loadPanelFont: boundary.loadPanelFont,
}));
vi.mock("../../src/extension/frame-delegation", async (importOriginal) => ({
  ...(await importOriginal<
    typeof import("../../src/extension/frame-delegation")
  >()),
  isSubFrame: boundary.isSubFrame,
  delegateToFrame: boundary.delegate,
  delegateWhenReady: boundary.delegateWhenReady,
}));
vi.mock("../../src/autofill/adapters/company", async (importOriginal) => {
  const actual =
    await importOriginal<
      typeof import("../../src/autofill/adapters/company")
    >();
  boundary.company.mockImplementation(actual.resolveDocumentCompany);
  return { ...actual, resolveDocumentCompany: boundary.company };
});
vi.mock("../../src/autofill/api/runtime-client", () => ({
  RuntimeAnalysisApiClient: class {
    analyzePreparation = boundary.preparation;
    analyzeFields = boundary.fields;
  },
}));
vi.mock("../../src/storage/chrome-profile-storage", () => ({
  ChromeProfileStorage: class {
    load = boundary.load;
    async save() {}
    async loadLayout() {
      return "a" as const;
    }
    async saveLayout() {}
  },
}));

import definition from "./index";

interface Shell {
  mounted: boolean;
  host: HTMLElement;
  shadowHost: HTMLElement;
  container: HTMLDivElement;
  mount(): void;
  remove(): void;
}
const shells: Shell[] = [];
const queued: Array<() => void> = [];
const invalidators: Array<() => void> = [];
let receive: (message: unknown) => Promise<void> | undefined;

beforeEach(() => {
  vi.clearAllMocks();
  boundary.isSubFrame.mockReturnValue(false);
  boundary.delegate.mockResolvedValue(false);
  boundary.delegateWhenReady.mockResolvedValue(false);
  shells.length = queued.length = invalidators.length = 0;
  const profile = createEmptyProfile();
  profile.contact.email = "fixture@example.test";
  boundary.load.mockResolvedValue(profile);
  boundary.preparation.mockImplementation(() => new Promise(() => undefined));
  boundary.fields.mockResolvedValue({
    snapshotId: "fixture",
    mode: "GENERIC",
    analysisStatus: "COMPLETE",
    fields: [],
  });
  boundary.createUi.mockImplementation(
    async (
      _ctx,
      options: {
        name: string;
        onMount(container: HTMLElement): Root;
        onRemove(root?: Root): void;
      },
    ) => {
      const host = document.createElement(options.name);
      const container = document.createElement("div");
      host.attachShadow({ mode: "open" }).append(container);
      let root: Root | undefined;
      const shell: Shell = {
        host,
        shadowHost: host,
        container,
        mounted: false,
        mount() {
          shell.mounted = true;
          document.documentElement.append(host);
          root = options.onMount(container);
        },
        remove() {
          if (!shell.mounted) return;
          shell.mounted = false;
          options.onRemove(root);
          host.remove();
        },
      };
      shells.push(shell);
      return shell;
    },
  );
});

afterEach(async () => {
  await act(async () => {
    for (const shell of shells) shell.remove();
    for (const invalidate of invalidators) invalidate();
  });
});

async function start() {
  const ctx = {
    setTimeout(callback: () => void) {
      queued.push(callback);
      return 1;
    },
    onInvalidated(callback: () => void) {
      invalidators.push(callback);
    },
  };
  await act(async () =>
    definition.main(
      ctx as unknown as NonNullable<Parameters<typeof definition.main>[0]>,
    ),
  );
  receive = boundary.addListener.mock.calls[0]?.[0];
}
async function send(message: unknown) {
  await act(async () => {
    await receive(message);
  });
}
function panel() {
  return within(shells[0]!.container);
}

// Catches splitting the workflow into a second Shadow DOM, remounts on messages,
// and an old deferred close removing a newly reopened panel.
describe("content script panel lifecycle", () => {
  it("loads the panel font when the panel mounts, without waiting for it", async () => {
    boundary.loadPanelFont.mockReturnValue(new Promise(() => undefined));
    await start();
    expect(boundary.loadPanelFont).not.toHaveBeenCalled();

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);

    expect(boundary.loadPanelFont).toHaveBeenCalledTimes(1);
    expect(shells[0]!.mounted).toBe(true);
  });

  it("keeps the panel open while the page accepts clicks, focus, and manual edits", async () => {
    const input = document.createElement("input");
    input.setAttribute("aria-label", "지원서 직접 입력");
    document.body.append(input);
    const originalOverflow = document.body.style.overflow;
    try {
      await start();
      await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
      const region = panel().getByRole("region", { name: "지원서 자동 기입" });
      expect(region).not.toHaveAttribute("aria-modal", "true");
      fireEvent.click(input);
      input.focus();
      fireEvent.input(input, { target: { value: "합성 직접 입력" } });
      expect(input).toHaveFocus();
      expect(input).toHaveValue("합성 직접 입력");
      expect(shells[0]!.mounted).toBe(true);
      expect(region).toBeVisible();
      expect(document.body.style.overflow).toBe(originalOverflow);
      expect(input.closest("[inert]")).toBeNull();
      fireEvent.click(panel().getByRole("button", { name: "닫기" }));
      await act(async () => {
        await Promise.resolve();
        for (const callback of queued.splice(0)) callback();
      });
      expect(shells[0]!.mounted).toBe(false);
      expect(input).toHaveValue("합성 직접 입력");
    } finally {
      input.remove();
    }
  });

  it("starts autofill inside the existing profile panel without another UI root", async () => {
    await start();
    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);
    fireEvent.click(await panel().findByRole("tab", { name: "내 정보" }));
    await panel().findByText("fixture@example.test");
    fireEvent.click(panel().getByRole("tab", { name: "자동 기입" }));
    fireEvent.click(panel().getByRole("button", { name: "자동 기입" }));
    await waitFor(() => expect(boundary.preparation).toHaveBeenCalledOnce());
    expect(shells).toHaveLength(1);
    expect(
      panel().getByRole("region", { name: "지원서 자동 기입" }),
    ).toBeVisible();
    expect(panel().queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("routes repeated native requests and profile-open messages to the active workflow", async () => {
    await start();
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);
    expect(shells).toHaveLength(1);
    expect(boundary.preparation).toHaveBeenCalledOnce();
    expect(
      panel().getByRole("button", { name: "수동 복사로 돌아가기" }),
    ).toBeVisible();
    expect(receive({ type: "unknown" })).toBeUndefined();
  });

  it("toggles the panel with the toolbar and shortcut message while open requests stay open", async () => {
    const flushClose = async () =>
      act(async () => {
        await Promise.resolve();
        for (const callback of queued.splice(0)) callback();
      });
    await start();
    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    fireEvent.click(await panel().findByRole("tab", { name: "내 정보" }));
    await panel().findByText("fixture@example.test");
    expect(shells[0]!.mounted).toBe(true);

    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await flushClose();
    expect(shells[0]!.mounted).toBe(false);

    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await flushClose();
    expect(shells[0]!.mounted).toBe(true);

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await flushClose();
    expect(shells[0]!.mounted).toBe(true);
    expect(shells).toHaveLength(1);
  });

  it("answers the toggle message with a settled promise like an open request", async () => {
    await start();
    let reply: unknown;
    await act(async () => {
      reply = receive(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
      await reply;
    });
    expect(reply).toBeInstanceOf(Promise);
  });

  it("toggles open again after the panel was closed with its close button", async () => {
    await start();
    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    fireEvent.click(panel().getByRole("button", { name: "닫기" }));
    await act(async () => {
      await Promise.resolve();
      for (const callback of queued.splice(0)) callback();
    });
    expect(shells[0]!.mounted).toBe(false);
    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    expect(shells[0]!.mounted).toBe(true);
  });

  it("closes a running workflow like the close button when toggled", async () => {
    await start();
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await act(async () => {
      await Promise.resolve();
      for (const callback of queued.splice(0)) callback();
    });
    expect(shells[0]!.mounted).toBe(false);
    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    expect(panel().getByRole("button", { name: "자동 기입" })).toBeVisible();
  });

  it("returns to the same list only for Escape inside the workflow", async () => {
    await start();
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    fireEvent.keyDown(document.body, { key: "Escape" });
    expect(
      panel().getByRole("region", { name: "지원서 자동 기입" }),
    ).toBeVisible();
    fireEvent.keyDown(
      panel().getByRole("button", { name: "수동 복사로 돌아가기" }),
      { key: "Escape" },
    );
    await waitFor(() =>
      expect(shells[0]!.host.shadowRoot!.activeElement).toBe(
        panel().getByRole("button", { name: "자동 기입" }),
      ),
    );
    expect(shells[0]!.mounted).toBe(true);
    fireEvent.click(panel().getByRole("button", { name: "자동 기입" }));
    await waitFor(() => expect(boundary.preparation).toHaveBeenCalledTimes(2));
  });

  it("does not let an old queued close remove a newly reopened workflow", async () => {
    await start();
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    fireEvent.click(panel().getByRole("button", { name: "닫기" }));
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    await act(async () => {
      for (const callback of queued.splice(0)) callback();
    });
    expect(shells).toHaveLength(1);
    expect(shells[0]!.mounted).toBe(true);
    expect(
      panel().getByRole("region", { name: "지원서 자동 기입" }),
    ).toBeVisible();
    expect(boundary.preparation).toHaveBeenCalledTimes(2);
  });

  it("ignores a closed run's late analysis response after reopening", async () => {
    let resolveFirst!: (value: PreparationAnalyzeResponse) => void;
    boundary.preparation.mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          resolveFirst = resolve;
        }),
    );
    await start();
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    fireEvent.click(
      panel().getByRole("button", { name: "수동 복사로 돌아가기" }),
    );
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    await act(async () =>
      resolveFirst({
        snapshotId: "old",
        mode: "GENERIC",
        analysisStatus: "COMPLETE",
        preparationPlans: [],
      }),
    );
    expect(boundary.fields).not.toHaveBeenCalled();
    expect(boundary.preparation).toHaveBeenCalledTimes(2);
    expect(
      panel().getByRole("region", { name: "지원서 자동 기입" }),
    ).toBeVisible();
  });
});

// jsdom computes no layout, so a rendered element states its own box.
function rendered(element: Element) {
  Object.defineProperty(element, "getClientRects", {
    configurable: true,
    value: () => [{ width: 100, height: 100 }],
  });
  Object.defineProperty(element, "getBoundingClientRect", {
    configurable: true,
    value: () => ({ width: 100, height: 100 }),
  });
}
function fillableInput(target: Document) {
  const input = target.createElement("input");
  input.name = "name";
  target.body.append(input);
  rendered(input);
  return input;
}
function sameOriginFrame({ application = true, path = "/apply" } = {}) {
  const frame = document.createElement("iframe");
  document.body.append(frame);
  rendered(frame);
  const frameDocument = frame.contentDocument!;
  Object.defineProperty(frameDocument, "URL", {
    configurable: true,
    value: `${location.origin}${path}`,
  });
  if (application) fillableInput(frameDocument);
  return { frame, frameDocument };
}
function launcher() {
  return document.querySelector<HTMLElement>(
    "[data-career-form-side-panel-launcher]",
  );
}
// jsdom's postMessage carries no source or origin; commands arrive as a
// browser would deliver them from the top window.
async function command(
  name: string,
  { id = "c1", origin = location.origin } = {},
) {
  await act(async () => {
    window.dispatchEvent(
      new MessageEvent("message", {
        data: {
          channel: FRAME_DELEGATION_CHANNEL,
          type: "command",
          id,
          command: name,
        },
        source: window.top,
        origin,
      }),
    );
    await Promise.resolve();
  });
}
const ack = (id: string, accepted: boolean) => ({
  channel: FRAME_DELEGATION_CHANNEL,
  type: "ack",
  id,
  accepted,
});
const panelState = (open: boolean) => ({
  channel: FRAME_DELEGATION_CHANNEL,
  type: "panel-state",
  open,
});
async function flushQueuedClose() {
  await act(async () => {
    await Promise.resolve();
    for (const callback of queued.splice(0)) callback();
  });
}

describe("content script in a sub frame", () => {
  beforeEach(() => {
    boundary.isSubFrame.mockReturnValue(true);
    history.replaceState(null, "", "/apply");
  });
  afterEach(() => {
    history.replaceState(null, "", "/");
  });

  it("stays dormant without a runtime listener, launcher or panel", async () => {
    await start();

    expect(boundary.addListener).not.toHaveBeenCalled();
    expect(launcher()).toBeNull();
    expect(shells).toHaveLength(0);
  });

  it("opens and toggles the panel on delegated commands and reports its state", async () => {
    const posted = vi.spyOn(window.top!, "postMessage");
    await start();

    await command("open");
    await waitFor(() => expect(shells[0]?.mounted).toBe(true));
    expect(posted).toHaveBeenCalledWith(ack("c1", true), location.origin);
    expect(posted).toHaveBeenCalledWith(panelState(true), location.origin);

    await command("toggle", { id: "c2" });
    await flushQueuedClose();
    expect(shells[0]!.mounted).toBe(false);
    expect(posted).toHaveBeenCalledWith(ack("c2", true), location.origin);
    expect(posted).toHaveBeenCalledWith(panelState(false), location.origin);
  });

  it("starts autofill and mounts the launcher on delegated commands", async () => {
    await start();

    await command("launcher");
    expect(launcher()).not.toBeNull();

    await command("autofill", { id: "c2" });
    await waitFor(() => expect(boundary.preparation).toHaveBeenCalledOnce());
    expect(shells).toHaveLength(1);
  });

  it("declines delegated commands on a page a company adapter handles", async () => {
    boundary.company.mockReturnValueOnce("lotte");
    const posted = vi.spyOn(window.top!, "postMessage");
    await start();

    await command("open");

    await waitFor(() =>
      expect(posted).toHaveBeenCalledWith(ack("c1", false), location.origin),
    );
    expect(shells).toHaveLength(0);
  });

  it("ignores commands from another origin", async () => {
    const posted = vi.spyOn(window.top!, "postMessage");
    await start();

    await command("open", { origin: "https://evil.test" });

    expect(posted).not.toHaveBeenCalled();
    expect(shells).toHaveLength(0);
  });
});

describe("content script in the top window with an application frame", () => {
  afterEach(() => {
    document.body.innerHTML = "";
    history.replaceState(null, "", "/");
  });

  it("delegates panel requests to the frame that holds the application", async () => {
    const { frame } = sameOriginFrame();
    boundary.delegate.mockResolvedValue(true);
    await start();

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);

    expect(boundary.delegate.mock.calls).toEqual([
      [frame, "open"],
      [frame, "toggle"],
      [frame, "autofill"],
    ]);
    expect(shells).toHaveLength(0);
    expect(boundary.preparation).not.toHaveBeenCalled();
  });

  it("handles the request itself when the frame declines or does not answer", async () => {
    sameOriginFrame();
    boundary.delegate.mockResolvedValue(false);
    await start();

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);

    expect(boundary.delegate).toHaveBeenCalledOnce();
    expect(shells[0]!.mounted).toBe(true);
  });

  it("does not delegate while the page itself has fillable controls", async () => {
    fillableInput(document);
    sameOriginFrame();
    await start();

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);

    expect(boundary.delegate).not.toHaveBeenCalled();
    expect(shells[0]!.mounted).toBe(true);
  });

  it("moves the launcher into the application frame at start", async () => {
    history.replaceState(null, "", "/apply");
    const { frame } = sameOriginFrame();
    boundary.delegateWhenReady.mockResolvedValue(true);
    await start();

    expect(boundary.delegateWhenReady).toHaveBeenCalledWith(frame, "launcher");
    await waitFor(() => expect(launcher()!.style.display).toBe("none"));
  });

  it("moves the launcher once a frame loads an application", async () => {
    history.replaceState(null, "", "/apply");
    const { frame, frameDocument } = sameOriginFrame({ application: false });
    boundary.delegateWhenReady.mockResolvedValue(true);
    await start();
    expect(boundary.delegateWhenReady).not.toHaveBeenCalled();
    expect(launcher()!.style.display).toBe("");

    fillableInput(frameDocument);
    await act(async () => {
      frame.dispatchEvent(new Event("load"));
    });

    expect(boundary.delegateWhenReady).toHaveBeenCalledWith(frame, "launcher");
    await waitFor(() => expect(launcher()!.style.display).toBe("none"));
  });

  it("hands the launcher to an application frame whose own address qualifies", async () => {
    const { frame, frameDocument } = sameOriginFrame({
      application: false,
      path: "/recruit/form",
    });
    boundary.delegateWhenReady.mockResolvedValue(true);
    await start();
    expect(launcher()).toBeNull();

    fillableInput(frameDocument);
    await act(async () => {
      frame.dispatchEvent(new Event("load"));
    });

    expect(boundary.delegateWhenReady).toHaveBeenCalledWith(frame, "launcher");
  });

  it("keeps the launcher out of frames when neither address qualifies", async () => {
    sameOriginFrame({ path: "/form" });
    await start();

    expect(boundary.delegateWhenReady).not.toHaveBeenCalled();
    expect(launcher()).toBeNull();
  });

  it("keeps its own launcher when the frame does not take it", async () => {
    history.replaceState(null, "", "/apply");
    sameOriginFrame();
    boundary.delegateWhenReady.mockResolvedValue(false);
    await start();

    await waitFor(() => expect(boundary.delegateWhenReady).toHaveBeenCalled());
    expect(launcher()!.style.display).toBe("");
  });
});

describe("content script in the top window after an application frame reloads", () => {
  afterEach(() => {
    document.body.innerHTML = "";
  });

  async function reportState(
    frame: HTMLIFrameElement,
    open: boolean,
    origin = location.origin,
  ) {
    await act(async () => {
      window.dispatchEvent(
        new MessageEvent("message", {
          data: panelState(open),
          source: frame.contentWindow,
          origin,
        }),
      );
    });
  }
  async function reload(frame: HTMLIFrameElement) {
    await act(async () => {
      frame.dispatchEvent(new Event("load"));
    });
  }
  const reopened = () =>
    boundary.delegateWhenReady.mock.calls.filter(
      ([, command]) => command === "open",
    );

  it("reopens the delegated panel in the reloaded frame", async () => {
    const { frame } = sameOriginFrame({ path: "/form" });
    boundary.delegateWhenReady.mockResolvedValue(true);
    await start();

    await reportState(frame, true);
    await reload(frame);

    expect(reopened()).toEqual([[frame, "open"]]);
    expect(shells).toHaveLength(0);
  });

  it("leaves the reloaded frame alone once its panel was closed", async () => {
    const { frame } = sameOriginFrame({ path: "/form" });
    await start();

    await reportState(frame, true);
    await reportState(frame, false);
    await reload(frame);

    expect(reopened()).toEqual([]);
  });

  it("ignores panel states from another origin", async () => {
    const { frame } = sameOriginFrame({ path: "/form" });
    await start();

    await reportState(frame, true, "https://evil.test");
    await reload(frame);

    expect(reopened()).toEqual([]);
  });

  it("reopens only once per reported open panel", async () => {
    const { frame } = sameOriginFrame({ path: "/form" });
    boundary.delegateWhenReady.mockResolvedValue(true);
    await start();

    await reportState(frame, true);
    await reload(frame);
    await reload(frame);

    expect(reopened()).toHaveLength(1);
  });
});
