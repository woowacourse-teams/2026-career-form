import { useEffect, useState, type RefObject } from "react";
import clipboardArt from "../../../site/landing/assets/C1.webp";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

/** Step 2 with a resume: choosing a file only names it; 다음 sends its text. */
export function ResumeStep({
  heading,
  file,
  busy,
  onFile,
  onPickFile,
  onPaste,
  onBack,
  onSkip,
  onNext,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  file?: File;
  busy: boolean;
  onFile: (file: File) => void;
  onPickFile: () => void;
  onPaste: () => void;
  onBack: () => void;
  onSkip: () => void;
  onNext: () => void;
}) {
  const [over, setOver] = useState(false);
  // A file dropped beside the box must not replace this tab with the file.
  useEffect(() => {
    const stay = (event: DragEvent) => event.preventDefault();
    window.addEventListener("dragover", stay);
    window.addEventListener("drop", stay);
    return () => {
      window.removeEventListener("dragover", stay);
      window.removeEventListener("drop", stay);
    };
  }, []);
  return (
    <>
      <div className={styles.body}>
        <h1 ref={heading} tabIndex={-1}>
          이력서를 넣어 주세요
        </h1>
        <div
          className={styles.drop}
          data-active={over || Boolean(file)}
          data-testid="resume-drop"
          onDragOver={() => setOver(true)}
          onDragLeave={(event) => {
            if (!event.currentTarget.contains(event.relatedTarget as Node))
              setOver(false);
          }}
          onDrop={(event) => {
            setOver(false);
            const dropped = event.dataTransfer.files[0];
            if (dropped && !busy) onFile(dropped);
          }}
        >
          <img src={clipboardArt} alt="" />
          <b role="status">{file ? file.name : "여기에 파일을 놓으세요"}</b>
          <button
            type="button"
            className={`${styles.btn} ${styles.outline}`}
            disabled={busy}
            onClick={onPickFile}
          >
            {file ? "다른 파일 고르기" : "파일 고르기"}
          </button>
          <small>PDF · MD · TXT</small>
        </div>
        <p className={styles.or}>파일이 없다면</p>
        <div className={styles.acts}>
          <button
            type="button"
            className={styles.btn}
            disabled={busy}
            onClick={onPaste}
          >
            글 붙여넣기
          </button>
        </div>
        <p className={styles.note}>글자만 전송 · 서버 저장 안 함</p>
      </div>
      <StepBar disabled={busy} onBack={onBack} onSkip={onSkip}>
        <button
          type="button"
          className={`${styles.btn} ${styles.pri}`}
          disabled={!file || busy}
          onClick={onNext}
        >
          다음
        </button>
      </StepBar>
    </>
  );
}
