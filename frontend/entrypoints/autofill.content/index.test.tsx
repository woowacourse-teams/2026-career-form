import { act, fireEvent, waitFor, within } from "@testing-library/react";
import type { Root } from "react-dom/client";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { createEmptyProfile } from "../../src/profile/model";
import { rendered } from "../../src/test/rendered-box";
import type { PreparationAnalyzeResponse } from "../../src/autofill/api/types";
import type { CompanyId } from "../../src/autofill/adapters/company";
import {
  OPEN_AUTOFILL_OVERLAY_MESSAGE,
  OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE,
  TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE,
  TOP_FRAME_LAUNCHER_MESSAGE,
  frameDeclinedPanelCommand,
  topFramePanelMessage,
} from "../../src/autofill-demo/messages";

const boundary = vi.hoisted(() => ({
  createUi: vi.fn(),
  addListener: vi.fn(),
  removeListener: vi.fn(),
  preparation: vi.fn(),
  fields: vi.fn(),
  load: vi.fn(),
  loadPanelFont: vi.fn(),
  sendMessage: vi.fn(),
  isSubFrame: vi.fn(),
  topDocument: vi.fn<() => Document | undefined>(),
  isSelected: vi.fn(),
  company: vi.fn<(document: Document) => CompanyId>(),
  actualCompany: undefined as unknown as (document: Document) => CompanyId,
}));
vi.mock("wxt/browser", () => ({
  browser: {
    runtime: {
      id: "test-extension",
      sendMessage: boundary.sendMessage,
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
vi.mock(
  "../../src/extension/autofill-frame-selection",
  async (importOriginal) => ({
    ...(await importOriginal<
      typeof import("../../src/extension/autofill-frame-selection")
    >()),
    isSubFrame: boundary.isSubFrame,
    topDocument: boundary.topDocument,
    isSelectedAutofillFrame: boundary.isSelected,
  }),
);
vi.mock("../../src/autofill/adapters/company", async (importOriginal) => {
  const actual =
    await importOriginal<
      typeof import("../../src/autofill/adapters/company")
    >();
  boundary.actualCompany = actual.resolveDocumentCompany;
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
  boundary.topDocument.mockReturnValue(document);
  boundary.isSelected.mockReturnValue(false);
  boundary.sendMessage.mockResolvedValue("handled in top frame");
  boundary.company.mockImplementation(boundary.actualCompany);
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
async function flushQueuedClose() {
  await act(async () => {
    await Promise.resolve();
    for (const callback of queued.splice(0)) callback();
  });
}

const FRAME_PANEL_KEY = "career-form:frame-panel";

describe("content script in a sub frame", () => {
  // The frame's own document is `document`; the top window gets its own.
  function topWindowDocument({
    path = "/",
    readyState = "complete",
  }: { path?: string; readyState?: DocumentReadyState } = {}) {
    const holder = document.createElement("iframe");
    document.body.append(holder);
    const top = holder.contentDocument!;
    Object.defineProperty(top, "URL", {
      configurable: true,
      value: `${location.origin}${path}`,
    });
    Object.defineProperty(top, "readyState", {
      configurable: true,
      value: readyState,
    });
    boundary.topDocument.mockReturnValue(top);
    return top;
  }

  beforeEach(() => {
    boundary.isSubFrame.mockReturnValue(true);
    boundary.isSelected.mockReturnValue(true);
    history.replaceState(null, "", "/apply");
  });
  afterEach(() => {
    history.replaceState(null, "", "/");
    document.body.innerHTML = "";
    sessionStorage.clear();
  });

  it("answers nothing and changes nothing while it is not the selected frame", async () => {
    boundary.isSelected.mockReturnValue(false);
    topWindowDocument();
    sessionStorage.setItem(FRAME_PANEL_KEY, "open");
    const mutations: MutationRecord[] = [];
    const observer = new MutationObserver((records) =>
      mutations.push(...records),
    );
    observer.observe(document, {
      subtree: true,
      childList: true,
      attributes: true,
    });

    await start();
    const replies = [
      receive(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE),
      receive(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE),
      receive(OPEN_AUTOFILL_OVERLAY_MESSAGE),
    ];
    await act(async () => {});
    observer.disconnect();

    expect(replies).toEqual([undefined, undefined, undefined]);
    expect(mutations.concat(observer.takeRecords())).toHaveLength(0);
    expect(shells).toHaveLength(0);
    expect(launcher()).toBeNull();
    expect(boundary.sendMessage).not.toHaveBeenCalled();
    expect(boundary.preparation).not.toHaveBeenCalled();
  });

  it("opens and toggles its panel as the selected frame and remembers it for a reload", async () => {
    topWindowDocument();
    await start();

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);
    expect(shells[0]!.mounted).toBe(true);
    expect(sessionStorage.getItem(FRAME_PANEL_KEY)).toBe("open");

    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await flushQueuedClose();
    expect(shells[0]!.mounted).toBe(false);
    expect(sessionStorage.getItem(FRAME_PANEL_KEY)).toBeNull();
  });

  it("starts autofill on the toolbar request as the selected frame", async () => {
    topWindowDocument();
    await start();

    await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);

    await waitFor(() => expect(boundary.preparation).toHaveBeenCalledOnce());
    expect(shells).toHaveLength(1);
  });

  it("leaves requests to the top window while the top window's panel is open", async () => {
    const top = topWindowDocument();
    top.documentElement.append(top.createElement("career-form-profile-panel"));
    await start();

    expect(receive(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE)).toBeUndefined();
    expect(shells).toHaveLength(0);
  });

  it("hands a request back to the top frame on a page a company adapter handles", async () => {
    topWindowDocument();
    boundary.company.mockReturnValue("lotte");
    await start();

    let reply: unknown;
    await act(async () => {
      reply = await receive(OPEN_AUTOFILL_OVERLAY_MESSAGE);
    });

    expect(boundary.sendMessage).toHaveBeenCalledWith(
      frameDeclinedPanelCommand("autofill"),
    );
    expect(reply).toBe("handled in top frame");
    expect(shells).toHaveLength(0);
    expect(boundary.preparation).not.toHaveBeenCalled();
  });

  it("mounts its launcher when its own address qualifies", async () => {
    topWindowDocument({ path: "/" });
    await start();

    expect(launcher()).not.toBeNull();
    expect(boundary.sendMessage).not.toHaveBeenCalled();
  });

  it("hands the launcher back to the top window once on a page a company adapter handles", async () => {
    const top = topWindowDocument({ readyState: "loading" });
    boundary.company.mockReturnValue("lotte");
    await start();
    await act(async () => {
      top.defaultView!.dispatchEvent(new Event("load"));
    });

    expect(boundary.sendMessage.mock.calls).toEqual([
      [frameDeclinedPanelCommand("launcher")],
    ]);
    expect(launcher()).toBeNull();
  });

  it("mounts its launcher when the top address qualifies", async () => {
    history.replaceState(null, "", "/form");
    topWindowDocument({ path: "/recruit" });
    await start();

    expect(launcher()).not.toBeNull();
  });

  it("mounts no launcher when neither address qualifies or the page is an adapter's", async () => {
    history.replaceState(null, "", "/form");
    topWindowDocument({ path: "/" });
    await start();
    expect(launcher()).toBeNull();

    for (const invalidate of invalidators.splice(0)) invalidate();
    vi.clearAllMocks();
    history.replaceState(null, "", "/apply");
    boundary.company.mockReturnValue("hplace");
    await start();
    expect(launcher()).toBeNull();
  });

  it("decides on its launcher again once the top document loads", async () => {
    const top = topWindowDocument({ readyState: "loading" });
    boundary.isSelected.mockReturnValue(false);
    await start();
    expect(launcher()).toBeNull();

    boundary.isSelected.mockReturnValue(true);
    await act(async () => {
      top.defaultView!.dispatchEvent(new Event("load"));
    });

    expect(launcher()).not.toBeNull();
  });

  it("reopens the start screen after a reload when its panel was open", async () => {
    topWindowDocument();
    sessionStorage.setItem(FRAME_PANEL_KEY, "open");

    await start();

    await waitFor(() => expect(shells[0]?.mounted).toBe(true));
    expect(boundary.preparation).not.toHaveBeenCalled();
  });
});

describe("content script in the top window with an application frame", () => {
  afterEach(() => {
    document.body.innerHTML = "";
    history.replaceState(null, "", "/");
  });

  it("leaves panel requests to the selected application frame", async () => {
    sameOriginFrame();
    await start();

    expect(receive(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE)).toBeUndefined();
    expect(receive(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE)).toBeUndefined();
    expect(receive(OPEN_AUTOFILL_OVERLAY_MESSAGE)).toBeUndefined();
    expect(shells).toHaveLength(0);
    expect(boundary.preparation).not.toHaveBeenCalled();
  });

  it("keeps handling requests while its own panel is open", async () => {
    await start();
    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);
    sameOriginFrame();

    await send(TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE);
    await flushQueuedClose();

    expect(shells).toHaveLength(1);
    expect(shells[0]!.mounted).toBe(false);
  });

  it("handles a request the application frame handed back", async () => {
    sameOriginFrame();
    await start();

    await send(topFramePanelMessage("autofill"));

    expect(shells[0]!.mounted).toBe(true);
    await waitFor(() => expect(boundary.preparation).toHaveBeenCalledOnce());
  });

  it("keeps handling requests and its launcher on a page a company adapter or policy handles", async () => {
    history.replaceState(null, "", "/apply");
    boundary.company.mockImplementation((target) =>
      target === document ? "components" : boundary.actualCompany(target),
    );
    sameOriginFrame();
    await start();
    expect(launcher()!.style.display).toBe("");

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);

    expect(shells[0]!.mounted).toBe(true);
  });

  it("keeps handling requests while the page itself has fillable controls", async () => {
    fillableInput(document);
    sameOriginFrame();
    await start();

    await send(OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE);

    expect(shells[0]!.mounted).toBe(true);
  });

  it("hides its launcher while a frame is selected and shows it again when none is", async () => {
    history.replaceState(null, "", "/apply");
    const { frame, frameDocument } = sameOriginFrame();
    await start();
    expect(launcher()!.style.display).toBe("none");

    frameDocument.body.innerHTML = "";
    await act(async () => {
      frame.dispatchEvent(new Event("load"));
    });

    expect(launcher()!.style.display).toBe("");
  });

  it("shows its launcher again when the selected frame hands it back", async () => {
    history.replaceState(null, "", "/apply");
    const { frame } = sameOriginFrame();
    await start();
    expect(launcher()!.style.display).toBe("none");

    await send(TOP_FRAME_LAUNCHER_MESSAGE);
    expect(launcher()!.style.display).toBe("");

    await act(async () => {
      frame.dispatchEvent(new Event("load"));
    });
    expect(launcher()!.style.display).toBe("none");
  });

  it("answers a launcher hand-back without mounting a launcher its address does not qualify for", async () => {
    sameOriginFrame();
    await start();

    let reply: unknown;
    await act(async () => {
      reply = receive(TOP_FRAME_LAUNCHER_MESSAGE);
      await reply;
    });

    expect(reply).toBeInstanceOf(Promise);
    expect(launcher()).toBeNull();
  });

  it("hides its launcher once a frame loads an application", async () => {
    history.replaceState(null, "", "/apply");
    const { frame, frameDocument } = sameOriginFrame({ application: false });
    await start();
    expect(launcher()!.style.display).toBe("");

    fillableInput(frameDocument);
    await act(async () => {
      frame.dispatchEvent(new Event("load"));
    });

    expect(launcher()!.style.display).toBe("none");
  });
});

describe("messages a page script puts on its window", () => {
  // Every shape a page could try, including the flags only the background sets.
  const PAGE_PAYLOADS = [
    OPEN_AUTOFILL_OVERLAY_MESSAGE,
    OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE,
    TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE,
    topFramePanelMessage("autofill"),
    frameDeclinedPanelCommand("autofill"),
    TOP_FRAME_LAUNCHER_MESSAGE,
  ];

  async function postFromPage(data: unknown) {
    await act(async () => {
      window.dispatchEvent(
        new MessageEvent("message", {
          data,
          source: window,
          origin: location.origin,
        }),
      );
      // A real postMessage too; wait until the window has delivered it.
      const delivered = new Promise((resolve) =>
        window.addEventListener("message", resolve, { once: true }),
      );
      window.postMessage(data, "*");
      await delivered;
    });
    await act(async () => {});
  }

  afterEach(() => {
    document.body.innerHTML = "";
    sessionStorage.clear();
  });

  it.each([
    ["the top window", () => undefined],
    [
      "the selected frame",
      () => {
        boundary.isSubFrame.mockReturnValue(true);
        boundary.isSelected.mockReturnValue(true);
        const holder = document.createElement("iframe");
        document.body.append(holder);
        boundary.topDocument.mockReturnValue(holder.contentDocument!);
      },
    ],
  ])(
    "never open the panel in %s; only the runtime message does",
    async (_, inWindow) => {
      inWindow();
      await start();

      for (const payload of PAGE_PAYLOADS) await postFromPage(payload);

      expect(boundary.createUi).not.toHaveBeenCalled();
      expect(boundary.preparation).not.toHaveBeenCalled();
      expect(boundary.sendMessage).not.toHaveBeenCalled();

      await send(OPEN_AUTOFILL_OVERLAY_MESSAGE);
      expect(shells[0]!.mounted).toBe(true);
      await waitFor(() => expect(boundary.preparation).toHaveBeenCalledOnce());
    },
  );
});
