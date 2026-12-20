import { resolveDocumentCompany } from "../autofill/adapters/company";
import { isPageChromeControl } from "../autofill/dom/page-chrome";

// Frame documents live in another realm, so every check below reads names,
// attributes, layout and computed style instead of using `instanceof`.

const NON_FILLABLE_INPUT_TYPES = new Set([
  "hidden",
  "password",
  "file",
  "submit",
  "reset",
  "image",
  "button",
]);

export type AutofillFrame = HTMLIFrameElement | HTMLFrameElement;

function computedStyle(element: Element): CSSStyleDeclaration | undefined {
  return element.ownerDocument.defaultView?.getComputedStyle(element);
}

function isFillableControl(control: Element): boolean {
  if (control.localName === "input") {
    const type = (control.getAttribute("type") ?? "text").toLowerCase();
    if (NON_FILLABLE_INPUT_TYPES.has(type)) return false;
  }
  return (
    !control.hasAttribute("disabled") &&
    !isPageChromeControl(control) &&
    control.getClientRects().length > 0 &&
    computedStyle(control)?.visibility !== "hidden"
  );
}

/** Visible, enabled controls a person can fill, excluding page-level footers. */
export function countFillableControls(document: Document): number {
  return [...document.querySelectorAll("input, select, textarea")].filter(
    isFillableControl,
  ).length;
}

function isDisplayed(frame: Element): boolean {
  const box = frame.getBoundingClientRect();
  const style = computedStyle(frame);
  return (
    box.width > 0 &&
    box.height > 0 &&
    style?.display !== "none" &&
    style?.visibility !== "hidden"
  );
}

function webOrigin(document: Document): string | undefined {
  try {
    const url = new URL(document.URL);
    return ["http:", "https:"].includes(url.protocol) ? url.origin : undefined;
  } catch {
    return undefined;
  }
}

/** The loaded document of a displayed same-origin web frame, if any. */
function reachableDocument(
  frame: AutofillFrame,
  origin: string,
): Document | undefined {
  let frameDocument: Document | null;
  try {
    frameDocument = frame.contentDocument;
  } catch {
    return undefined;
  }
  if (!frameDocument || !isDisplayed(frame)) return undefined;
  // about:blank and srcdoc documents are placeholders, never the application.
  return webOrigin(frameDocument) === origin ? frameDocument : undefined;
}

function collectCandidates(
  parent: Document,
  origin: string,
  candidates: AutofillFrame[],
): void {
  for (const frame of parent.querySelectorAll<AutofillFrame>("iframe, frame")) {
    const frameDocument = reachableDocument(frame, origin);
    if (!frameDocument) continue;
    if (countFillableControls(frameDocument) > 0) candidates.push(frame);
    collectCandidates(frameDocument, origin, candidates);
  }
}

/**
 * The one same-origin frame that holds the application when the page itself
 * has nothing to fill; `null` keeps the page in charge. A page a company
 * adapter or execution policy handles stays in charge regardless.
 */
export function selectAutofillFrame(top: Document): AutofillFrame | null {
  if (resolveDocumentCompany(top) !== "generic") return null;
  if (countFillableControls(top) > 0) return null;
  const origin = webOrigin(top);
  if (!origin) return null;
  const candidates: AutofillFrame[] = [];
  collectCandidates(top, origin, candidates);
  return candidates.length === 1 ? candidates[0]! : null;
}

export function isSubFrame(view: Window = window): boolean {
  return view !== view.top;
}

/** The top window's document; undefined when another origin keeps it out of reach. */
export function topDocument(view: Window = window): Document | undefined {
  try {
    return view.top?.document ?? undefined;
  } catch {
    return undefined;
  }
}

/** Sub frame side: whether the top document's selection is this very frame. */
export function isSelectedAutofillFrame(view: Window = window): boolean {
  const top = topDocument(view);
  return (
    top !== undefined &&
    isSubFrame(view) &&
    view.frameElement !== null &&
    selectAutofillFrame(top) === view.frameElement
  );
}
