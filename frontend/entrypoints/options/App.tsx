import { useEffect, useMemo, useRef, useState } from "react";

import type { TrackEvent } from "../../src/analytics/events";
import { trackExtensionEvent } from "../../src/analytics/extension-tracker";
import type { LayoutPreference } from "../../src/profile/model";
import type { ProfileRepository } from "../../src/profile/profile-repository";
import { useProfileSaveTracking } from "../../src/analytics/use-profile-save-tracking";
import { AttachmentManager, AttachmentSlotControl } from "./AttachmentManager";
import { DeveloperSettings } from "./DeveloperSettings";
import { ProfileBackup } from "./ProfileBackup";
import { ResumeFill } from "./ResumeFill";
import { ResumeImport } from "../../src/profile/resume-import/ResumeImport";
import {
  RESUME_FILE_ACCEPT,
  type ResumeText,
} from "../../src/profile/resume-import/resume-file";
import type { ResumeDraftResult } from "../../src/profile/resume-import/resume-import-client";
import { ProfileWorkspace } from "./ProfileWorkspace";
import type { FieldAccessoryTarget } from "../../src/profile/components/ProfileForm";
import { useProfileEditor } from "../../src/profile/hooks/use-profile-editor";
import {
  parseProfileImport,
  serializeProfileExport,
} from "../../src/profile/profile-transfer";
import { PROFILE_CATEGORIES } from "../../src/profile/field-definitions";
import { categoryFilledCount } from "../../src/profile/editor-presentation";
import { ChromeProfileStorage } from "../../src/storage/chrome-profile-storage";
import { ChromeAttachmentStorage } from "../../src/attachments/attachment-storage";
import {
  evidenceSlot,
  type AttachmentStore,
} from "../../src/attachments/model";
import {
  evidenceEntries,
  hasEvidence,
} from "../../src/attachments/evidence-entries";
import styles from "./App.module.css";

interface AppProps {
  track?: TrackEvent;
  repository?: ProfileRepository;
  attachmentStore?: AttachmentStore;
  confirmDelete?: (message: string) => boolean;
  confirmImport?: (message: string) => boolean;
  confirmReload?: (message: string) => boolean;
  downloadProfile?: (fileName: string, contents: string) => void;
  readResumeText?: (file: File) => Promise<ResumeText>;
  requestResumeDraft?: (text: string) => Promise<ResumeDraftResult>;
}

const SAVE_STATUS_LABEL = {
  idle: "자동 저장",
  saving: "저장 중",
  saved: "저장됨",
  error: "저장 실패",
  conflict: "최신 프로필 확인 필요",
} as const;

function downloadProfile(fileName: string, contents: string) {
  const url = URL.createObjectURL(
    new Blob([contents], { type: "application/json" }),
  );
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
}

export function App({
  track: injectedTrack = trackExtensionEvent,
  repository: injectedRepository,
  attachmentStore: injectedAttachmentStore,
  confirmDelete = (message) => globalThis.confirm(message),
  confirmImport = (message) => globalThis.confirm(message),
  confirmReload = (message) => globalThis.confirm(message),
  downloadProfile: injectedDownloadProfile = downloadProfile,
  readResumeText,
  requestResumeDraft,
}: AppProps) {
  const repository = useMemo(
    () => injectedRepository ?? new ChromeProfileStorage(),
    [injectedRepository],
  );
  const attachmentStore = useMemo(
    () => injectedAttachmentStore ?? new ChromeAttachmentStorage(),
    [injectedAttachmentStore],
  );
  const { repository: trackedRepository, track } = useProfileSaveTracking(
    repository,
    injectedTrack,
    "options",
  );
  const editor = useProfileEditor(trackedRepository);
  const evidenceIds =
    editor.loadStatus === "ready"
      ? evidenceEntries(editor.profile)
          .map((entry) => entry.entryId)
          .join("\n")
      : undefined;
  useEffect(() => {
    // Evidence files follow their profile entry; drop them once it is gone.
    if (evidenceIds === undefined) return;
    void attachmentStore
      .pruneEvidence(evidenceIds ? evidenceIds.split("\n") : [])
      .catch(() => undefined);
  }, [attachmentStore, evidenceIds]);
  const [layout, setLayout] = useState<LayoutPreference | null>(null);
  const [layoutSaveFailed, setLayoutSaveFailed] = useState(false);
  const [transferFeedback, setTransferFeedback] = useState<{
    kind: "status" | "error";
    message: string;
  } | null>(null);
  const [resume, setResume] = useState<{ file: File; id: number }>();
  const [resumeSavedCount, setResumeSavedCount] = useState<number>();
  const resumeInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    repository
      .loadLayout()
      .then(setLayout)
      .catch(() => setLayout("a"));
  }, [repository]);

  if (editor.loadStatus === "error") {
    return (
      <div className={styles.loadError} role="alert">
        <h1>프로필을 불러오지 못했습니다</h1>
        <p>저장된 프로필은 변경되지 않았습니다. 다시 불러와 주세요.</p>
        <button type="button" onClick={editor.retryLoad}>
          다시 불러오기
        </button>
      </div>
    );
  }

  if (editor.loadStatus === "loading" || layout === null) {
    return (
      <p className={styles.loading} role="status">
        프로필을 불러오는 중입니다.
      </p>
    );
  }

  const changeLayout = (nextLayout: LayoutPreference) => {
    setLayout(nextLayout);
    setLayoutSaveFailed(false);
    void repository
      .saveLayout(nextLayout)
      .catch(() => setLayoutSaveFailed(true));
  };
  const exportProfile = () => {
    track("profile_export_clicked", { surface: "options" });
    setResumeSavedCount(undefined);
    injectedDownloadProfile(
      "career-form-profile-v1.json",
      serializeProfileExport(editor.profile),
    );
    setTransferFeedback({
      kind: "status",
      message:
        "백업 파일을 저장했습니다. 첨부 파일은 백업 파일에 포함되지 않습니다.",
    });
  };
  const importProfile = async (file: File) => {
    try {
      setResumeSavedCount(undefined);
      const importedProfile = parseProfileImport(await file.text());
      if (!confirmImport("현재 프로필 전체를 덮어씁니다. 계속할까요?")) return;

      const saved = await editor.replaceProfile(importedProfile);
      setTransferFeedback(
        saved
          ? { kind: "status", message: "백업 파일로 프로필을 복원했습니다." }
          : {
              kind: "error",
              message: "프로필을 저장하지 못했습니다. 다시 시도해 주세요.",
            },
      );
    } catch (error) {
      setTransferFeedback({
        kind: "error",
        message:
          error instanceof Error
            ? error.message
            : "백업 파일을 읽을 수 없습니다.",
      });
    }
  };
  // Opens the OS file dialog from the click; the input outlives the import view.
  const pickResume = () => resumeInput.current?.click();
  // A pending edit is saved first, so the import merges into the latest profile.
  const startResumeImport = async (file: File) => {
    setTransferFeedback(null);
    setResumeSavedCount(undefined);
    if (!(await editor.replaceProfile(editor.profile))) {
      setTransferFeedback({
        kind: "error",
        message:
          "편집 중인 내용을 저장하지 못해 이력서를 가져오지 않았습니다. 다시 시도해 주세요.",
      });
      return;
    }
    setResume((current) => ({ file, id: (current?.id ?? 0) + 1 }));
  };
  const filledCategoryCount = PROFILE_CATEGORIES.filter(
    (category) => categoryFilledCount(category, editor.profile) > 0,
  ).length;
  const formProps = {
    profile: editor.profile,
    onAddEntry: editor.addEntry,
    onRemoveEntry: editor.removeEntry,
    onUpdateEntry: editor.updateEntry,
    onUpdateSingle: editor.updateSingle,
    onSelectAddress: editor.selectAddress,
    confirmDelete,
    fieldAccessory: ({ sectionId, entryId, fieldId }: FieldAccessoryTarget) =>
      hasEvidence(sectionId, fieldId)
        ? {
            label: "증빙 첨부",
            content: (
              <AttachmentSlotControl
                key={`evidence-${entryId}`}
                store={attachmentStore}
                slot={evidenceSlot(entryId)}
                label="증빙"
                confirmDelete={confirmDelete}
              />
            ),
          }
        : null,
  };

  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <div className={styles.titleGroup}>
          <h1>프로필 관리</h1>
          <span className={styles.titleCount} title="입력한 범주 / 전체 범주">
            {filledCategoryCount}/{PROFILE_CATEGORIES.length}
          </span>
        </div>
        <div className={styles.toolbar}>
          <div
            className={styles.saveState}
            data-status={editor.saveStatus}
            role="status"
            aria-live="polite"
          >
            {SAVE_STATUS_LABEL[editor.saveStatus]}
            {editor.saveStatus === "error" && (
              <button type="button" onClick={() => void editor.retrySave()}>
                다시 시도
              </button>
            )}
          </div>
        </div>
      </header>

      {editor.saveStatus === "conflict" && (
        <div className={styles.transferError} role="alert">
          <p>
            다른 화면에서 프로필이 변경되었습니다. 현재 편집은 저장하지
            않았습니다. 최신 프로필을 다시 불러온 뒤 편집해 주세요.
          </p>
          <button
            type="button"
            disabled={editor.isReloading}
            onClick={() => {
              if (
                confirmReload(
                  "저장되지 않은 편집이 사라집니다. 최신 프로필을 다시 불러올까요?",
                )
              ) {
                setTransferFeedback(null);
                void editor.reloadLatest();
              }
            }}
          >
            {editor.isReloading ? "불러오는 중…" : "최신 프로필 다시 불러오기"}
          </button>
          {editor.reloadFailed && (
            <p>
              최신 프로필을 불러오지 못했습니다. 편집 내용은 유지됩니다. 다시
              시도해 주세요.
            </p>
          )}
        </div>
      )}

      {transferFeedback && (
        <p
          className={
            transferFeedback.kind === "error"
              ? styles.transferError
              : styles.transferStatus
          }
          role={transferFeedback.kind === "error" ? "alert" : "status"}
        >
          {transferFeedback.message}
        </p>
      )}

      <input
        ref={resumeInput}
        type="file"
        accept={RESUME_FILE_ACCEPT}
        hidden
        tabIndex={-1}
        aria-label="이력서 파일"
        onChange={(event) => {
          const file = event.currentTarget.files?.[0];
          event.currentTarget.value = "";
          if (file) void startResumeImport(file);
        }}
      />
      {resumeSavedCount !== undefined && (
        <p
          className={styles.transferStatus}
          role="status"
          aria-label="이력서 가져오기 결과"
        >
          이력서에서 {resumeSavedCount}개 항목을 프로필에 채웠습니다.
        </p>
      )}

      {resume ? (
        <main className={styles.resumeImport} aria-label="이력서로 채우기 화면">
          <ResumeImport
            key={resume.id}
            file={resume.file}
            repository={trackedRepository}
            analytics={{ track, properties: { surface: "options" } }}
            readText={readResumeText}
            requestDraft={requestResumeDraft}
            onPickFile={pickResume}
            onClose={() => setResume(undefined)}
            onSaved={(_, count) => {
              void editor.reloadLatest().then(() => {
                setResume(undefined);
                setResumeSavedCount(count);
              });
            }}
          />
        </main>
      ) : (
        <>
          {/* Above the form, so filling from a resume and the backup need no scroll. */}
          <div className={styles.tools}>
            <ResumeFill onPick={pickResume} />
            <ProfileBackup
              onSave={exportProfile}
              onPickRestore={() =>
                track("profile_import_clicked", { surface: "options" })
              }
              onRestore={(file) => void importProfile(file)}
            />
          </div>
          <div
            className={styles.layoutSwitch}
            role="group"
            aria-label="프로필 레이아웃 선택"
          >
            {(["a", "b"] as const).map((candidate) => (
              <button
                key={candidate}
                type="button"
                aria-pressed={layout === candidate}
                onClick={() => changeLayout(candidate)}
              >
                {candidate === "a" ? "항목별 보기" : "전체 보기"}
              </button>
            ))}
          </div>
          {layoutSaveFailed && (
            <p className={styles.preferenceError} role="alert">
              레이아웃 선택을 저장하지 못했습니다. 현재 화면에서는 선택한
              레이아웃을 계속 사용할 수 있습니다.
            </p>
          )}

          <ProfileWorkspace
            layout={layout}
            formProps={formProps}
            sidebarFooter={<DeveloperSettings />}
            attachmentPanel={
              <AttachmentManager
                store={attachmentStore}
                confirmDelete={confirmDelete}
              />
            }
          />
        </>
      )}
    </div>
  );
}
