import styles from "./Scene.module.css";

// Milliseconds per phase: the empty form, pressing 자동 기입, each field, the result.
export const FORM_PHASES = [1400, 700, 800, 800, 2400] as const;
// Shown without playback when motion is reduced.
export const FORM_STILL = 4;

/**
 * An application form on one side and the Career Form button on the other:
 * what was typed here lands in the form's own fields.
 */
export function FormScene({
  phase,
  name,
  email,
}: {
  phase: number;
  name: string;
  email: string;
}) {
  const rows = [
    ["이름", name.trim() || "홍길동"],
    ["이메일", email.trim() || "name@example.com"],
  ] as const;
  const count = Math.max(0, Math.min(phase - 1, rows.length));
  return (
    <div
      className={styles.mini}
      role="img"
      aria-label="지원서 옆에서 자동 기입을 누르면 이름과 이메일 칸이 채워지는 그림이에요."
      data-phase={phase}
    >
      <div className={styles.miniRows}>
        <small className={styles.miniTitle}>채용 지원서</small>
        {rows.map(([label, value], index) => (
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
      </div>
      <div className={styles.miniPanel}>
        <small className={styles.miniTitle}>Career Form</small>
        <span
          className={styles.miniButton}
          data-autofill=""
          data-pressed={phase === 1}
        >
          자동 기입
        </span>
        <small className={styles.miniDone} data-shown={phase >= FORM_STILL}>
          입력 완료 2
        </small>
      </div>
    </div>
  );
}
