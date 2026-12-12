import styles from "./App.module.css";
import { TransferIcon } from "./TransferIcon";

/** Starts a resume import: one line on what it does and the button for it. */
export function ResumeFill({ onPick }: { onPick: () => void }) {
  return (
    <section className={styles.backup} aria-labelledby="resume-fill-title">
      <h2 id="resume-fill-title">이력서에서 프로필 가져오기</h2>
      <p>PDF, Markdown, TXT 이력서를 읽어 프로필을 채워요.</p>
      <div className={styles.backupActions}>
        <button
          className={styles.transferButton}
          type="button"
          onClick={onPick}
        >
          <TransferIcon kind="import" />
          이력서에서 가져오기
        </button>
      </div>
    </section>
  );
}
