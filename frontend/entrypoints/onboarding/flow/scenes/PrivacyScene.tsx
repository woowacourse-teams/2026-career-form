import styles from "./Scene.module.css";

// Milliseconds per chapter: where the profile lives, what autofill sends,
// what a resume import sends.
export const PRIVACY_PHASES = [1800, 2200, 2200] as const;
// Shown without playback when motion is reduced.
export const PRIVACY_STILL = 1;

const PROFILE_ITEMS = ["이름", "연락처", "학력", "경력"] as const;

const CHAPTERS = [
  {
    summary: "프로필이 브라우저 안에 있고 서버로 가는 것이 없는 그림이에요.",
    server: "보관하는 프로필 없음",
  },
  {
    summary:
      "자동 기입 때 지원서 칸의 구조만 서버로 가고 프로필 값은 브라우저에 남는 그림이에요.",
    packet: "지원서 칸 구조",
    server: "칸의 뜻만 분석",
  },
  {
    summary:
      "이력서 파일로 가져올 때 이력서 글자가 서버로 갔다가 저장되지 않고 사라지는 그림이에요.",
    packet: "이력서 글자",
    server: "변환 뒤 저장 안 함",
  },
] as const;

/** The browser on the left, the server on the right, and what crosses between. */
export function PrivacyScene({ phase }: { phase: number }) {
  const chapter = CHAPTERS[phase] ?? CHAPTERS[0];
  return (
    <div
      className={styles.privacy}
      role="img"
      aria-label={chapter.summary}
      data-chapter={phase}
    >
      <div className={styles.pvBox} data-side="browser">
        <b>내 브라우저</b>
        <ul>
          {PROFILE_ITEMS.map((item) => (
            <li key={item}>{item}</li>
          ))}
        </ul>
        <small>프로필은 여기에만 저장</small>
      </div>
      <div className={styles.pvLane}>
        {"packet" in chapter ? (
          // Keyed by chapter so the travel animation restarts on each one.
          <span key={phase} className={styles.pvPacket} data-packet="">
            {chapter.packet}
          </span>
        ) : (
          <span className={styles.pvIdle} data-idle="">
            보내는 것 없음
          </span>
        )}
        {phase === 1 && (
          <span className={styles.pvKept} data-kept="">
            프로필 값은 그대로
          </span>
        )}
      </div>
      <div className={styles.pvBox} data-side="server">
        <b>서버</b>
        <p>{chapter.server}</p>
      </div>
    </div>
  );
}
