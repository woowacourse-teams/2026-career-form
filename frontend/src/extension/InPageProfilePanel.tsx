import { SectionDetailsProvider } from "../autofill/workflow/section-details";
import { useEffect, useMemo, useSyncExternalStore, useState } from "react";

import { browser } from "wxt/browser";

import { trackExtensionEvent } from "../analytics/extension-tracker";
import type { TrackEvent } from "../analytics/events";
import { App } from "../../entrypoints/sidepanel/App";
import { RuntimeAnalysisApiClient } from "../autofill/api/runtime-client";
import type { AnalysisApiClient } from "../autofill/api/types";
import { AutofillOverlay } from "../autofill-demo/AutofillOverlay";
import type { ProfileRepository } from "../profile/profile-repository";
import { ChromeProfileStorage } from "../storage/chrome-profile-storage";
import { requestPanelShortcut } from "./panel-shortcut";
import type { ProfilePanelController } from "./profile-panel-controller";

interface InPageProfilePanelProps {
  controller: ProfilePanelController;
  closePanel(): void;
  openOptions(): Promise<void> | void;
  logoUrl: string;
  sparkleUrl?: string;
  unsupportedImageUrl?: string;
  writingImageUrl?: string;
  pageDocument: Document;
  apiClient?: AnalysisApiClient;
  repository?: ProfileRepository;
  track?: TrackEvent;
  readPanelShortcut?: () => Promise<string | undefined>;
}

// Stable identity so the hint reads the shortcut once per mount, not per render.
// In jsdom `browser.runtime` is missing; the rejection only hides the hint.
const readShortcutFromBackground = async () =>
  requestPanelShortcut(browser.runtime);

export function InPageProfilePanel({
  controller,
  closePanel,
  openOptions,
  logoUrl,
  sparkleUrl,
  unsupportedImageUrl,
  writingImageUrl,
  pageDocument,
  apiClient: injectedApiClient,
  repository: injectedRepository,
  track = trackExtensionEvent,
  readPanelShortcut = readShortcutFromBackground,
}: InPageProfilePanelProps) {
  const { mode, run, resultReady } = useSyncExternalStore(
    controller.subscribe,
    controller.getSnapshot,
  );
  const hidden = mode !== "autofill";
  const [resultCounts, setResultCounts] = useState<{
    completed: number;
    pending: number;
  }>();
  const apiClient = useMemo(
    () => injectedApiClient ?? new RuntimeAnalysisApiClient(),
    [injectedApiClient],
  );
  const repository = useMemo(
    () => injectedRepository ?? new ChromeProfileStorage(),
    [injectedRepository],
  );

  // The result lives in this mounted tree only; closing the panel drops it.
  useEffect(() => () => controller.reset(), [controller]);

  return (
    <App
      inPage
      fitContent
      track={track}
      readPanelShortcut={readPanelShortcut}
      repository={repository}
      logoUrl={logoUrl}
      sparkleUrl={sparkleUrl}
      openOptions={openOptions}
      closePanel={() => {
        controller.reset();
        closePanel();
      }}
      openAutofill={async () => controller.startAutofill()}
      returnToProfile={controller.showProfile}
      resumeAutofill={
        resultReady && hidden ? controller.resumeResult : undefined
      }
      resultCounts={resultCounts}
      autofillHidden={hidden}
      autofillView={
        !hidden || resultReady ? (
          <SectionDetailsProvider value>
            <AutofillOverlay
              key={run}
              returnInHeader
              hidden={hidden}
              onResultReady={controller.setResultReady}
              onResultCounts={setResultCounts}
              onRestart={() => {
                // Counted like the home screen's start, which it stands in for.
                track("autofill_start_clicked", {
                  surface: "in_page_panel",
                  page_host: window.location.hostname,
                });
                controller.restartAutofill();
              }}
              apiClient={apiClient}
              repository={repository}
              pageDocument={pageDocument}
              unsupportedImageUrl={unsupportedImageUrl}
              writingImageUrl={writingImageUrl}
              onClose={controller.showProfile}
            />
          </SectionDetailsProvider>
        ) : undefined
      }
    />
  );
}
