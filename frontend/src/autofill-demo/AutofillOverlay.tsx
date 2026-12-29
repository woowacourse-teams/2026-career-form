import { useEffect, useMemo, useRef } from "react";

import { RuntimeAnalysisApiClient } from "../autofill/api/runtime-client";
import type { AnalysisApiClient } from "../autofill/api/types";
import { AutofillWorkflow } from "../autofill/workflow/AutofillWorkflow";
import type { ProfileRepository } from "../profile/profile-repository";
import { ChromeProfileStorage } from "../storage/chrome-profile-storage";
import { ChromeAttachmentStorage } from "../attachments/attachment-storage";
import type { AttachmentStore } from "../attachments/model";
import type { ResultRecord } from "../autofill/workflow/result-summary";
import styles from "./AutofillOverlay.module.css";

interface AutofillOverlayProps {
  returnInHeader?: boolean;
  passive?: boolean;
  onClose(): void;
  apiClient?: AnalysisApiClient;
  repository?: Pick<ProfileRepository, "load">;
  attachmentStore?: AttachmentStore;
  pageDocument?: Document;
  unsupportedImageUrl?: string;
  writingImageUrl?: string;
  /** Kept mounted but out of view, so its result can be shown again. */
  hidden?: boolean;
  onResultReady?(ready: boolean): void;
  /** Present where the host can start a fresh run from the result screen. */
  onRestart?(): void;
  /** Reports what the result shows, for the host to keep in memory. */
  onResultRecord?(record: ResultRecord): void;
}

export function AutofillOverlay({
  returnInHeader = false,
  passive = false,
  onClose,
  apiClient: injectedApiClient,
  repository: injectedRepository,
  attachmentStore: injectedAttachmentStore,
  pageDocument = document,
  unsupportedImageUrl,
  writingImageUrl,
  hidden = false,
  onResultReady,
  onRestart,
  onResultRecord,
}: AutofillOverlayProps) {
  const apiClient = useMemo(
    () => injectedApiClient ?? new RuntimeAnalysisApiClient(),
    [injectedApiClient],
  );
  const repository = useMemo(
    () => injectedRepository ?? new ChromeProfileStorage(),
    [injectedRepository],
  );
  const attachmentStore = useMemo(
    () => injectedAttachmentStore ?? new ChromeAttachmentStorage(),
    [injectedAttachmentStore],
  );
  const region = useRef<HTMLElement>(null);
  useEffect(() => {
    if (!passive && !hidden) region.current?.focus();
  }, [passive, hidden]);

  return (
    <section
      ref={region}
      className={`${styles.panel} ${returnInHeader ? styles.headerReturn : ""}`}
      role="region"
      aria-label="지원서 자동 기입"
      tabIndex={-1}
      onKeyDown={(event) => {
        if (event.key !== "Escape") return;
        event.preventDefault();
        event.stopPropagation();
        onClose();
      }}
    >
      {!returnInHeader && (
        <div className={styles.toolbar}>
          <button type="button" onClick={onClose}>
            <span aria-hidden="true">←</span>
            수동 복사로 돌아가기
          </button>
        </div>
      )}
      <div className={styles.body}>
        <AutofillWorkflow
          exitInToolbar
          apiClient={apiClient}
          repository={repository}
          attachmentStore={attachmentStore}
          pageDocument={pageDocument}
          unsupportedImageUrl={unsupportedImageUrl}
          writingImageUrl={writingImageUrl}
          hidden={hidden}
          onResultReady={onResultReady}
          onRestart={onRestart}
          onResultRecord={onResultRecord}
          onExit={onClose}
        />
      </div>
    </section>
  );
}
