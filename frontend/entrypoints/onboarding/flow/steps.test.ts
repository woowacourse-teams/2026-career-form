import { describe, expect, it } from "vitest";
import {
  createStepStore,
  isFinished,
  ONBOARDING_STEP_KEY,
  PATH_LABELS,
  stepIndex,
} from "./steps";

function memory(initial: Record<string, unknown> = {}) {
  const data = { ...initial };
  return {
    data,
    get: async (key: string) => (key in data ? { [key]: data[key] } : {}),
    set: async (items: Record<string, unknown>) => {
      Object.assign(data, items);
    },
  };
}
const reopen = (step: unknown) =>
  createStepStore(memory({ [ONBOARDING_STEP_KEY]: step })).read();

describe("온보딩 단계", () => {
  it("이력서 길은 네 단계, 직접 입력 길은 세 단계이고 끝은 늘 마지막이다", () => {
    expect(PATH_LABELS.resume).toHaveLength(4);
    expect(PATH_LABELS.manual).toHaveLength(3);
    expect(
      (["intro", "resume", "paste", "unreadable", "review"] as const).map(
        (step) => stepIndex(step, "resume"),
      ),
    ).toEqual([0, 1, 1, 1, 2]);
    for (const step of ["done", "skipped"] as const) {
      expect(stepIndex(step, "resume")).toBe(3);
      expect(stepIndex(step, "manual")).toBe(2);
      expect(isFinished(step)).toBe(true);
    }
    expect(isFinished("manual")).toBe(false);
  });
  it.each([
    ["privacy", "intro"],
    ["name", "intro"],
    ["email", "manual"],
    ["roles", "done"],
    ["alerts", "done"],
    ["usage", "done"],
    ["greeting", "done"],
  ])(
    "이전 버전에서 %s에 머물던 사용자는 %s에서 이어 간다",
    async (old, step) => {
      expect(await reopen(old)).toBe(step);
    },
  );
  it("탭을 닫으면 파일이 없어지므로 확인과 못 읽은 때는 이력서 넣기로 연다", async () => {
    expect(await reopen("review")).toBe("resume");
    expect(await reopen("unreadable")).toBe("resume");
  });
  it("저장한 단계 이름을 다시 읽는다", async () => {
    const storage = memory();
    const store = createStepStore(storage);
    expect(await store.read()).toBeUndefined();
    await store.write("manual");
    expect(storage.data).toEqual({ [ONBOARDING_STEP_KEY]: "manual" });
    expect(await store.read()).toBe("manual");
  });
  it("알 수 없는 값이나 읽기 실패는 저장한 단계가 없는 것으로 본다", async () => {
    expect(await reopen("phone")).toBeUndefined();
    const broken = {
      get: async () => {
        throw new Error("storage");
      },
      set: async () => {
        throw new Error("storage");
      },
    };
    const store = createStepStore(broken);
    expect(await store.read()).toBeUndefined();
    await expect(store.write("manual")).resolves.toBeUndefined();
  });
});
