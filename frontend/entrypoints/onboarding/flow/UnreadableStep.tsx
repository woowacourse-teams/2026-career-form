import type { RefObject } from "react";
import glassArt from "../../../site/landing/assets/C2.webp";
import { rejectionMessage } from "../../../src/profile/resume-import/ResumeImport";
import type {
  ResumeFileType,
  ResumeRejection,
} from "../../../src/profile/resume-import/resume-file";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

export interface Rejection {
  name: string;
  reason: ResumeRejection;
  fileType?: ResumeFileType;
}

function hint({ reason, fileType }: Rejection): string {
  if (reason === "unsupported_type") return "PDF로 저장해서 넣어도 돼요";
  if (reason === "no_text" && fileType === "pdf")
    return "글자를 선택할 수 있는 PDF만 읽을 수 있어요";
  return rejectionMessage(reason, fileType);
}

/** Step 2 when the chosen file cannot be read; its text was not sent. */
export function UnreadableStep({
  heading,
  rejection,
  busy,
  onPickFile,
  onPaste,
  onBack,
  onSkip,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  rejection: Rejection;
  busy: boolean;
  onPickFile: () => void;
  onPaste: () => void;
  onBack: () => void;
  onSkip: () => void;
}) {
  return (
    <>
      <div className={styles.body}>
        <h1 ref={heading} tabIndex={-1}>
          이 파일은 읽을 수 없어요
        </h1>
        <div className={`${styles.drop} ${styles.solid}`}>
          <img src={glassArt} alt="" />
          <span className={styles.file}>{rejection.name}</span>
          <b>글을 복사해 붙여넣어 주세요</b>
          <small>{hint(rejection)}</small>
        </div>
        <div className={styles.acts}>
          <button
            type="button"
            className={styles.btn}
            disabled={busy}
            onClick={onPickFile}
          >
            다른 파일 고르기
          </button>
          <button
            type="button"
            className={`${styles.btn} ${styles.pri}`}
            disabled={busy}
            onClick={onPaste}
          >
            글 붙여넣기
          </button>
        </div>
      </div>
      <StepBar disabled={busy} onBack={onBack} onSkip={onSkip} />
    </>
  );
}
