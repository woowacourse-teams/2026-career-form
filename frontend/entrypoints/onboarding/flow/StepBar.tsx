import type { ReactNode } from "react";
import styles from "./Flow.module.css";

/**
 * A step's moves, pinned to the bottom of the window so they stay in one place
 * from screen to screen: 이전 on the left, the way on at the right.
 */
export function StepBar({
  disabled = false,
  onBack,
  onSkip,
  children,
}: {
  disabled?: boolean;
  onBack: () => void;
  /** Steps that can be left without a resume, a text or a typed value. */
  onSkip?: () => void;
  children?: ReactNode;
}) {
  const quiet = `${styles.btn} ${styles.outline}`;
  return (
    <div
      className={styles.bar}
      role="group"
      aria-label="단계 이동"
      data-step-bar=""
    >
      <div className={styles.barIn}>
        <button
          type="button"
          className={quiet}
          disabled={disabled}
          onClick={onBack}
        >
          이전
        </button>
        <div className={styles.moves}>
          {onSkip && (
            <button
              type="button"
              className={quiet}
              disabled={disabled}
              onClick={onSkip}
            >
              건너뛰기
            </button>
          )}
          {children}
        </div>
      </div>
    </div>
  );
}
