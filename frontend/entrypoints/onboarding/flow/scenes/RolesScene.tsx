import styles from "./Scene.module.css";

// Milliseconds per phase: every posting, picking a role, the filtered list,
// the alert.
export const ROLES_PHASES = [1500, 1200, 1500, 2600] as const;
// Shown without playback when motion is reduced.
export const ROLES_STILL = 3;

const CHIPS = ["백엔드", "디자인", "마케팅"] as const;
const PICKED = "백엔드";
const POSTINGS = [
  ["백엔드", "백엔드 개발자"],
  ["디자인", "프로덕트 디자이너"],
  ["마케팅", "콘텐츠 마케터"],
] as const;

/** Picking a role narrows the postings that raise an alert. Names are made up. */
export function RolesScene({ phase }: { phase: number }) {
  const picked = phase >= 1;
  const narrowed = phase >= 2;
  return (
    <div
      className={`${styles.mini} ${styles.miniStack}`}
      role="img"
      aria-label="직무를 고르면 그 직무의 새 공고만 알림으로 오는 그림이에요."
      data-phase={phase}
    >
      <div className={styles.miniChips}>
        {CHIPS.map((chip) => (
          <span
            key={chip}
            className={styles.miniChip}
            data-chip={chip}
            data-on={picked && chip === PICKED}
          >
            {chip}
          </span>
        ))}
      </div>
      <div className={styles.miniRows}>
        {POSTINGS.map(([role, title]) => (
          <div
            key={role}
            className={styles.miniPosting}
            data-posting=""
            data-dim={narrowed && role !== PICKED}
          >
            <small>새 공고</small>
            <b>{title}</b>
          </div>
        ))}
      </div>
      <div
        className={styles.miniToast}
        data-toast=""
        data-shown={phase >= ROLES_STILL}
      >
        <small>Chrome 알림</small>
        <b>새 공고 · 백엔드 개발자</b>
      </div>
    </div>
  );
}
