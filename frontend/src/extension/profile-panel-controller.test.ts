import { describe, expect, it, vi } from "vitest";
import { createProfilePanelController } from "./profile-panel-controller";

describe("profile panel controller", () => {
  it("starts on the profile with no kept result", () => {
    expect(createProfilePanelController().getSnapshot()).toEqual({
      mode: "profile",
      run: 0,
      resultReady: false,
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
    expect(first).toEqual({ mode: "profile", run: 0, resultReady: false });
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
    });
    controller.resumeResult();
    expect(controller.getSnapshot()).toEqual({
      mode: "autofill",
      run: 1,
      resultReady: true,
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
});
