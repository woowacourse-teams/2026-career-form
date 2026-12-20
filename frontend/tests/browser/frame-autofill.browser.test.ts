import { afterEach, describe, expect, it } from "vitest";

import { selectAutofillFrame } from "../../src/extension/autofill-frame-selection";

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

interface FrameFixture extends Window {
  selected: boolean;
}

describe("sub frame self-selection in Chromium", () => {
  // A frame answers only for itself, judged against its top document; test
  // files run inside the runner's iframe, so the frames live in a popup.
  async function openTopWindowWithFrames(names: string[]) {
    const popup = window.open(`${FIXTURE_PATH}/top`, "_blank")!;
    cleanups.push(() => popup.close());
    // The popup starts on about:blank; its Window survives the same-origin
    // navigation, so this listener sees the fixture page's load.
    await loaded(popup);
    const frames = names.map((name) => {
      const frame = popup.document.createElement("iframe");
      frame.style.cssText = "width: 600px; height: 300px; border: 0";
      frame.src = `${FIXTURE_PATH}/${name}`;
      return frame;
    });
    const frameLoads = frames.map(loaded);
    popup.document.body.append(...frames);
    await Promise.all(frameLoads);
    return frames;
  }

  async function selectedInOwnRealm(frame: HTMLIFrameElement) {
    await runModule(
      frame.contentWindow!,
      `import { isSelectedAutofillFrame } from "/src/extension/autofill-frame-selection.ts";
      window.selected = isSelectedAutofillFrame();`,
    );
    return (frame.contentWindow as FrameFixture).selected;
  }

  it("lets only the application frame recognise itself", async () => {
    const [menu, application] = await openTopWindowWithFrames([
      "menu",
      "application",
    ]);
    fillWithApplication(application!);

    expect(await selectedInOwnRealm(application!)).toBe(true);
    expect(await selectedInOwnRealm(menu!)).toBe(false);
  });

  it("lets no frame take over while the top page has its own form", async () => {
    const [application] = await openTopWindowWithFrames(["application"]);
    fillWithApplication(application!);
    application!.ownerDocument.body.insertAdjacentHTML(
      "afterbegin",
      APPLICATION,
    );

    expect(await selectedInOwnRealm(application!)).toBe(false);
  });
});
