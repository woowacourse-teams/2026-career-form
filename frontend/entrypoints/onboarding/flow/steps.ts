import { browser } from "wxt/browser";
import {
  ONBOARDING_STEPS,
  type OnboardingStep,
} from "../../../src/analytics/events";

export type { OnboardingStep };

/** The two ways in: bringing a resume, or typing the basics. */
export type OnboardingPath = "resume" | "manual";
export const PATH_LABELS: Readonly<Record<OnboardingPath, readonly string[]>> =
  {
    resume: ["시작", "이력서 넣기", "확인", "완료"],
    manual: ["시작", "직접 입력", "완료"],
  };
const PATH_INDEX: Partial<Record<OnboardingStep, number>> = {
  intro: 0,
  resume: 1,
  paste: 1,
  unreadable: 1,
  manual: 1,
  review: 2,
};
/** Where a step sits on its path; both endings are the last position. */
export const stepIndex = (step: OnboardingStep, path: OnboardingPath): number =>
  PATH_INDEX[step] ?? PATH_LABELS[path].length - 1;
export const isFinished = (step: OnboardingStep): boolean =>
  step === "done" || step === "skipped";

// Only the step name is kept; what the user typed lives in the profile.
export const ONBOARDING_STEP_KEY = "careerForm.onboarding.step";
// Stored names that open another step: those of earlier versions, and the two
// that need a file this tab no longer has.
const REOPENED_AS: Readonly<Record<string, OnboardingStep>> = {
  privacy: "intro",
  name: "intro",
  email: "manual",
  roles: "done",
  alerts: "done",
  usage: "done",
  greeting: "done",
  unreadable: "resume",
  review: "resume",
};

export interface StepStore {
  read(): Promise<OnboardingStep | undefined>;
  write(step: OnboardingStep): Promise<void>;
}
interface StorageArea {
  get(key: string): Promise<Record<string, unknown>>;
  set(items: Record<string, unknown>): Promise<void>;
}

/** Losing the position only restarts the flow, so storage failures are quiet. */
export function createStepStore(storage: StorageArea): StepStore {
  return {
    async read() {
      try {
        const stored = (await storage.get(ONBOARDING_STEP_KEY))[
          ONBOARDING_STEP_KEY
        ];
        if (typeof stored === "string" && Object.hasOwn(REOPENED_AS, stored))
          return REOPENED_AS[stored];
        return ONBOARDING_STEPS.find((step) => step === stored);
      } catch {
        return undefined;
      }
    },
    async write(step) {
      try {
        await storage.set({ [ONBOARDING_STEP_KEY]: step });
      } catch {
        /* The flow keeps working from memory. */
      }
    },
  };
}

// Reached lazily so a page without extension storage still renders.
export const browserStepStore = createStepStore({
  get: (key) => browser.storage.local.get(key),
  set: (items) => browser.storage.local.set(items),
});
