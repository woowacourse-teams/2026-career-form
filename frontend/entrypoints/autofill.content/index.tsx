import { createRoot, type Root } from "react-dom/client";
import { browser } from "wxt/browser";
import { createShadowRootUi } from "wxt/utils/content-script-ui/shadow-root";
import { defineContentScript } from "wxt/utils/define-content-script";

import { InPageProfilePanel } from "../../src/extension/InPageProfilePanel";
import { createProfilePanelController } from "../../src/extension/profile-panel-controller";
import {
  frameDeclinedPanelCommand,
  isTopFrameLauncherMessage,
  isTopFramePanelMessage,
  panelCommandOf,
  type PanelCommand,
} from "../../src/autofill-demo/messages";
import {
  mountFloatingSidePanelLauncher,
  setFloatingSidePanelLauncherVisibility,
} from "../../src/extension/floating-side-panel-launcher";
import { shouldShowSidePanelLauncher } from "../../src/extension/side-panel-launcher-visibility";
import { openOptionsPageFromContent } from "../../src/extension/navigation";
import { loadPanelFont } from "../../src/extension/panel-font";
import { syncAutofillDebugWithDeveloperMode } from "../../src/autofill/debug/developer-mode";
import { resolveDocumentCompany } from "../../src/autofill/adapters/company";
import {
  isSelectedAutofillFrame,
  isSubFrame,
  selectAutofillFrame,
  topDocument,
} from "../../src/extension/autofill-frame-selection";
import "./style.css";

const PANEL_HOST_NAME = "career-form-profile-panel";
// Tab-scoped and same-origin: survives a reload of the application frame.
const FRAME_PANEL_KEY = "career-form:frame-panel";

// Storage can be unavailable (sandboxed frames, disabled storage); the panel
// then simply stays closed after a reload.
function rememberFramePanel(open: boolean): void {
  try {
    if (open) sessionStorage.setItem(FRAME_PANEL_KEY, "open");
    else sessionStorage.removeItem(FRAME_PANEL_KEY);
  } catch {
    return;
  }
}
function framePanelWasOpen(): boolean {
  try {
    return sessionStorage.getItem(FRAME_PANEL_KEY) === "open";
  } catch {
    return false;
  }
}

export default defineContentScript({
  matches: ["http://*/*", "https://*/*"],
  // Every frame receives the toolbar request; only the selected one acts.
  allFrames: true,
  cssInjectionMode: "ui",

  async main(ctx) {
    let profilePanelPromise:
      ReturnType<typeof createShadowRootUi<Root>> | undefined;
    const controller = createProfilePanelController();
    ctx.onInvalidated(syncAutofillDebugWithDeveloperMode());
    let openGeneration = 0;
    let invalidated = false;
    let panelOpen = false;
    const subFrame = isSubFrame();
    const setPanelOpen = (open: boolean) => {
      panelOpen = open;
      if (subFrame) rememberFramePanel(open);
    };

    const closeProfilePanel = () => {
      setPanelOpen(false);
      const closingGeneration = ++openGeneration;
      controller.reset();
      void profilePanelPromise?.then((ui) =>
        ctx.setTimeout(() => {
          if (closingGeneration !== openGeneration) return;
          ui.remove();
          setFloatingSidePanelLauncherVisibility(document, true);
        }, 0),
      );
    };
    const getProfilePanel = () => {
      profilePanelPromise ??= createShadowRootUi(ctx, {
        name: PANEL_HOST_NAME,
        position: "overlay",
        zIndex: 2_147_483_646,
        isolateEvents: true,
        onMount(container) {
          void loadPanelFont();
          const root = createRoot(container);
          root.render(
            <div className="career-form-in-page-panel">
              <InPageProfilePanel
                controller={controller}
                pageDocument={document}
                logoUrl={`chrome-extension://${browser.runtime.id}/side-panel-launcher-logo.png`}
                sparkleUrl={`chrome-extension://${browser.runtime.id}/autofill-sparkle.webp`}
                unsupportedImageUrl={`chrome-extension://${browser.runtime.id}/unsupported-capybara.jpg`}
                writingImageUrl={`chrome-extension://${browser.runtime.id}/capybara-writing.png`}
                closePanel={closeProfilePanel}
                openOptions={openOptionsPageFromContent}
              />
            </div>,
          );
          return root;
        },
        onRemove(root) {
          root?.unmount();
        },
      });
      return profilePanelPromise;
    };
    const openProfilePanel = async () => {
      ++openGeneration;
      const panel = await getProfilePanel();
      if (invalidated) return;
      if (!panel.mounted) panel.mount();
      const host = panel.shadowHost;
      // Rise above ordinary page layers only on an explicit open request.
      // Site modals retain priority and page controls never become inert.
      if (
        typeof host.showPopover === "function" &&
        !document.querySelector("dialog:modal") &&
        !host.matches(":popover-open")
      ) {
        host.popover = "manual";
        host.showPopover();
      }
      setFloatingSidePanelLauncherVisibility(document, false);
      setPanelOpen(true);
    };
    // Toolbar icon and panel shortcut close an open panel like its close button.
    // Answers with a settled promise like an open request; the background
    // re-sends only when no content script receives the message.
    const toggleProfilePanel = async () => {
      if (panelOpen) closeProfilePanel();
      else await openProfilePanel();
    };
    const openAutofill = async () => {
      controller.startAutofill();
      await openProfilePanel();
    };
    let launcherMounted = false;
    const mountLauncher = () => {
      if (launcherMounted) return;
      launcherMounted = true;
      const removeLauncher = mountFloatingSidePanelLauncher(
        document,
        () => void openProfilePanel(),
        `chrome-extension://${browser.runtime.id}/side-panel-launcher-logo.png`,
      );
      ctx.onInvalidated(removeLauncher);
    };
    const runCommand: Record<PanelCommand, () => Promise<void>> = {
      open: openProfilePanel,
      toggle: toggleProfilePanel,
      autofill: openAutofill,
    };
    ctx.onInvalidated(() => {
      invalidated = true;
      ++openGeneration;
      controller.reset();
      void profilePanelPromise?.then((ui) => ui.remove());
    });

    if (subFrame) {
      // Every instance computes the same selection over the top document, so
      // exactly one of the top window and its frames answers a request.
      const inCharge = () => {
        const top = topDocument();
        return (
          top !== undefined &&
          isSelectedAutofillFrame() &&
          top.querySelector(PANEL_HOST_NAME) === null
        );
      };
      const receiveInFrame = (message: unknown) => {
        const command = panelCommandOf(message);
        if (!command || !inCharge()) return undefined;
        // Company adapters stay bound to the top document.
        if (resolveDocumentCompany(document) !== "generic")
          return browser.runtime.sendMessage(
            frameDeclinedPanelCommand(command),
          );
        return runCommand[command]();
      };
      let launcherHandedBack = false;
      const activate = () => {
        const top = topDocument();
        if (invalidated || !top || !inCharge()) return;
        if (resolveDocumentCompany(document) !== "generic") {
          // The top window hid its launcher for this frame; give it back.
          if (!launcherHandedBack)
            void browser.runtime.sendMessage(
              frameDeclinedPanelCommand("launcher"),
            );
          launcherHandedBack = true;
          return;
        }
        // A frameset's own address often lacks the keywords its application has.
        if (
          shouldShowSidePanelLauncher(new URL(top.URL)) ||
          shouldShowSidePanelLauncher(new URL(document.URL))
        )
          mountLauncher();
        if (!panelOpen && framePanelWasOpen()) void openProfilePanel();
      };
      activate();
      // Frames usually start before the top document finishes loading, when
      // the selection can still change.
      const topWindow = topDocument()?.defaultView;
      if (topWindow && topDocument()?.readyState !== "complete") {
        topWindow.addEventListener("load", activate, { once: true });
        ctx.onInvalidated(() =>
          topWindow.removeEventListener("load", activate),
        );
      }
      browser.runtime.onMessage.addListener(receiveInFrame);
      ctx.onInvalidated(() =>
        browser.runtime.onMessage.removeListener(receiveInFrame),
      );
      return;
    }

    // The selected application frame shows its own launcher instead, unless
    // it handed the launcher back because a company adapter owns its page.
    let frameHandedLauncherBack = false;
    const syncLauncher = () => {
      if (!panelOpen)
        setFloatingSidePanelLauncherVisibility(
          document,
          frameHandedLauncherBack || selectAutofillFrame(document) === null,
        );
    };
    if (shouldShowSidePanelLauncher(new URL(document.location.href))) {
      mountLauncher();
      syncLauncher();
      const receiveFrameLoad = (event: Event) => {
        const target = event.target as Element | null;
        if (target?.localName !== "iframe" && target?.localName !== "frame")
          return;
        // A new frame document decides about its launcher afresh.
        frameHandedLauncherBack = false;
        syncLauncher();
      };
      document.addEventListener("load", receiveFrameLoad, true);
      ctx.onInvalidated(() =>
        document.removeEventListener("load", receiveFrameLoad, true),
      );
    }
    const receiveMessage = (message: unknown) => {
      if (isTopFrameLauncherMessage(message)) {
        frameHandedLauncherBack = true;
        syncLauncher();
        return Promise.resolve();
      }
      const command = panelCommandOf(message);
      if (!command) return undefined;
      // The selected application frame answers instead, unless this window's
      // panel is open or the frame handed the request back.
      if (
        !panelOpen &&
        !isTopFramePanelMessage(message) &&
        selectAutofillFrame(document) !== null
      )
        return undefined;
      return runCommand[command]();
    };

    browser.runtime.onMessage.addListener(receiveMessage);
    ctx.onInvalidated(() => {
      browser.runtime.onMessage.removeListener(receiveMessage);
    });
  },
});
