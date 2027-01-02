import {
  PATH_LABELS,
  stepIndex,
  type OnboardingPath,
  type OnboardingStep,
} from "./steps";
import styles from "./Flow.module.css";

const Check = () => (
  <svg
    viewBox="0 0 16 16"
    width="14"
    height="14"
    fill="none"
    stroke="currentColor"
    strokeWidth="2.5"
    strokeLinecap="round"
    strokeLinejoin="round"
  >
    <path d="M3.5 8.25 6.75 11.5 12.5 4.5" />
  </svg>
);

/**
 * Where the reader is on the chosen path. Steps passed by skipping carry a
 * dash instead of a check. Narrow screens read the caption only.
 */
export function ProgressRail({
  step,
  path,
}: {
  step: OnboardingStep;
  path: OnboardingPath;
}) {
  const labels = PATH_LABELS[path];
  const index = stepIndex(step, path);
  return (
    <nav aria-label="진행 상황">
      <p className={styles.cap}>
        <b>
          {index + 1} / {labels.length}
        </b>
        {labels[index]}
      </p>
      <ol className={styles.rail}>
        {labels.map((label, i) => {
          const state =
            i === index
              ? "now"
              : i > index
                ? "next"
                : step === "skipped" && i > 0
                  ? "missed"
                  : "done";
          return (
            <li
              key={label}
              data-state={state}
              aria-current={state === "now" ? "step" : undefined}
            >
              <span className={styles.dot} aria-hidden="true">
                {state === "done" ? (
                  <Check />
                ) : state === "missed" ? (
                  "–"
                ) : (
                  i + 1
                )}
              </span>
              {label}
              {state === "done" && (
                <span className={styles.hidden}>, 완료</span>
              )}
              {state === "missed" && (
                <span className={styles.hidden}>, 건너뜀</span>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
