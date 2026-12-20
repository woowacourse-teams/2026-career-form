import { afterEach, describe, expect, it } from "vitest";

import { selectAutofillFrame } from "../../src/extension/autofill-frame-selection";
import { FRAME_DELEGATION_CHANNEL } from "../../src/extension/frame-delegation";

// Fixture documents are same-origin pages of the test server; their content
// is written after load so each frame keeps an http(s) URL like a real site.
const FIXTURE_PATH = "/__career-form-frame-fixture";
const APPLICATION = `<form><label>이름 <input name="name"></label></form>`;

const cleanups: Array<() => void> = [];

afterEach(() => {
  for (const cleanup of cleanups.splice(0)) cleanup();
});

function loaded(target: Element | Window): Promise<void> {
  return new Promise((resolve) =>
    target.addEventListener("load", () => resolve(), { once: true }),
  );
}

async function mountOuterFrame(): Promise<Document> {
  const outer = document.createElement("iframe");
  outer.style.cssText = "width: 800px; height: 600px; border: 0";
  outer.src = `${FIXTURE_PATH}/outer`;
  const ready = loaded(outer);
  document.body.append(outer);
  cleanups.push(() => outer.remove());
  await ready;
  return outer.contentDocument!;
}

/** Rewrites the document into a frameset and waits for every frame to load. */
async function writeFrameset(
  target: Document,
  rows: string,
  names: string[],
): Promise<HTMLFrameElement[]> {
  target.open();
  target.write(
    `<frameset rows="${rows}">${names
      .map((name) => `<frame name="${name}" src="${FIXTURE_PATH}/${name}">`)
      .join("")}</frameset>`,
  );
  target.close();
  const frames = [...target.querySelectorAll("frame")];
  await Promise.all(frames.map(loaded));
  return frames;
}

function fillWithApplication(frame: HTMLFrameElement | HTMLIFrameElement) {
  frame.contentDocument!.body.innerHTML = APPLICATION;
}

/** Runs a module script in a same-origin window and waits until it reports. */
function runModule(target: Window, source: string): Promise<void> {
  const ready = new Promise<void>((resolve) =>
    target.addEventListener("career-form-fixture-ready", () => resolve(), {
      once: true,
    }),
  );
  const script = target.document.createElement("script");
  script.type = "module";
  script.textContent = `${source}\ndispatchEvent(new Event("career-form-fixture-ready"));`;
  target.document.head.append(script);
  return ready;
}

describe("selectAutofillFrame in Chromium", () => {
  it("selects the application frame among empty frames of a frameset", async () => {
    const outer = await mountOuterFrame();
    const [, , application] = await writeFrameset(outer, "30%,30%,40%", [
      "menu",
      "banner",
      "application",
    ]);
    fillWithApplication(application!);

    expect(selectAutofillFrame(outer)).toBe(application);
  });

  it("ignores an application frame collapsed to zero height", async () => {
    const outer = await mountOuterFrame();
    const [collapsed, , visible] = await writeFrameset(outer, "0,*,*", [
      "collapsed",
      "menu",
      "visible",
    ]);
    fillWithApplication(collapsed!);
    fillWithApplication(visible!);

    expect(collapsed!.getBoundingClientRect().height).toBe(0);
    expect(selectAutofillFrame(outer)).toBe(visible);
  });
});

interface TopFixture extends Window {
  delegate(command: string): Promise<boolean | null>;
}
interface FrameFixture extends Window {
  received: string[];
}

describe("frame delegation round trip in Chromium", () => {
  // A frame only obeys its top window, and test files run inside the
  // runner's iframe, so the round trip happens in a top-level popup.
  async function openTopWindow() {
    const popup = window.open(`${FIXTURE_PATH}/top`, "_blank")!;
    cleanups.push(() => popup.close());
    // The popup starts on about:blank; its Window survives the same-origin
    // navigation, so this listener sees the fixture page's load.
    await loaded(popup);
    const frame = popup.document.createElement("iframe");
    frame.style.cssText = "width: 600px; height: 400px; border: 0";
    frame.src = `${FIXTURE_PATH}/application`;
    const frameLoaded = loaded(frame);
    popup.document.body.append(frame);
    await frameLoaded;
    fillWithApplication(frame);
    await runModule(
      frame.contentWindow!,
      `import { listenForDelegation } from "/src/extension/frame-delegation.ts";
      window.received = [];
      listenForDelegation((command) => {
        window.received.push(command);
        return command !== "launcher";
      });`,
    );
    await runModule(
      popup,
      `import { selectAutofillFrame } from "/src/extension/autofill-frame-selection.ts";
      import { delegateToFrame } from "/src/extension/frame-delegation.ts";
      window.delegate = (command) => {
        const frame = selectAutofillFrame(document);
        return frame ? delegateToFrame(frame, command) : Promise.resolve(null);
      };`,
    );
    return {
      top: popup as TopFixture,
      frame: frame.contentWindow as FrameFixture,
    };
  }

  it("delivers commands to the selected frame and returns its answer", async () => {
    const { top, frame } = await openTopWindow();

    expect(top.window === top.top).toBe(true);
    await expect(top.delegate("open")).resolves.toBe(true);
    await expect(top.delegate("launcher")).resolves.toBe(false);
    expect([...frame.received]).toEqual(["open", "launcher"]);
  });

  it("ignores commands from a window other than the frame's top", async () => {
    const { top, frame } = await openTopWindow();

    frame.postMessage(
      {
        channel: FRAME_DELEGATION_CHANNEL,
        type: "command",
        id: "forged",
        command: "toggle",
      },
      location.origin,
    );
    await expect(top.delegate("autofill")).resolves.toBe(true);

    expect([...frame.received]).toEqual(["autofill"]);
  });
});
