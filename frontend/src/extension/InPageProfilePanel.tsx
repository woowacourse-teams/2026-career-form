import { SectionDetailsProvider } from "../autofill/workflow/section-details";
import { useEffect, useMemo, useSyncExternalStore } from "react";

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
import { ResultRecordView } from "./ResultRecordView";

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
  const { mode, run, resultReady, results, recordRun } = useSyncExternalStore(
    controller.subscribe,
    controller.getSnapshot,
  );
  const hidden = mode !== "autofill";
  const opened =
    mode === "record"
      ? results.find((result) => result.run === recordRun)
      : undefined;
  const keptResults = useMemo(
    () =>
      results.map(({ run: keptRun, at, record }) => ({
        run: keptRun,
        at,
        completed: record.completed,
        pending: record.pending,
        // Only the current run still has its result screen to show again.
        live: resultReady && keptRun === run,
      })),
    [results, resultReady, run],
  );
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
      keptResults={keptResults}
      autofillTitle={opened ? "기입 결과" : undefined}
      openResult={controller.openResult}
      autofillHidden={mode === "profile"}
      autofillView={
        !hidden || resultReady || opened ? (
          <>
            {(!hidden || resultReady) && (
              // The workflow stays mounted behind a record, as behind the profile.
              <div data-live-result hidden={hidden}>
                <SectionDetailsProvider value>
                  <AutofillOverlay
                    key={run}
                    returnInHeader
                    hidden={hidden}
                    onResultReady={controller.setResultReady}
                    onResultRecord={(record) =>
                      controller.recordResult(run, record, Date.now())
                    }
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
              </div>
            )}
            {opened && (
              <ResultRecordView
                key={opened.run}
                at={opened.at}
                record={opened.record}
                pageDocument={pageDocument}
              />
            )}
          </>
        ) : undefined
      }
    />
  );
}
