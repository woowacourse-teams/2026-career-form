import { useRef } from "react";
import styles from "./App.module.css";

/**
 * Saving the profile to a file and restoring it from one, with a line that
 * says what the pair is for. The file dialog opens from the visible button.
 */
export function ProfileBackup({
  onSave,
  onPickRestore,
  onRestore,
}: {
  onSave: () => void;
  /** Called when the restore button is pressed, before the dialog opens. */
  onPickRestore: () => void;
  onRestore: (file: File) => void;
}) {
  const input = useRef<HTMLInputElement>(null);
  return (
    <section className={styles.backup} aria-labelledby="profile-backup-title">
      <h2 id="profile-backup-title">백업</h2>
      <p>
        프로필을 파일로 보관해 두었다가 다른 브라우저나 기기에서 그대로 되돌릴
        수 있어요.
      </p>
      <div className={styles.backupActions}>
        <button
          className={styles.transferButton}
          type="button"
          onClick={onSave}
        >
          백업 파일 저장
        </button>
        <button
          className={styles.transferButton}
          type="button"
          onClick={() => {
            onPickRestore();
            input.current?.click();
          }}
        >
          백업 파일로 복원
        </button>
      </div>
      <input
        ref={input}
        className={styles.importInput}
        type="file"
        tabIndex={-1}
        accept=".json,application/json"
        aria-label="프로필 백업 파일"
        onChange={(event) => {
          const file = event.currentTarget.files?.[0];
          event.currentTarget.value = "";
          if (file) onRestore(file);
        }}
      />
    </section>
  );
}
