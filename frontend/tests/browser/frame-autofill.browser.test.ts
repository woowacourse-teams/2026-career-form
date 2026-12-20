import { afterEach, describe, expect, it } from "vitest";

import { OPEN_AUTOFILL_OVERLAY_MESSAGE } from "../../src/autofill-demo/messages";
import { collectFieldsSnapshot } from "../../src/autofill/dom/collect";
import { isSafeStructuralClick } from "../../src/autofill/generic/click-policy";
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

// A generic application with every control kind and every excluded one.
const GENERIC_FORM = `<form>
  <label>이름 <input name="name"></label>
  <label>이메일 <input type="email" name="email"></label>
  <label>최종 학력 <select name="degree"><option value="">선택</option><option>학사</option><option>석사</option></select></label>
  <label>자기소개 <textarea name="intro"></textarea></label>
  <fieldset><legend>병역</legend>
    <label><input type="radio" name="military" value="done">군필</label>
    <label><input type="radio" name="military" value="none">미필</label>
  </fieldset>
  <label><input type="checkbox" name="relocate">근무지 이동 가능</label>
  <input type="hidden" name="token" value="synthetic">
  <label>비밀번호 <input type="password" name="password"></label>
  <label>이력서 파일 <input type="file" name="resume"></label>
  <input type="submit" value="지원서 제출">
  <button>제출</button>
</form>`;

type Snapshot = ReturnType<typeof collectFieldsSnapshot>;
interface CollectingFrame extends Window {
  collectFieldsSnapshot: typeof collectFieldsSnapshot;
  isSafeStructuralClick: typeof isSafeStructuralClick;
}

/** What a run sees: each candidate's kind, label and the inputs it writes. */
function candidates(snapshot: Snapshot) {
  return snapshot.request.sections
    .flatMap((section) => [
      ...(section.fields ?? []),
      ...(section.items?.flatMap((item) => item.fields) ?? []),
    ])
    .map((field) => {
      const lookup = snapshot.registry.lookupField(field.candidateId);
      return {
        kind: `${field.element}/${field.control}`,
        name: field.domName,
        label: field.displayName,
        targets:
          "handle" in lookup
            ? lookup.handle.elements.map(
                (element) => element.getAttribute("type") ?? element.localName,
              )
            : [],
      };
    });
}

describe("generic engine inside an application frame in Chromium", () => {
  // The frame's content script runs the engine in the frame's own realm, so
  // the engine modules are loaded there rather than in the test realm.
  async function collectingFrame() {
    const frame = document.createElement("iframe");
    frame.style.cssText = "width: 800px; height: 900px; border: 0";
    frame.src = `${FIXTURE_PATH}/collect`;
    const ready = loaded(frame);
    document.body.append(frame);
    cleanups.push(() => frame.remove());
    await ready;
    frame.contentDocument!.body.innerHTML = GENERIC_FORM;
    await runModule(
      frame.contentWindow!,
      `import { collectFieldsSnapshot } from "/src/autofill/dom/collect.ts";
      import { isSafeStructuralClick } from "/src/autofill/generic/click-policy.ts";
      window.collectFieldsSnapshot = collectFieldsSnapshot;
      window.isSafeStructuralClick = isSafeStructuralClick;`,
    );
    return {
      frameDocument: frame.contentDocument!,
      engine: frame.contentWindow as CollectingFrame,
    };
  }

  function mountInTopDocument() {
    const host = document.createElement("div");
    host.innerHTML = GENERIC_FORM;
    document.body.append(host);
    cleanups.push(() => host.remove());
  }

  it("collects the same candidates in the frame as in a top document", async () => {
    mountInTopDocument();
    const inTop = candidates(collectFieldsSnapshot(document));
    const { frameDocument, engine } = await collectingFrame();

    const inFrame = candidates(engine.collectFieldsSnapshot(frameDocument));

    expect(inFrame.length).toBeGreaterThan(0);
    expect(inFrame).toEqual(inTop);
  });

  it("never collects hidden, password, file or submit inputs in the frame", async () => {
    const { frameDocument, engine } = await collectingFrame();

    const collected = candidates(engine.collectFieldsSnapshot(frameDocument));

    const targets = collected.flatMap(({ targets }) => targets);
    expect(targets.length).toBeGreaterThan(0);
    for (const excluded of ["hidden", "password", "file", "submit"])
      expect(targets).not.toContain(excluded);
    expect(collected.map(({ name }) => name)).not.toEqual(
      expect.arrayContaining(["token"]),
    );
  });

  it("refuses to click either submit control in the frame", async () => {
    const { frameDocument, engine } = await collectingFrame();
    const form = frameDocument.querySelector("form")!;

    expect(
      engine.isSafeStructuralClick(
        frameDocument.querySelector("input[type=submit]")!,
        form,
      ),
    ).toEqual({ allowed: false, reason: "submit-input" });
    expect(
      engine.isSafeStructuralClick(
        frameDocument.querySelector("button")!,
        form,
      ),
    ).toEqual({ allowed: false, reason: "implicit-submit-button" });
  });
});

interface ContentScriptFrame extends Window {
  listeners: Array<(message: unknown) => unknown>;
  sent: unknown[];
  startContentScript(): Promise<void>;
}

describe("content script in frames that are not selected in Chromium", () => {
  // Loads the real content script into a frame with a stand-in for the
  // extension API that records runtime listeners and outgoing messages.
  async function loadContentScript(frame: HTMLIFrameElement) {
    await runModule(
      frame.contentWindow!,
      `window.listeners = [];
      window.sent = [];
      Object.defineProperty(window, "chrome", {
        configurable: true,
        value: {
          runtime: {
            id: "career-form-test",
            onMessage: {
              addListener: (listener) => window.listeners.push(listener),
              removeListener() {},
            },
            sendMessage: async (message) => void window.sent.push(message),
          },
          storage: {
            local: { get: async () => ({}), set: async () => {} },
            onChanged: { addListener() {}, removeListener() {} },
          },
        },
      });
      const { default: definition } = await import("/entrypoints/autofill.content/index.tsx");
      window.startContentScript = () =>
        definition.main({ onInvalidated() {}, setTimeout: (callback) => setTimeout(callback) });`,
    );
    return frame.contentWindow as ContentScriptFrame;
  }

  async function runObserved(frame: HTMLIFrameElement) {
    const script = await loadContentScript(frame);
    const frameDocument = frame.contentDocument!;
    const observer = new MutationObserver(() => undefined);
    observer.observe(frameDocument, {
      subtree: true,
      childList: true,
      attributes: true,
      characterData: true,
    });
    await script.startContentScript();
    const replies = script.listeners.map((listener) =>
      listener(OPEN_AUTOFILL_OVERLAY_MESSAGE),
    );
    const mutations = observer.takeRecords();
    observer.disconnect();
    return { script, replies, mutations };
  }

  it("keeps a frame that is not selected silent and unchanged", async () => {
    const popup = window.open(`${FIXTURE_PATH}/top`, "_blank")!;
    cleanups.push(() => popup.close());
    await loaded(popup);
    const [sidebar, application] = ["apply-sidebar", "apply-form"].map(
      (name) => {
        const frame = popup.document.createElement("iframe");
        frame.style.cssText = "width: 600px; height: 300px; border: 0";
        frame.src = `${FIXTURE_PATH}/${name}`;
        return frame;
      },
    );
    const frameLoads = [sidebar!, application!].map(loaded);
    popup.document.body.append(sidebar!, application!);
    await Promise.all(frameLoads);
    fillWithApplication(application!);

    const dormant = await runObserved(sidebar!);
    expect(dormant.script.listeners).toHaveLength(1);
    expect(dormant.replies).toEqual([undefined]);
    expect(dormant.mutations).toHaveLength(0);
    expect(dormant.script.sent).toEqual([]);

    // The selected frame on the same page does act: it mounts its launcher.
    const selected = await loadContentScript(application!);
    await selected.startContentScript();
    expect(
      application!.contentDocument!.querySelector(
        "[data-career-form-side-panel-launcher]",
      ),
    ).not.toBeNull();
  });
});
