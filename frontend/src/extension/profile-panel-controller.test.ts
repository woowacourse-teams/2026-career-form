import { describe, expect, it, vi } from "vitest";
import { createProfilePanelController } from "./profile-panel-controller";

describe("profile panel controller", () => {
  it("starts on the profile with no kept result", () => {
    expect(createProfilePanelController().getSnapshot()).toEqual({
      mode: "profile",
      run: 0,
      resultReady: false,
      results: [],
    });
  });

  it("returns the same snapshot until something changes", () => {
    const controller = createProfilePanelController();
    const listener = vi.fn();
    controller.subscribe(listener);
    const first = controller.getSnapshot();
    controller.showProfile();
    controller.setResultReady(false);
    expect(controller.getSnapshot()).toBe(first);
    expect(listener).not.toHaveBeenCalled();
    controller.startAutofill();
    expect(controller.getSnapshot()).not.toBe(first);
    expect(first).toEqual({
      mode: "profile",
      run: 0,
      resultReady: false,
      results: [],
    });
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it("keeps a ready result when going back and shows it again without a new run", () => {
    const controller = createProfilePanelController();
    controller.startAutofill();
    controller.setResultReady(true);
    controller.showProfile();
    expect(controller.getSnapshot()).toEqual({
      mode: "profile",
      run: 1,
      resultReady: true,
      results: [],
    });
    controller.resumeResult();
    expect(controller.getSnapshot()).toEqual({
      mode: "autofill",
      run: 1,
      resultReady: true,
      results: [],
    });
  });

  it("does not show a result that is not ready", () => {
    const controller = createProfilePanelController();
    controller.startAutofill();
    controller.showProfile();
    controller.resumeResult();
    expect(controller.getSnapshot().mode).toBe("profile");
  });

  it("starts a new run and drops the kept result on another autofill", () => {
    const controller = createProfilePanelController();
    controller.startAutofill();
    controller.setResultReady(true);
    controller.showProfile();
    controller.startAutofill();
    expect(controller.getSnapshot()).toEqual({
      mode: "autofill",
      run: 2,
      resultReady: false,
      results: [],
    });
  });

  it("keeps the run on screen when autofill is requested again", () => {
    const controller = createProfilePanelController();
    controller.startAutofill();
    controller.setResultReady(true);
    const active = controller.getSnapshot();
    controller.startAutofill();
    expect(controller.getSnapshot()).toBe(active);
  });

  it("restarts from the result screen with a new run", () => {
    const controller = createProfilePanelController();
    controller.startAutofill();
    controller.setResultReady(true);
    controller.restartAutofill();
    expect(controller.getSnapshot()).toEqual({
      mode: "autofill",
      run: 2,
      resultReady: false,
      results: [],
    });
  });

  it("forgets the result when the panel closes", () => {
    const controller = createProfilePanelController();
    controller.startAutofill();
    controller.setResultReady(true);
    controller.reset();
    expect(controller.getSnapshot()).toEqual({
      mode: "profile",
      run: 1,
      resultReady: false,
      results: [],
    });
    controller.resumeResult();
    expect(controller.getSnapshot().mode).toBe("profile");
  });

  it("stops notifying a listener after it unsubscribes", () => {
    const controller = createProfilePanelController();
    const listener = vi.fn();
    controller.subscribe(listener)();
    controller.startAutofill();
    expect(listener).not.toHaveBeenCalled();
  });
  const record = (completed = 1, pending = 0) => ({
    completed,
    pending,
    sections: [],
    pendingLabels: [],
  });
  /** Runs autofill to a result that is then kept. */
  function finish(
    controller: ReturnType<typeof createProfilePanelController>,
    kept = record(),
  ) {
    controller.restartAutofill();
    const { run } = controller.getSnapshot();
    controller.setResultReady(true);
    controller.recordResult(run, kept, run * 1000);
    return run;
  }

  it("stacks finished runs newest first and keeps them across a new run", () => {
    const controller = createProfilePanelController();
    finish(controller);
    finish(controller);
    expect(controller.getSnapshot().results.map(({ run }) => run)).toEqual([
      2, 1,
    ]);
    controller.restartAutofill();
    expect(controller.getSnapshot().results).toHaveLength(2);
  });

  it("keeps the five most recent runs", () => {
    const controller = createProfilePanelController();
    for (let index = 0; index < 6; index++) finish(controller);
    expect(controller.getSnapshot().results.map(({ run }) => run)).toEqual([
      6, 5, 4, 3, 2,
    ]);
  });

  it("does not keep a result with nothing entered and nothing to check", () => {
    const controller = createProfilePanelController();
    finish(controller, record(0, 0));
    expect(controller.getSnapshot().results).toEqual([]);
    const run = finish(controller);
    controller.recordResult(run, record(0, 0), 0);
    expect(controller.getSnapshot().results).toEqual([]);
  });

  it("replaces a run's record in place and keeps when it first finished", () => {
    const controller = createProfilePanelController();
    const run = finish(controller);
    const first = controller.getSnapshot().results;
    controller.recordResult(run, record(1, 2), 999_999);
    const [kept] = controller.getSnapshot().results;
    expect(controller.getSnapshot().results).toHaveLength(1);
    expect(kept).toMatchObject({ run, at: run * 1000 });
    expect(kept!.record.pending).toBe(2);
    // The earlier list was replaced, not changed in place.
    expect(first[0]!.record.pending).toBe(0);
  });

  it("opens the current run's result live and an earlier run as a record", () => {
    const controller = createProfilePanelController();
    const earlier = finish(controller);
    const current = finish(controller);
    controller.showProfile();
    controller.openResult(current);
    expect(controller.getSnapshot()).toMatchObject({ mode: "autofill" });
    controller.showProfile();
    controller.openResult(earlier);
    expect(controller.getSnapshot()).toMatchObject({
      mode: "record",
      recordRun: earlier,
    });
    controller.showProfile();
    expect(controller.getSnapshot().mode).toBe("profile");
    expect(controller.getSnapshot().recordRun).toBeUndefined();
  });

  it("opens the last kept run as a record once its screen is gone", () => {
    const controller = createProfilePanelController();
    const kept = finish(controller);
    // The next run ends with nothing to keep, so no live result is left.
    finish(controller, record(0, 0));
    controller.setResultReady(false);
    controller.showProfile();
    controller.openResult(kept);
    expect(controller.getSnapshot()).toMatchObject({
      mode: "record",
      recordRun: kept,
    });
  });

  it("ignores a run that is not kept", () => {
    const controller = createProfilePanelController();
    finish(controller);
    controller.showProfile();
    const before = controller.getSnapshot();
    controller.openResult(42);
    expect(controller.getSnapshot()).toBe(before);
  });

  it("drops every kept result when the panel closes", () => {
    const controller = createProfilePanelController();
    finish(controller);
    finish(controller);
    controller.reset();
    expect(controller.getSnapshot()).toEqual({
      mode: "profile",
      run: 2,
      resultReady: false,
      results: [],
    });
  });
});
