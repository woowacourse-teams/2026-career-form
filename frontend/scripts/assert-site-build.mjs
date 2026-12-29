import assert from "node:assert/strict";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";

const output = fileURLToPath(new URL("../dist-site/", import.meta.url));
const pages = [
  "index.html",
  "onboarding/index.html",
  "privacy/index.html",
  "terms/index.html",
  "tech/index.html",
  "try/index.html",
  "demo/index.html",
  "experiment/index.html",
];
for (const page of pages) {
  const html = readFileSync(resolve(output, page), "utf8");
  for (const [, asset] of html.matchAll(/(?:src|href)="(\/[^"#?]+)"/g)) {
    assert(
      existsSync(resolve(output, asset.slice(1))),
      `Missing asset: ${asset}`,
    );
  }
}
for (const path of readdirSync(output, { recursive: true })) {
  if (!/\.(html|css|js)$/.test(path)) continue;
  const content = readFileSync(resolve(output, path), "utf8");
  assert(
    !/\/(Users|private\/var|home)\//.test(content),
    `Local filesystem path in ${path}`,
  );
  for (const [, asset] of content.matchAll(/url\(["']?(\/assets\/[^)"']+)/g)) {
    assert(
      existsSync(resolve(output, asset.slice(1))),
      `Missing CSS asset: ${asset}`,
    );
  }
}
// Link previews read these from the home page only; the address must be the
// public one because crawlers do not resolve relative paths.
const siteUrl = "https://www.careerform.kr/";
const home = readFileSync(resolve(output, "index.html"), "utf8");
const attribute = (tag, key, value, wanted) => {
  const element = home.match(
    new RegExp(`<${tag}\\s[^>]*${key}="${value}"[^>]*>`),
  )?.[0];
  assert(element, `Missing ${tag} ${key}="${value}" on the home page`);
  const found = element.match(new RegExp(`${wanted}="([^"]+)"`))?.[1];
  assert(found, `Empty ${wanted} on ${tag} ${key}="${value}"`);
  return found;
};
attribute("meta", "property", "og:title", "content");
attribute("meta", "property", "og:description", "content");
assert.equal(attribute("meta", "property", "og:url", "content"), siteUrl);
assert.equal(attribute("link", "rel", "canonical", "href"), siteUrl);
const image = attribute("meta", "property", "og:image", "content");
assert(image.startsWith(siteUrl), `og:image must be under ${siteUrl}`);
assert(
  existsSync(resolve(output, image.slice(siteUrl.length))),
  `Missing og:image file: ${image}`,
);
console.log("Website routes, assets and filesystem independence verified.");
