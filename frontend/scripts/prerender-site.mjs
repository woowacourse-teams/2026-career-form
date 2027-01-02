// Runs after `vite build`: renders every public page with the same components and
// puts the result into its HTML, so that crawlers that run no scripts can read
// it. The browser then takes the same markup over in site/main.tsx.
import assert from "node:assert/strict";
import { readFile, rm, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { build } from "vite";
import { PUBLIC_PAGES, SITE_ORIGIN } from "./site-pages.mjs";

const frontend = fileURLToPath(new URL("../", import.meta.url));
const output = resolve(frontend, "dist-site");
// Inside node_modules so that the bundle finds the installed React.
const serverOutput = resolve(frontend, "node_modules/.cache/site-server");
const EMPTY_ROOT = '<div id="root"></div>';

await build({
  configFile: resolve(frontend, "vite.site.config.ts"),
  logLevel: "warn",
  build: {
    ssr: resolve(frontend, "site/entry-server.tsx"),
    outDir: serverOutput,
    copyPublicDir: false,
  },
});
const { renderPage } = await import(
  pathToFileURL(resolve(serverOutput, "entry-server.js")).href
);
for (const path of PUBLIC_PAGES) {
  const file = resolve(output, `.${path}index.html`);
  const html = await readFile(file, "utf8");
  assert(html.includes(EMPTY_ROOT), `No empty root to fill in ${path}`);
  const body = `<div id="root">${renderPage(path)}</div>`;
  await writeFile(
    file,
    html.replace(EMPTY_ROOT, () => body),
  );
}
await rm(serverOutput, { recursive: true });

const urls = PUBLIC_PAGES.map(
  (path) => `  <url><loc>${SITE_ORIGIN}${path}</loc></url>\n`,
).join("");
await writeFile(
  resolve(output, "sitemap.xml"),
  `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${urls}</urlset>
`,
);
console.log(`Prerendered ${PUBLIC_PAGES.length} pages and wrote the sitemap.`);
