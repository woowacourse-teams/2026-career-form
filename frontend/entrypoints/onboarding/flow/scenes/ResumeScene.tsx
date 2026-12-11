import styles from "./Scene.module.css";

// Milliseconds per phase: the file, reading it, three rows filling, the result.
export const RESUME_PHASES = [1400, 1200, 700, 700, 700, 2400] as const;
// Shown without playback when motion is reduced.
export const RESUME_STILL = 5;

const ROWS = [
  ["이름", "김하늘"],
  ["학력", "한빛대학교 컴퓨터공학과"],
  ["경력", "하늘소프트 · 백엔드"],
] as const;

/** A resume file turning into filled profile rows. Values are made up. */
export function ResumeScene({ phase }: { phase: number }) {
  const count = Math.max(0, Math.min(phase - 1, ROWS.length));
  return (
    <div
      className={styles.mini}
      role="img"
      aria-label="이력서 파일을 고르면 프로필 칸이 채워지는 그림이에요."
      data-phase={phase}
    >
      <div className={styles.miniFile} data-reading={phase === 1}>
        <span className={styles.miniDoc} aria-hidden="true" />
        <b>이력서.pdf</b>
        <small>
          {phase === 0 ? "파일 고르기" : phase === 1 ? "읽는 중" : "읽기 완료"}
        </small>
      </div>
      <span className={styles.miniArrow} aria-hidden="true" />
      <div className={styles.miniRows}>
        {ROWS.map(([label, value], index) => (
          <div
            key={label}
            className={styles.miniRow}
            data-row={label}
            data-filled={index < count}
          >
            <span>{label}</span>
            <b>{index < count ? value : ""}</b>
          </div>
        ))}
        <small className={styles.miniDone} data-shown={phase >= RESUME_STILL}>
          프로필에 채워짐
        </small>
      </div>
    </div>
  );
}
