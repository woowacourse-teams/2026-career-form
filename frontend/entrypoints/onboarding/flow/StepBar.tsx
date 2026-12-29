import type { ReactNode } from "react";
import styles from "./Flow.module.css";

/**
 * A step's moves, the last row of the step's card, so they never cover its
 * content. 이전 holds the left end and the other moves line up on the right.
 */
export function StepBar({
  label = "단계 이동",
  children,
}: {
  label?: string;
  children: ReactNode;
}) {
  return (
    <div
      className={styles.bar}
      role="group"
      aria-label={label}
      data-step-bar=""
    >
      <div className={styles.barIn}>{children}</div>
    </div>
  );
}
