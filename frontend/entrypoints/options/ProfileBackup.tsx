import { useRef } from "react";
import styles from "./App.module.css";
import { TransferIcon } from "./TransferIcon";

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
    <section className={styles.toolCard} aria-labelledby="profile-backup-title">
      <h2 id="profile-backup-title">백업</h2>
      <p>프로필을 파일로 보관했다가 다른 브라우저에서 불러와요.</p>
      <div className={styles.toolActions}>
        <button
          className={styles.transferButton}
          type="button"
          onClick={onSave}
        >
          <TransferIcon kind="export" />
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
          <TransferIcon kind="import" />
          백업 파일 불러오기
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
