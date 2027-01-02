import { useLayoutEffect, useRef } from "react";
import styles from "./Scene.module.css";

// Made-up values: [profile field, words in the text].
const FIELDS = [
  ["이름", "김하늘"],
  ["학교", "한빛대학교"],
  ["전공", "컴퓨터공학과"],
  ["회사", "하늘상사"],
  ["직무", "백엔드 개발자"],
  ["자격증", "정보처리기사"],
] as const;
// Milliseconds per phase: the text, one phase per field, then the result.
export const EXTRACT_PHASES = [
  700, 850, 850, 850, 850, 850, 850, 2600,
] as const;
// Shown without playback when motion is reduced.
export const EXTRACT_STILL = EXTRACT_PHASES.length - 1;

/** Words lifted out of a pasted text, one by one, into their profile fields. */
export function ExtractScene({ phase }: { phase: number }) {
  const root = useRef<HTMLDivElement>(null);
  const chip = useRef<HTMLSpanElement>(null);
  const moving = phase >= 1 && phase <= FIELDS.length ? phase - 1 : undefined;
  useLayoutEffect(() => {
    const scene = root.current;
    const word = scene?.querySelector(`[data-word="${moving}"]`);
    const field = scene?.querySelector(`[data-to="${moving}"]`);
    // jsdom has no Web Animations; the fields still fill there.
    if (!scene || !word || !field || !chip.current?.animate) return;
    const origin = scene.getBoundingClientRect();
    const at = (element: Element) => {
      const box = element.getBoundingClientRect();
      return `translate(${box.left - origin.left}px, ${box.top - origin.top}px)`;
    };
    const flight = chip.current.animate(
      [
        { opacity: 1, transform: at(word) },
        { opacity: 1, transform: `${at(word)} scale(1.06)`, offset: 0.25 },
        { opacity: 1, transform: at(field) },
      ],
      { duration: 620, easing: "cubic-bezier(0.45, 0.05, 0.25, 1)" },
    );
    return () => flight.cancel();
  }, [moving]);
  const word = (index: number) => (
    <mark data-word={index} data-lit={phase > index}>
      {FIELDS[index][1]}
    </mark>
  );
  return (
    <div
      ref={root}
      className={styles.extract}
      role="img"
      aria-label="붙여넣은 글에서 이름과 학교, 경력을 찾아 프로필 칸에 넣는 그림이에요."
    >
      <small>내 글</small>
      <p>
        # {word(0)}
        <br />
        {word(1)} {word(2)} 졸업
        <br />
        {word(3)}에서 {word(4)}로 근무
        <br />- {word(5)}
      </p>
      <small>내 프로필</small>
      <div className={styles.extractFields}>
        {FIELDS.map(([label, value], index) => (
          <div key={label} data-row={label} data-filled={phase > index}>
            {label}
            <b data-to={index} data-landing={moving === index}>
              {value}
            </b>
          </div>
        ))}
      </div>
      <span ref={chip} className={styles.chip}>
        {moving === undefined ? "" : FIELDS[moving][1]}
      </span>
    </div>
  );
}
