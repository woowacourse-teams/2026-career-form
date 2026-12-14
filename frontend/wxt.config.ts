import { defineConfig } from "wxt";
import { loadEnv } from "vite";
import {
  generateBuildInfo,
  installedBuildScript,
  serializeBuildInfo,
} from "./scripts/build-info";
import type { BuildInfo } from "./scripts/build-info";
import { readdirSync } from "node:fs";
import { resolve } from "node:path";
import { PANEL_FONT_PATH } from "./src/extension/panel-font-path";
import {
  PDFJS_CMAPS,
  PDFJS_FILES,
} from "./src/profile/resume-import/pdfjs-paths";
import { PANEL_COMMANDS } from "./src/extension/panel-shortcut";

let buildInfo: BuildInfo;

const fileEnv = loadEnv("production", ".", "");
const configuredApiBaseUrl =
  import.meta.env.VITE_API_BASE_URL ?? fileEnv.VITE_API_BASE_URL;

function apiHostPermissions(apiBaseUrl: string | undefined): string[] {
  const value = apiBaseUrl?.trim();
  if (!value) return [];

  const url = new URL(value);
  if (url.protocol !== "http:" && url.protocol !== "https:") {
    throw new Error("VITE_API_BASE_URL은 HTTP(S) origin이어야 합니다.");
  }
  if (
    url.pathname !== "/" ||
    url.search ||
    url.hash ||
    url.username ||
    url.password
  ) {
    throw new Error("VITE_API_BASE_URL에는 origin만 지정할 수 있습니다.");
  }
  return [`${url.origin}/*`];
}

export default defineConfig({
  hooks: {
    "build:before": (wxt) => {
      buildInfo = generateBuildInfo(wxt.config.root);
    },
    "build:publicAssets": (wxt, files) => {
      files.push({
        relativeDest: "build-info.json",
        contents: serializeBuildInfo(buildInfo),
      });
      // Resume PDF text extraction (#470): the pinned pdfjs-dist build, copied as is.
      for (const file of PDFJS_FILES)
        files.push({
          absoluteSrc: resolve(wxt.config.root, file.source),
          relativeDest: file.path,
        });
      // Packed CMaps (and their license) for CJK fonts without ToUnicode maps.
      const cmaps = resolve(wxt.config.root, PDFJS_CMAPS.source);
      for (const name of readdirSync(cmaps))
        files.push({
          absoluteSrc: resolve(cmaps, name),
          relativeDest: `${PDFJS_CMAPS.path}/${name}`,
        });
    },
    "vite:build:extendConfig": (entrypoints, config) => {
      // The in-page panel fetches the font the extension pages already ship.
      // Content scripts cannot import its hashed name: lib mode inlines assets.
      const output = config.build?.rollupOptions?.output;
      if (
        output &&
        !Array.isArray(output) &&
        typeof output.assetFileNames === "string"
      ) {
        const assetFileNames = output.assetFileNames;
        output.assetFileNames = (asset) =>
          asset.names.includes("PretendardVariable.woff2")
            ? PANEL_FONT_PATH
            : assetFileNames;
      }
      if (!entrypoints.some((entrypoint) => entrypoint.type === "background"))
        return;
      config.plugins ??= [];
      config.plugins.push({
        name: "career-form-installed-build",
        generateBundle: {
          order: "post",
          handler(_options, bundle) {
            for (const output of Object.values(bundle)) {
              if (output.type === "chunk" && output.isEntry)
                output.code = installedBuildScript(buildInfo) + output.code;
            }
          },
        },
      });
    },
    "build:manifestGenerated": (_wxt, manifest) => {
      if (manifest.action) delete manifest.action.default_popup;
    },
  },
  manifest: {
    // Opens the in-page panel exactly like a toolbar click.
    commands: PANEL_COMMANDS,
    description: "채용 지원 정보를 안전하게 재사용하는 Chrome 확장 프로그램",
    name: "Career Form",
    host_permissions: [
      ...apiHostPermissions(configuredApiBaseUrl),
      // The Kakao postcode widget renders inside a cross-origin frame; the
      // frame content script can only run there with host access. Approved by
      // the user for the generic address autofill prototype (2026-10-23).
      "https://postcode.map.kakao.com/*",
    ],
    // Silent extension push (userVisibleOnly: false) needs Chrome 121+.
    minimum_chrome_version: "121",
    optional_host_permissions: ["http://*/*", "https://*/*"],
    permissions: [
      "activeTab",
      "storage",
      // Profile attachments (resume/portfolio PDFs) live in storage.local.
      "unlimitedStorage",
      "sidePanel",
      "scripting",
      "alarms",
      "notifications",
      "favicon",
    ],
    side_panel: {
      default_path: "sidepanel.html",
    },
    web_accessible_resources: [
      {
        resources: [
          "side-panel-launcher-logo.png",
          "unsupported-capybara.jpg",
          "capybara-writing.png",
          "autofill-sparkle.webp",
          PANEL_FONT_PATH,
          // The in-page panel (a content script) imports these for resume PDFs.
          ...PDFJS_FILES.map((file) => file.path),
          `${PDFJS_CMAPS.path}/*`,
        ],
        matches: ["http://*/*", "https://*/*"],
      },
    ],
    version: "0.1.0",
  },
  modules: ["@wxt-dev/module-react"],
});
