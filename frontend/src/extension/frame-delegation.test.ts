import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  FRAME_DELEGATION_CHANNEL,
  delegateToFrame,
  delegateWhenReady,
  listenForDelegation,
  listenForPanelState,
  reportPanelState,
} from "./frame-delegation";

interface CommandMessage {
  channel: string;
  type: "command";
  id: string;
  command: string;
}

function addFrame() {
  const frame = document.createElement("iframe");
  document.body.append(frame);
  return frame;
}

// jsdom's postMessage sets neither source nor origin, so replies are
// dispatched with the identity a browser would give them.
function deliver(
  data: unknown,
  source: MessageEventSource | null,
  origin = location.origin,
) {
  window.dispatchEvent(new MessageEvent("message", { data, source, origin }));
}

/** Captures commands sent to the frame and lets the test answer them. */
function answeringFrame(
  answer: (command: CommandMessage) => unknown | undefined,
) {
  const frame = addFrame();
  const target = frame.contentWindow!;
  const sent: CommandMessage[] = [];
  vi.spyOn(target, "postMessage").mockImplementation((message: unknown) => {
    const command = message as CommandMessage;
    sent.push(command);
    const reply = answer(command);
    if (reply !== undefined) deliver(reply, target);
  });
  return { frame, target, sent };
}

const ack = (id: string, accepted: boolean) => ({
  channel: FRAME_DELEGATION_CHANNEL,
  type: "ack",
  id,
  accepted,
});

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
  document.body.innerHTML = "";
});

describe("delegateToFrame", () => {
  it("posts the command to the frame and resolves with its acceptance", async () => {
    const { frame, sent } = answeringFrame((command) => ack(command.id, true));

    await expect(delegateToFrame(frame, "open")).resolves.toBe(true);
    expect(sent).toEqual([
      {
        channel: FRAME_DELEGATION_CHANNEL,
        type: "command",
        id: expect.any(String),
        command: "open",
      },
    ]);
    expect(frame.contentWindow!.postMessage).toHaveBeenCalledWith(
      sent[0],
      location.origin,
    );
  });

  it("resolves false when the frame declines", async () => {
    const { frame } = answeringFrame((command) => ack(command.id, false));

    await expect(delegateToFrame(frame, "toggle")).resolves.toBe(false);
  });

  it("ignores acks for another id, from another window or another origin", async () => {
    const other = addFrame().contentWindow!;
    const { frame } = answeringFrame((command) => {
      deliver(ack("other-id", true), frame.contentWindow);
      deliver(ack(command.id, true), other);
      deliver(ack(command.id, true), frame.contentWindow, "https://evil.test");
      return undefined;
    });

    const result = delegateToFrame(frame, "autofill", 500);
    await vi.advanceTimersByTimeAsync(500);

    await expect(result).resolves.toBe(false);
  });

  it("resolves false when the frame never answers and stops listening", async () => {
    const { frame } = answeringFrame(() => undefined);
    const removed = vi.spyOn(window, "removeEventListener");

    const result = delegateToFrame(frame, "open", 500);
    await vi.advanceTimersByTimeAsync(499);
    deliver({ unrelated: true }, frame.contentWindow);
    await vi.advanceTimersByTimeAsync(1);

    await expect(result).resolves.toBe(false);
    expect(removed).toHaveBeenCalledWith("message", expect.any(Function));
  });

  it("resolves false for a frame without a window", async () => {
    const frame = document.createElement("iframe");

    await expect(delegateToFrame(frame, "open")).resolves.toBe(false);
  });
});

describe("delegateWhenReady", () => {
  it("retries while the frame is silent and stops at the first answer", async () => {
    let calls = 0;
    const { frame } = answeringFrame((command) =>
      ++calls < 3 ? undefined : ack(command.id, true),
    );

    const result = delegateWhenReady(frame, "launcher");
    await vi.advanceTimersByTimeAsync(1000);

    await expect(result).resolves.toBe(true);
    expect(calls).toBe(3);
  });

  it("does not retry a declined command", async () => {
    const { frame, sent } = answeringFrame((command) => ack(command.id, false));

    await expect(delegateWhenReady(frame, "open")).resolves.toBe(false);
    expect(sent).toHaveLength(1);
  });

  it("gives up after its attempts when the frame never answers", async () => {
    const { frame, sent } = answeringFrame(() => undefined);

    const result = delegateWhenReady(frame, "open", 3);
    await vi.advanceTimersByTimeAsync(1500);

    await expect(result).resolves.toBe(false);
    expect(sent).toHaveLength(3);
  });
});

describe("listenForDelegation", () => {
  const command = (command: string, id = "c1") => ({
    channel: FRAME_DELEGATION_CHANNEL,
    type: "command",
    id,
    command,
  });

  it("handles a command from the top window and acknowledges the result", async () => {
    const posted = vi.spyOn(window.top!, "postMessage");
    const handle = vi.fn(async () => true);
    const stop = listenForDelegation(handle);

    deliver(command("toggle"), window.top);
    await vi.runAllTimersAsync();

    expect(handle).toHaveBeenCalledWith("toggle");
    expect(posted).toHaveBeenCalledWith(ack("c1", true), location.origin);
    stop();
  });

  it("acknowledges a declined command as not accepted", async () => {
    const posted = vi.spyOn(window.top!, "postMessage");
    const stop = listenForDelegation(() => false);

    deliver(command("open", "c2"), window.top);
    await vi.runAllTimersAsync();

    expect(posted).toHaveBeenCalledWith(ack("c2", false), location.origin);
    stop();
  });

  it("ignores commands from other windows, other origins and unknown shapes", async () => {
    const posted = vi.spyOn(window.top!, "postMessage");
    const handle = vi.fn(() => true);
    const stop = listenForDelegation(handle);

    deliver(command("open"), addFrame().contentWindow);
    deliver(command("open"), window.top, "https://evil.test");
    deliver(command("delete-everything"), window.top);
    deliver({ ...command("open"), channel: "other" }, window.top);
    await vi.runAllTimersAsync();

    expect(handle).not.toHaveBeenCalled();
    expect(posted).not.toHaveBeenCalled();
    stop();
  });

  it("stops handling commands once unsubscribed", async () => {
    const handle = vi.fn(() => true);
    listenForDelegation(handle)();

    deliver(command("open"), window.top);
    await vi.runAllTimersAsync();

    expect(handle).not.toHaveBeenCalled();
  });
});

describe("reportPanelState", () => {
  it("tells the top window whether the delegated panel is open", () => {
    const posted = vi.spyOn(window.top!, "postMessage");

    reportPanelState(true);

    expect(posted).toHaveBeenCalledWith(
      { channel: FRAME_DELEGATION_CHANNEL, type: "panel-state", open: true },
      location.origin,
    );
  });
});

describe("listenForPanelState", () => {
  const state = (open: boolean) => ({
    channel: FRAME_DELEGATION_CHANNEL,
    type: "panel-state",
    open,
  });

  it("passes same-origin panel states on with their source window", () => {
    const source = addFrame().contentWindow!;
    const onState = vi.fn();
    const stop = listenForPanelState(onState);

    deliver(state(true), source);
    deliver(state(false), source, "https://evil.test");
    deliver({ ...state(false), channel: "other" }, source);
    stop();
    deliver(state(false), source);

    expect(onState.mock.calls).toEqual([[source, true]]);
  });
});
