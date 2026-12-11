import { browser } from "wxt/browser";
import {
  ONBOARDING_STEPS,
  type OnboardingStep,
} from "../../../src/analytics/events";

export { ONBOARDING_STEPS, type OnboardingStep };

export const STEP_LABELS: Record<OnboardingStep, string> = {
  privacy: "개인정보",
  name: "이름",
  email: "이메일",
  roles: "직무 선택",
  alerts: "알림 안내",
  usage: "사용법",
};

// Only the step name is kept; what the user typed lives in the profile.
export const ONBOARDING_STEP_KEY = "careerForm.onboarding.step";
// Removed steps stored by an earlier version, mapped to the step that followed them.
const RETIRED_STEPS: Readonly<Record<string, OnboardingStep>> = {
  greeting: "usage",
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
        if (typeof stored === "string" && Object.hasOwn(RETIRED_STEPS, stored))
          return RETIRED_STEPS[stored];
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
