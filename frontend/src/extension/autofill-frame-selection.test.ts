import { afterEach, describe, expect, it } from "vitest";

import {
  countFillableControls,
  selectAutofillFrame,
} from "./autofill-frame-selection";

// jsdom computes no layout, so visibility is stated on each element.
function rendered(element: Element, width = 100, height = 100) {
  Object.defineProperty(element, "getClientRects", {
    configurable: true,
    value: () => (width > 0 && height > 0 ? [{ width, height }] : []),
  });
  Object.defineProperty(element, "getBoundingClientRect", {
    configurable: true,
    value: () => ({ width, height }),
  });
}

function renderControls(root: Document) {
  for (const control of root.querySelectorAll("input, select, textarea"))
    rendered(control);
}

function setBody(target: Document, html: string) {
  target.body.innerHTML = html;
  renderControls(target);
}

interface FrameOptions {
  html?: string;
  url?: string;
  tag?: "iframe" | "frame";
  width?: number;
  height?: number;
  parent?: Document;
}

// Appends a real jsdom frame (its own realm) and gives its document an URL.
function addFrame({
  html = "",
  url = `${location.origin}/apply`,
  tag = "iframe",
  width = 400,
  height = 300,
  parent = document,
}: FrameOptions = {}) {
  const frame = parent.createElement(tag === "iframe" ? "iframe" : "frame");
  parent.body.append(frame);
  rendered(frame, width, height);
  const frameDocument = (frame as HTMLIFrameElement).contentDocument!;
  Object.defineProperty(frameDocument, "URL", {
    configurable: true,
    value: url,
  });
  setBody(frameDocument, html);
  return { frame, frameDocument };
}

const APPLICATION = `<form><label>이름 <input name="name"></label></form>`;

afterEach(() => {
  document.body.innerHTML = "";
});

describe("countFillableControls", () => {
  it("counts only visible, enabled controls a person can fill", () => {
    setBody(
      document,
      `<form>
        <input name="name"><select name="degree"></select><textarea name="essay"></textarea>
        <input type="hidden"><input type="password"><input type="file">
        <input type="submit"><input type="reset"><input type="image"><input type="button">
        <input name="locked" disabled>
        <input name="invisible" style="visibility: hidden">
      </form>
      <footer><input name="newsletter"></footer>`,
    );
    const unrendered = document.createElement("input");
    document.body.append(unrendered);

    expect(countFillableControls(document)).toBe(3);
  });
});

describe("selectAutofillFrame", () => {
  it("leaves the page itself in charge when it has fillable controls", () => {
    setBody(document, APPLICATION);
    addFrame({ html: APPLICATION });

    expect(selectAutofillFrame(document)).toBeNull();
  });

  it("selects the only frame holding an application among empty frames", () => {
    addFrame({ tag: "frame" });
    const { frame } = addFrame({ tag: "frame", html: APPLICATION });
    addFrame({ tag: "frame" });

    expect(selectAutofillFrame(document)).toBe(frame);
  });

  it("declines to choose between two frames with applications", () => {
    addFrame({ html: APPLICATION });
    addFrame({ html: APPLICATION });

    expect(selectAutofillFrame(document)).toBeNull();
  });

  it("skips a frame whose document is not reachable", () => {
    const { frame } = addFrame({ html: APPLICATION });
    Object.defineProperty(frame, "contentDocument", { value: null });

    expect(selectAutofillFrame(document)).toBeNull();
  });

  it("skips a frame whose document access throws", () => {
    const { frame } = addFrame({ html: APPLICATION });
    Object.defineProperty(frame, "contentDocument", {
      get() {
        throw new DOMException("Blocked a frame", "SecurityError");
      },
    });

    expect(selectAutofillFrame(document)).toBeNull();
  });

  it.each([
    ["zero height", { height: 0 }, ""],
    ["display none", {}, "display: none"],
    ["visibility hidden", {}, "visibility: hidden"],
  ])("skips a hidden frame (%s)", (_, size, style) => {
    const { frame } = addFrame({ html: APPLICATION, ...size });
    frame.setAttribute("style", style);

    expect(selectAutofillFrame(document)).toBeNull();
  });

  it("selects the nested frame that holds the application", () => {
    const { frameDocument: outer } = addFrame();
    const { frame: inner } = addFrame({ parent: outer, html: APPLICATION });

    expect(selectAutofillFrame(document)).toBe(inner);
  });

  it("selects the frame when the page itself has only footer controls", () => {
    setBody(document, `<footer><input name="newsletter"></footer>`);
    const { frame } = addFrame({ html: APPLICATION });

    expect(selectAutofillFrame(document)).toBe(frame);
  });

  it.each([["about:blank"], ["about:srcdoc"]])(
    "skips a frame whose document is %s",
    (url) => {
      addFrame({ html: APPLICATION, url });

      expect(selectAutofillFrame(document)).toBeNull();
    },
  );

  it("skips a frame from another origin", () => {
    addFrame({ html: APPLICATION, url: "https://other.example.test/apply" });

    expect(selectAutofillFrame(document)).toBeNull();
  });
});
