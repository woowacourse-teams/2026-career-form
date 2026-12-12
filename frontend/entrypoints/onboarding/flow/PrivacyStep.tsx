import { useState, type RefObject } from "react";
import { usePrefersReducedMotion } from "../../../site/landing/scroll";
import {
  PauseButton,
  PRIVACY_PHASES,
  PRIVACY_STILL,
  PrivacyScene,
  sceneStyles,
  useLoopTimeline,
} from "./scenes";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

// Draft wording: the final privacy copy is confirmed by a person (CF-547).
const facts = [
  ["프로필은 이 브라우저에만 저장돼요", "서버에는 보관하지 않아요."],
  [
    "자동 기입할 때는 지원서 칸의 구조만 보내요",
    "이름, 연락처 같은 내 정보와 지원서에 적힌 값은 보내지 않아요.",
  ],
  [
    "이력서 파일로 가져올 때만 글자를 보내요",
    "프로필로 바꾸는 데만 쓰고 서버에 저장하지 않아요.",
  ],
] as const;

/** Step 1: where personal information lives and what leaves the browser. */
export function PrivacyStep({
  heading,
  onNext,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  onNext: () => void;
}) {
  const reduced = usePrefersReducedMotion();
  const [paused, setPaused] = useState(false);
  const phase = useLoopTimeline(PRIVACY_PHASES, {
    paused,
    still: reduced ? PRIVACY_STILL : undefined,
  });
  return (
    <div className={`${styles.stage} ${styles.one}`}>
      <section className={styles.card}>
        <div className={styles.hg}>
          <p className={styles.eye}>시작하기 전에</p>
          <h1 ref={heading} tabIndex={-1}>
            내 정보가 어디에 있는지 먼저 알려드려요
          </h1>
          <p className={styles.lead}>
            Career Form은 내 정보를 내 브라우저에 두고 써요.
          </p>
        </div>
        <div className={`${styles.duo} ${styles.wideScene}`}>
          <div className={styles.col}>
            <ol className={styles.how} aria-label="개인정보 안내">
              {facts.map(([title, detail], index) => (
                <li
                  key={title}
                  aria-current={index === phase ? "step" : undefined}
                >
                  <div>
                    <b>{title}</b>
                    <span>{detail}</span>
                  </div>
                </li>
              ))}
            </ol>
            <p className={styles.sm}>
              새 공고 알림을 켜 두면 알림을 받을 주소와 고른 직무는 서버에
              저장돼요.
            </p>
          </div>
          <div className={styles.col}>
            <div data-testid="privacy-scene" data-paused={paused || undefined}>
              <PrivacyScene phase={phase} />
            </div>
            <div className={sceneStyles.sceneFoot}>
              <p className={styles.sm}>이해를 돕는 그림이에요.</p>
              {!reduced && (
                <PauseButton
                  paused={paused}
                  onToggle={() => setPaused((value) => !value)}
                />
              )}
            </div>
          </div>
        </div>
      </section>
      <StepBar>
        <button
          type="button"
          className={`${styles.btn} ${styles.pri}`}
          onClick={onNext}
        >
          다음
        </button>
      </StepBar>
    </div>
  );
}
