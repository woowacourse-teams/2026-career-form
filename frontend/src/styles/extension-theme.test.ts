import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const theme = readFileSync("src/styles/extension-theme.css", "utf8");
const onboarding = readFileSync(
  "entrypoints/onboarding/flow/Flow.module.css",
  "utf8",
);

// Values of the Apple-style system this palette replaced (#387).
const RETIRED_VALUES = [
  "#0071e3",
  "#0076df",
  "#0066cc",
  "#2997ff",
  "#f5f5f7",
  "#1d1d1f",
  "#6e6e73",
  "#515154",
  "#8e8e93",
  "#d2d2d7",
];

function tokens(css: string): Map<string, string> {
  return new Map(
    [...css.matchAll(/(--[\w-]+):\s*([^;]+?)\s*(?:!important)?;/g)].map(
      (match) => [match[1], match[2].replace(/\s+/g, " ")],
    ),
  );
}

function luminance(hex: string): number {
  const channels = [1, 3, 5].map((start) => {
    const value = parseInt(hex.slice(start, start + 2), 16) / 255;
    return value <= 0.03928 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2];
}

function contrast(foreground: string, background: string): number {
  const [light, dark] = [luminance(foreground), luminance(background)].sort(
    (a, b) => b - a,
  );
  return (light + 0.05) / (dark + 0.05);
}

function cssFiles(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) return cssFiles(path);
    return entry.name.endsWith(".css") ? [path] : [];
  });
}

describe("extension theme", () => {
  const extension = tokens(theme);
  const flow = tokens(onboarding);

  // #669: the muted blue made every primary action look washed out.
  it("marks the way on with the vivid action colour", () => {
    expect(extension.get("--color-action")).toBe("#0f62fe");
    expect(extension.get("--color-action-strong")).toBe("#0a4fd6");
    for (const path of [
      "src/styles/extension-theme.css",
      ...cssFiles("entrypoints/onboarding"),
    ])
      expect(readFileSync(path, "utf8"), path).not.toMatch(/#1d6fa5/i);
  });

  it("shares the onboarding palette", () => {
    expect(extension.get("--color-page")).toBe(flow.get("--page"));
    expect(extension.get("--color-surface")).toBe(flow.get("--surface"));
    expect(extension.get("--color-surface-muted")).toBe(flow.get("--soft"));
    expect(extension.get("--color-text")).toBe(flow.get("--text"));
    expect(extension.get("--color-text-strong")).toBe(flow.get("--strong"));
    expect(extension.get("--color-action")).toBe(flow.get("--action"));
    expect(extension.get("--color-action-strong")).toBe(
      flow.get("--action-strong"),
    );
    expect(extension.get("--color-brand")).toBe(flow.get("--action"));
    expect(extension.get("--color-border")).toBe(flow.get("--line"));
  });

  it("keeps none of the retired Apple-style values", () => {
    for (const value of RETIRED_VALUES) expect(theme).not.toContain(value);
  });

  it("keeps text at 4.5:1 and field borders at 3:1 on every surface", () => {
    const surfaces = [
      "--color-page",
      "--color-surface",
      "--color-surface-muted",
    ].map((name) => extension.get(name)!);
    for (const surface of surfaces) {
      for (const name of [
        "--color-text",
        "--color-text-strong",
        "--color-text-muted",
        "--color-text-subtle",
        "--color-text-secondary",
        "--color-action",
        "--color-success",
        "--color-danger",
        "--color-warning",
      ])
        expect(
          contrast(extension.get(name)!, surface),
          `${name} on ${surface}`,
        ).toBeGreaterThanOrEqual(4.5);
      expect(
        contrast(extension.get("--color-field-border")!, surface),
        `field border on ${surface}`,
      ).toBeGreaterThanOrEqual(3);
    }
    expect(
      contrast(
        extension.get("--color-on-action")!,
        extension.get("--color-action")!,
      ),
    ).toBeGreaterThanOrEqual(4.5);
    expect(
      contrast(
        extension.get("--color-on-brand")!,
        extension.get("--color-brand")!,
      ),
    ).toBeGreaterThanOrEqual(4.5);
  });

  // Stylesheets only the extension loads carry no fallback for the site, so
  // they must read tokens instead of the retired values.
  it("leaves no retired value in extension-only stylesheets", () => {
    const files = [
      ...cssFiles("entrypoints/options"),
      ...cssFiles("entrypoints/popup"),
      ...cssFiles("entrypoints/onboarding"),
    ];
    const offenders = files.filter((path) => {
      const css = readFileSync(path, "utf8");
      return (
        css.includes("980px") ||
        RETIRED_VALUES.some((value) => css.includes(value))
      );
    });
    expect(offenders).toEqual([]);
  });

  // Stylesheets the public site can also load keep the old value only as the
  // fallback of an extension token, so the site renders as before.
  it("reads extension tokens wherever a shared stylesheet kept a retired value", () => {
    const files = [
      ...cssFiles("src"),
      "entrypoints/sidepanel/App.module.css",
    ].filter((path) => !path.endsWith("theme.css"));
    const offenders = files.filter((path) =>
      readFileSync(path, "utf8")
        .split("\n")
        .some(
          (line) =>
            (line.includes("980px") || line.includes("#515154")) &&
            !/var\(--(radius-pill|color-text-secondary), (980px|#515154)\)/.test(
              line,
            ),
        ),
    );
    expect(offenders).toEqual([]);
  });
});
