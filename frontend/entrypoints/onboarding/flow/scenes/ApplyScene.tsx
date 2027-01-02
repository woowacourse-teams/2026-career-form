import { useRef } from "react";
import logo from "../../../../site/landing/assets/logo.webp";
import { SceneCursor } from "./Stage";
import styles from "./Scene.module.css";

// Milliseconds per phase: the form with the icon, move to it, press, the panel
// opens, move to 자동 기입, press, three fields fill, then the result.
export const APPLY_PHASES = [
  700, 800, 300, 600, 750, 300, 420, 420, 420, 2600,
] as const;
// Shown without playback when motion is reduced.
export const APPLY_STILL = APPLY_PHASES.length - 1;

const ROWS = [
  ["이름", "김하늘"],
  ["학교", "한빛대학교"],
  ["경력", "하늘상사"],
] as const;

/** An application tab: press the Career Form icon, then 자동 기입. */
export function ApplyScene({ phase }: { phase: number }) {
  const root = useRef<HTMLDivElement>(null);
  const target =
    phase === 0 ? "park" : phase <= 3 ? "icon" : phase <= 5 ? "fill" : "rest";
  const clicking = phase === 2 || phase === 5;
  const open = phase >= 3;
  return (
    <div
      ref={root}
      className={styles.apply}
      role="img"
      aria-label="지원서 탭에서 Career Form 아이콘을 누르고 자동 기입을 누르면 칸이 채워지는 그림이에요."
    >
      <div className={styles.applyTab}>
        <span>지원서</span>
      </div>
      <div className={styles.applyRows}>
        {ROWS.map(([label, value], index) => (
          <div key={label} data-row={label} data-filled={phase >= 6 + index}>
            {label}
            <b>
              <span>{value}</span>
            </b>
          </div>
        ))}
      </div>
      <span
        className={styles.applyIcon}
        data-cursor="icon"
        data-pressed={phase === 2}
        data-calling={phase <= 1}
        data-open={open}
      >
        <img src={logo} alt="" />
      </span>
      <div className={styles.applyPanel} data-open={open}>
        <img src={logo} alt="" />
        <span data-cursor="fill" data-pressed={phase === 5}>
          자동 기입
        </span>
      </div>
      <span className={styles.applyRest} data-cursor="rest" />
      <SceneCursor
        stage={root}
        target={target}
        phase={phase}
        clicking={clicking}
      />
    </div>
  );
}
