const fillIdPattern =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

/** Random identifier shared by every analysis request of one autofill run. */
export function newFillId(): string {
  try {
    return crypto.randomUUID();
  } catch {
    return "";
  }
}

export function isFillId(value: unknown): value is string {
  return typeof value === "string" && fillIdPattern.test(value);
}
