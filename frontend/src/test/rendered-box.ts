/**
 * jsdom computes no layout, so a test states the box an element renders with.
 * A zero width or height renders no client rects, like a collapsed element.
 */
export function rendered(element: Element, width = 100, height = 100): void {
  Object.defineProperty(element, "getClientRects", {
    configurable: true,
    value: () => (width > 0 && height > 0 ? [{ width, height }] : []),
  });
  Object.defineProperty(element, "getBoundingClientRect", {
    configurable: true,
    value: () => ({ width, height }),
  });
}
