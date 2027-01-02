import type { RefObject } from "react";
import { FILL_PHASES, FILL_STILL, FillScene, ScenePlayer } from "./scenes";
import styles from "./Flow.module.css";

/** Step 1: what Career Form does, and which way in suits the reader. */
export function IntroStep({
  heading,
  onResume,
  onManual,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  onResume: () => void;
  onManual: () => void;
}) {
  return (
    <div className={styles.split}>
      <div className={styles.hello}>
        <h1 ref={heading} tabIndex={-1}>
          안녕하세요, <span className={styles.line}>Career Form이에요</span>
        </h1>
        <p>지원서 칸을 대신 채워 드려요</p>
      </div>
      <div className={styles.ask}>
        <h2>이력서가 있나요?</h2>
        <p>있으면 프로필을 한 번에 채워요</p>
        <button
          type="button"
          className={`${styles.btn} ${styles.pri}`}
          onClick={onResume}
        >
          네, 이력서로 채울게요
        </button>
        <button
          type="button"
          className={`${styles.btn} ${styles.outline}`}
          onClick={onManual}
        >
          아니요, 직접 입력할게요
        </button>
      </div>
      <div
        className={styles.picture}
        role="group"
        aria-label="지원서에서 자동 기입을 누르면 칸이 채워지는 예시"
      >
        <ScenePlayer
          phases={FILL_PHASES}
          still={FILL_STILL}
          caption="예시 그림"
        >
          {(phase) => <FillScene phase={phase} />}
        </ScenePlayer>
      </div>
    </div>
  );
}
