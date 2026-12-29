import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";

const read = (path: string) => readFileSync(path, "utf8");
const theme = read("src/styles/extension-theme.css");
const results = read("src/autofill/workflow/WorkflowResults.module.css");
const demo = read("src/autofill-demo/AutofillDemo.module.css");
const panel = read("entrypoints/sidepanel/App.module.css");

const token = (name: string) =>
  theme.match(new RegExp(`${name}:\\s*([^;]+?)\\s*!important;`))?.[1];

/** The declarations of the first rule whose selector is exactly `selector`. */
function rule(css: string, selector: string): string {
  const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const match = css.match(
    new RegExp(`(?:^|\\}|\\*/)\\s*${escaped}\\s*\\{([^}]*)\\}`),
  );
  if (!match) throw new Error(`No rule for ${selector}`);
  // Prettier may wrap a long value over several lines.
  return match[1]!
    .replace(/\s+/g, " ")
    .replace(/\( /g, "(")
    .replace(/ \)/g, ")");
}

function luminance(hex: string): number {
  const [r, g, b] = [1, 3, 5].map((start) => {
    const value = parseInt(hex.slice(start, start + 2), 16) / 255;
    return value <= 0.03928 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
}
function contrast(foreground: string, background: string): number {
  const [light, dark] = [luminance(foreground), luminance(background)].sort(
    (a, b) => b - a,
  );
  return (light! + 0.05) / (dark! + 0.05);
}

describe("result colours of the extension", () => {
  it("paints a confirmed section in the start button's colour", () => {
    expect(token("--color-review-done")).toBe(token("--color-brand"));
    expect(token("--color-result-card-border")).toBe(token("--color-brand"));
  });

  it("gives the restart button the result tiles' background", () => {
    expect(token("--color-restart-surface")).toBe(
      token("--color-surface-muted"),
    );
  });

  it("keeps the confirmed and pending colours readable on the panel", () => {
    for (const name of ["--color-review-done", "--color-pending-count"])
      for (const surface of ["--color-surface", "--color-page"])
        expect(
          contrast(token(name)!, token(surface)!),
          `${name} on ${surface}`,
        ).toBeGreaterThanOrEqual(4.5);
    expect(token("--color-pending-count")).toBe("#b45309");
  });

  it("drops the result card's background in the extension only", () => {
    expect(token("--result-card-surface")).toBe("transparent");
    const card = rule(panel, ".resultCard");
    expect(card).toContain(
      "background: var(--result-card-surface, var(--color-soft, var(--color-surface)))",
    );
    expect(card).toContain(
      "border: 1px solid var(--color-result-card-border, var(--color-border))",
    );
  });

  it("colours the card's two counts apart", () => {
    expect(rule(panel, ".resultCompleted")).toContain(
      "color: var(--color-success)",
    );
    expect(rule(panel, ".resultPending")).toContain(
      "color: var(--color-pending-count, inherit)",
    );
  });

  it("reads each new token with the former value behind it", () => {
    const done = "var(--color-review-done, var(--color-success))";
    expect(rule(results, '.reviewTrack > [data-checked="true"]')).toContain(
      `background: ${done}`,
    );
    expect(rule(results, ".sectionCheck")).toContain(`accent-color: ${done}`);
    expect(
      rule(results, '.summaryCategory[data-reviewed="true"] .toggleSummary'),
    ).toContain(`color: ${done}`);
    expect(
      rule(
        results,
        '.summaryCategory[data-reviewed="true"] .categoryLocate > span',
      ),
    ).toContain(`color: ${done}`);
    expect(rule(demo, ".restartButton")).toContain(
      "background: var(--color-restart-surface, var(--color-soft, transparent))",
    );
    // Every use of a new token in a shared stylesheet carries a fallback.
    for (const css of [results, demo, panel])
      expect(
        css.match(
          /var\(--(?:color-review-done|color-pending-count|color-result-card-border|color-restart-surface|result-card-surface)\)/g,
        ),
      ).toBeNull();
  });

  it("draws a border around the count button that expands a section", () => {
    expect(rule(results, '.toggleSummary[data-detail="true"]')).toContain(
      "border: 1px solid var(--color-border-strong, var(--color-border))",
    );
  });

  it("puts the restart colour on the result screen's restart button only", () => {
    const screens = read("src/autofill/workflow/WorkflowScreens.tsx");
    expect(screens.match(/styles\.restartButton/g)).toHaveLength(1);
    const button = screens.slice(
      screens.lastIndexOf("<button", screens.indexOf("styles.restartButton")),
    );
    expect(button.slice(0, button.indexOf("</button>"))).toContain(
      "onClick={onRestart}",
    );
  });

  it("leaves the shared gray button as it was", () => {
    expect(rule(demo, ".grayButton")).toContain(
      "background: var(--color-soft, transparent)",
    );
  });
});
