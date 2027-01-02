import { useMemo, useState, type RefObject } from "react";
import { createPortal } from "react-dom";
import type { TrackEvent } from "../../../src/analytics/events";
import type { ProfileRepository } from "../../../src/profile/profile-repository";
import { ResumeImport } from "../../../src/profile/resume-import/ResumeImport";
import type {
  ResumeFileType,
  ResumeRejection,
  ResumeText,
} from "../../../src/profile/resume-import/resume-file";
import type { ResumeDraftResult } from "../../../src/profile/resume-import/resume-import-client";
import { MissingFields, type Extra } from "./MissingFields";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

/** Step 3: the draft made from the resume, its gaps, and the save. */
export function ReviewStep({
  heading,
  file,
  repository,
  track,
  readText,
  requestDraft,
  onPickFile,
  onRejected,
  onSaved,
  onBack,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  file: File;
  repository: ProfileRepository;
  track: TrackEvent;
  readText?: (file: File) => Promise<ResumeText>;
  requestDraft?: (text: string) => Promise<ResumeDraftResult>;
  onPickFile: () => void;
  onRejected: (reason: ResumeRejection, fileType?: ResumeFileType) => void;
  onSaved: () => void;
  onBack: () => void;
}) {
  const [found, setFound] = useState<number>();
  const [extra, setExtra] = useState<Extra>({});
  // The save button belongs to the import but sits in the step bar.
  const [slot, setSlot] = useState<HTMLElement | null>(null);
  const analytics = useMemo(
    () => ({ track, properties: { surface: "extension_onboarding" as const } }),
    [track],
  );
  return (
    <>
      <div className={styles.body}>
        <h1 ref={heading} tabIndex={-1} aria-live="polite">
          {found === undefined
            ? "이력서 확인"
            : found
              ? `${found}개 찾았어요`
              : "찾은 정보가 없어요"}
        </h1>
        <section className={styles.card}>
          <ResumeImport
            file={file}
            repository={repository}
            analytics={analytics}
            readText={readText}
            requestDraft={requestDraft}
            onPickFile={onPickFile}
            onRejected={onRejected}
            onReview={setFound}
            reviewFooter={(review) => (
              <>
                <MissingFields
                  review={review}
                  extra={extra}
                  onExtra={setExtra}
                />
                {slot &&
                  createPortal(
                    <button
                      type="button"
                      className={`${styles.btn} ${styles.pri}`}
                      disabled={
                        review.saving ||
                        !(review.chosenCount || Object.keys(extra).length)
                      }
                      aria-busy={review.saving}
                      onClick={() => review.save(extra)}
                    >
                      프로필에 저장
                    </button>,
                    slot,
                  )}
              </>
            )}
            onClose={onBack}
            onSaved={onSaved}
          />
        </section>
      </div>
      <StepBar onBack={onBack}>
        <span ref={setSlot} className={styles.slot} />
      </StepBar>
    </>
  );
}
