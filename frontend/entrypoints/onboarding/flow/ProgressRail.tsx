import { ONBOARDING_STEPS, STEP_LABELS, type OnboardingStep } from "./steps";
import styles from "./Flow.module.css";

/**
 * Every step as a button that jumps to it, the current one marked; narrow
 * screens read the caption. Steps not yet visited can be opened too, since
 * every step can be skipped.
 */
export function ProgressRail({
  step,
  onSelect,
  disabled = false,
}: {
  step: OnboardingStep;
  onSelect: (step: OnboardingStep) => void;
  disabled?: boolean;
}) {
  const index = ONBOARDING_STEPS.indexOf(step);
  return (
    <nav className={styles.prog} aria-label="진행 상황">
      <p className={styles.cap}>
        <b>
          {index + 1} / {ONBOARDING_STEPS.length}
        </b>
        {STEP_LABELS[step]}
      </p>
      <ol className={styles.rail}>
        {ONBOARDING_STEPS.map((item, i) => {
          const done = i < index;
          const now = i === index;
          return (
            <li
              key={item}
              className={done ? styles.done : now ? styles.now : undefined}
              aria-current={now ? "step" : undefined}
            >
              <button
                type="button"
                className={styles.railStep}
                disabled={disabled}
                aria-label={`${i + 1}단계 ${STEP_LABELS[item]}${
                  done ? ", 완료" : now ? ", 지금 단계" : ""
                }`}
                onClick={() => onSelect(item)}
              >
                <span className={styles.dot}>
                  {done ? (
                    <svg
                      viewBox="0 0 16 16"
                      width="16"
                      height="16"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="2.5"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      aria-hidden="true"
                    >
                      <path d="M3.5 8.25 6.75 11.5 12.5 4.5" />
                    </svg>
                  ) : (
                    i + 1
                  )}
                </span>
                <span>{STEP_LABELS[item]}</span>
              </button>
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
