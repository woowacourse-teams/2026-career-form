import { useRef } from "react";
import { RESUME_FILE_ACCEPT } from "../../src/profile/resume-import/resume-file";
import styles from "./App.module.css";

/** Starts a resume import: one line on what it does and the file dialog. */
export function ResumeFill({ onFile }: { onFile: (file: File) => void }) {
  const input = useRef<HTMLInputElement>(null);
  return (
    <section className={styles.backup} aria-labelledby="resume-fill-title">
      <h2 id="resume-fill-title">이력서로 채우기</h2>
      <p>
        PDF, Markdown, TXT 이력서를 읽어 프로필을 채워요. 저장하기 전에 내용을
        확인할 수 있어요.
      </p>
      <div className={styles.backupActions}>
        <button
          className={styles.transferButton}
          type="button"
          onClick={() => input.current?.click()}
        >
          이력서로 채우기
        </button>
      </div>
      <input
        ref={input}
        type="file"
        accept={RESUME_FILE_ACCEPT}
        hidden
        tabIndex={-1}
        aria-label="이력서 파일"
        onChange={(event) => {
          const file = event.currentTarget.files?.[0];
          event.currentTarget.value = "";
          if (file) onFile(file);
        }}
      />
    </section>
  );
}
