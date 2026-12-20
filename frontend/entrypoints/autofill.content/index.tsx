import { createRoot, type Root } from "react-dom/client";
import { browser } from "wxt/browser";
import { createShadowRootUi } from "wxt/utils/content-script-ui/shadow-root";
import { defineContentScript } from "wxt/utils/define-content-script";

import { InPageProfilePanel } from "../../src/extension/InPageProfilePanel";
import { createProfilePanelController } from "../../src/extension/profile-panel-controller";
import {
  isOpenAutofillOverlayMessage,
  isOpenInPageProfilePanelMessage,
  isToggleInPageProfilePanelMessage,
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
import { selectAutofillFrame } from "../../src/extension/autofill-frame-selection";
import {
  delegateToFrame,
  delegateWhenReady,
  isSubFrame,
  listenForDelegation,
  listenForPanelState,
  reportPanelState,
  type DelegatedCommand,
} from "../../src/extension/frame-delegation";
import "./style.css";

export default defineContentScript({
  matches: ["http://*/*", "https://*/*"],
  // Sub frames stay dormant until the top window delegates an application.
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
      // The top window tracks a delegated panel to reopen it after a reload.
      if (subFrame) reportPanelState(open);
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
        name: "career-form-profile-panel",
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
    const runCommand: Record<DelegatedCommand, () => void | Promise<void>> = {
      open: openProfilePanel,
      toggle: toggleProfilePanel,
      autofill: openAutofill,
      launcher: mountLauncher,
    };
    ctx.onInvalidated(() => {
      invalidated = true;
      ++openGeneration;
      controller.reset();
      void profilePanelPromise?.then((ui) => ui.remove());
    });

    if (subFrame) {
      // Dormant until the top window hands over a generic application page;
      // company adapters stay bound to the top document.
      const stopListening = listenForDelegation((command) => {
        if (resolveDocumentCompany(document) !== "generic") return false;
        void runCommand[command]();
        return true;
      });
      ctx.onInvalidated(stopListening);
      return;
    }

    const showsLauncher = shouldShowSidePanelLauncher(
      new URL(document.location.href),
    );
    if (showsLauncher) mountLauncher();
    // The launcher belongs with the application: hand it to its frame. A
    // frameset's own address often lacks the keywords its application has.
    const placeLauncher = async () => {
      const frame = selectAutofillFrame(document);
      const frameUrl = frame?.contentDocument?.URL;
      if (!frame || !frameUrl) return;
      if (!showsLauncher && !shouldShowSidePanelLauncher(new URL(frameUrl)))
        return;
      const delegated = await delegateWhenReady(frame, "launcher");
      if (!invalidated && !panelOpen)
        setFloatingSidePanelLauncherVisibility(document, !delegated);
    };
    void placeLauncher();
    const receiveFrameLoad = (event: Event) => {
      const target = event.target as Element | null;
      if (target?.localName !== "iframe" && target?.localName !== "frame")
        return;
      void placeLauncher();
    };
    document.addEventListener("load", receiveFrameLoad, true);

    // A reload ends the frame's panel with its document; the top window
    // reopens the start screen in the new document.
    let forgetOpenFramePanel = () => {};
    const rememberOpenFramePanel = (
      frame: HTMLIFrameElement | HTMLFrameElement,
    ) => {
      forgetOpenFramePanel();
      const reopen = () => {
        forgetOpenFramePanel = () => {};
        void delegateWhenReady(frame, "open");
      };
      frame.addEventListener("load", reopen, { once: true });
      forgetOpenFramePanel = () => frame.removeEventListener("load", reopen);
    };
    const stopPanelState = listenForPanelState((source, open) => {
      const frame = selectAutofillFrame(document);
      if (!frame || frame.contentWindow !== source) return;
      if (open) rememberOpenFramePanel(frame);
      else forgetOpenFramePanel();
    });

    const panelCommand = (message: unknown): DelegatedCommand | undefined => {
      if (isOpenAutofillOverlayMessage(message)) return "autofill";
      if (isOpenInPageProfilePanelMessage(message)) return "open";
      if (isToggleInPageProfilePanelMessage(message)) return "toggle";
      return undefined;
    };
    const receiveMessage = (message: unknown) => {
      const command = panelCommand(message);
      if (!command) return undefined;
      const frame = selectAutofillFrame(document);
      if (!frame) return runCommand[command]();
      return delegateToFrame(frame, command).then((accepted) =>
        accepted ? undefined : runCommand[command](),
      );
    };

    browser.runtime.onMessage.addListener(receiveMessage);
    ctx.onInvalidated(() => {
      document.removeEventListener("load", receiveFrameLoad, true);
      stopPanelState();
      forgetOpenFramePanel();
      browser.runtime.onMessage.removeListener(receiveMessage);
    });
  },
});
