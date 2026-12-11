import styles from "./App.module.css";

/** Starts a resume import: one line on what it does and the button for it. */
export function ResumeFill({ onPick }: { onPick: () => void }) {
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
          onClick={onPick}
        >
          이력서로 채우기
        </button>
      </div>
    </section>
  );
}
