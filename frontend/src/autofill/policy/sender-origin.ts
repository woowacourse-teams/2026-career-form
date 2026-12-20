/** The origin of an http(s) URL; undefined for any other or malformed URL. */
export function webOrigin(url: string | undefined): string | undefined {
  try {
    const parsed = new URL(url ?? "");
    return ["https:", "http:"].includes(parsed.protocol)
      ? parsed.origin
      : undefined;
  } catch {
    return undefined;
  }
}

/**
 * A runtime message sender that is a sub frame from the same origin as its
 * tab's top document. `sender.origin` cannot be set by the page.
 */
export function isSameOriginSubFrame(sender: {
  origin?: string;
  frameId?: number;
  tab?: { url?: string };
}): boolean {
  return (
    (sender.frameId ?? 0) > 0 &&
    sender.origin !== undefined &&
    sender.origin === webOrigin(sender.tab?.url)
  );
}
