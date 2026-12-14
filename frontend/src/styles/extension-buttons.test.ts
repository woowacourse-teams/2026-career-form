import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { expect, it } from "vitest";

function cssFiles(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) return cssFiles(path);
    return entry.name.endsWith(".css") ? [path] : [];
  });
}

function blocks(css: string): string[] {
  return [
    ...css.replace(/\/\*[\s\S]*?\*\//g, "").matchAll(/[^{}]+\{[^{}]*\}/g),
  ].map((match) => match[0]);
}

function rule(path: string, selector: RegExp): string {
  const found = blocks(readFileSync(path, "utf8")).find((block) =>
    selector.test(block.slice(0, block.indexOf("{"))),
  );
  if (!found) throw new Error(`No rule for ${selector} in ${path}`);
  return found;
}

const theme = readFileSync("src/styles/extension-theme.css", "utf8");

// A light press: a thin inner edge and a short drop, not the landing's deep clay.
it("defines a light pressed button depth as extension tokens", () => {
  expect(theme).toMatch(
    /--shadow-button-primary:[^;]*inset 0 -2px 0 rgb\(0 0 0 \/ 12%\)/,
  );
  expect(theme).toMatch(/--shadow-button-soft:[^;]*inset 0 -2px 0/);
  expect(theme).toMatch(/--weight-button: 700 !important/);
});

// Filled primary buttons are the rules painted with the brand colour.
it("gives every filled primary button the primary depth", () => {
  const files = [...cssFiles("src"), ...cssFiles("entrypoints")].filter(
    (path) => !path.endsWith("theme.css"),
  );
  const flat = files.flatMap((path) =>
    blocks(readFileSync(path, "utf8"))
      .filter((block) => block.includes("background: var(--color-brand);"))
      .filter((block) => !block.includes("var(--shadow-button-primary, none)"))
      .map((block) => `${path}: ${block.slice(0, block.indexOf("{")).trim()}`),
  );
  expect(flat).toEqual([]);
});

it("paints the panel's 자동 기입 button as a bold primary button", () => {
  const start = rule(
    "entrypoints/sidepanel/App.module.css",
    /^\s*\.startButton\s*$/,
  );
  expect(start).toContain("background: var(--color-brand);");
  expect(start).toContain("box-shadow: var(--shadow-button-primary, none);");
  expect(start).toMatch(/font-weight: var\(--weight-button, \d+\);/);
});

it("paints 돌아가기 as a soft secondary button", () => {
  const back = rule(
    "src/autofill-demo/AutofillDemo.module.css",
    /^\s*\.grayButton\s*$/,
  );
  expect(back).toContain("background: var(--color-soft, transparent);");
  expect(back).toContain("box-shadow: var(--shadow-button-soft, none);");
});

it("paints the profile page's backup buttons as soft secondary buttons", () => {
  const transfer = rule(
    "entrypoints/options/App.module.css",
    /^\s*\.transferButton\s*$/,
  );
  expect(transfer).toContain("background: var(--color-soft);");
  expect(transfer).toContain("box-shadow: var(--shadow-button-soft);");
});

it("spans the panel with its one action, and keeps the fitted pill elsewhere", () => {
  const start = rule(
    "entrypoints/sidepanel/App.module.css",
    /^\s*\.startButton\s*$/,
  );
  expect(start).toContain("width: var(--action-width, fit-content);");
  const primary = rule(
    "src/autofill-demo/AutofillDemo.module.css",
    /^\s*\.primary\s*$/,
  );
  expect(primary).toContain("width: var(--action-width, fit-content);");
});
