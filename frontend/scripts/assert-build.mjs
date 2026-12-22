import { readFile, readdir } from "node:fs/promises";
import { resolve } from "node:path";
import { assertBuildInfo } from "./assert-build-info.mjs";

const outputDirectory = resolve(".output/chrome-mv3");
const manifest = JSON.parse(
  await readFile(resolve(outputDirectory, "manifest.json"), "utf8"),
);

assertBuildInfo(
  await readFile(resolve(outputDirectory, "build-info.json"), "utf8"),
  await readFile(resolve(outputDirectory, "background.js"), "utf8"),
);

if (manifest.manifest_version !== 3) {
  throw new Error("Chrome Manifest V3 산출물이 필요합니다.");
}

if (manifest.action?.default_popup) {
  throw new Error("툴바 아이콘은 팝업 없이 지원서 패널을 직접 열어야 합니다.");
}

if (
  manifest.commands?._execute_action?.suggested_key?.default !== "Alt+Shift+C"
) {
  throw new Error("툴바 action과 같은 지원서 패널 열기 단축키가 필요합니다.");
}

if (
  manifest.options_ui?.page !== "options.html" ||
  manifest.options_ui?.open_in_tab !== true
) {
  throw new Error("options_ui가 새 탭의 options.html을 가리켜야 합니다.");
}

if (manifest.side_panel?.default_path !== "sidepanel.html") {
  throw new Error("side_panel.default_path가 sidepanel.html이어야 합니다.");
}

const autofillContentScript = manifest.content_scripts?.find((contentScript) =>
  contentScript.js?.includes("content-scripts/autofill.js"),
);
if (
  !autofillContentScript ||
  !autofillContentScript.matches?.includes("http://*/*") ||
  !autofillContentScript.matches?.includes("https://*/*")
) {
  throw new Error(
    "HTTP(S) 지원서 페이지용 autofill content script가 필요합니다.",
  );
}

if (autofillContentScript.all_frames !== true) {
  throw new Error(
    "frame 안 지원서를 위해 autofill content script가 모든 frame에서 실행되어야 합니다.",
  );
}

const permissions = new Set(manifest.permissions);
if (
  !permissions.has("activeTab") ||
  !permissions.has("storage") ||
  !permissions.has("unlimitedStorage") ||
  !permissions.has("sidePanel") ||
  !permissions.has("scripting")
) {
  throw new Error(
    "현재 탭, 프로필 저장, 첨부 파일 저장, side panel, 지원서 패널 주입 권한이 필요합니다.",
  );
}

const hostPermissions = manifest.host_permissions ?? [];
if (
  hostPermissions.some((permission) =>
    ["<all_urls>", "http://*/*", "https://*/*"].includes(permission),
  )
) {
  throw new Error(
    "자동 기입 API에는 넓은 host permission을 포함할 수 없습니다.",
  );
}

if (manifest.background?.service_worker !== "background.js") {
  throw new Error(
    "자동 기입 API 중계를 위한 background service worker가 필요합니다.",
  );
}

await Promise.all(
  [
    "background.js",
    "popup.html",
    "options.html",
    "sidepanel.html",
    "onboarding.html",
    "onboarding-guide.html",
    "content-scripts/autofill.js",
    "content-scripts/autofill.css",
    // Re-injected by open-in-page-panel.ts for tabs opened before install.
    "content-scripts/verified-js-result-main.js",
  ].map((fileName) => readFile(resolve(outputDirectory, fileName))),
);

const autofillArtifact = await readFile(
  resolve(outputDirectory, "content-scripts", "autofill.js"),
  "utf8",
);
if (
  autofillArtifact.includes(
    "필드 탐지와 프로필 연결을 비식별 목업으로 확인합니다.",
  )
) {
  throw new Error(
    "프로덕션 자동 기입 산출물에 목업 화면이 포함되어서는 안 됩니다.",
  );
}

// Resume PDF import (#470) ships pdf.js as separate files; the content script
// imports them on demand instead of carrying the library on every page.
const pdfjsFiles = ["pdfjs/pdf.min.mjs", "pdfjs/pdf.worker.min.mjs"];
await Promise.all(
  pdfjsFiles.map((fileName) => readFile(resolve(outputDirectory, fileName))),
);
const accessible = new Set(
  (manifest.web_accessible_resources ?? []).flatMap(
    (entry) => entry.resources ?? [],
  ),
);
// Korean PDFs that name a predefined CMap need the packed set (#470).
const packageCMaps = (
  await readdir(resolve("node_modules/pdfjs-dist/cmaps"))
).filter((fileName) => fileName.endsWith(".bcmap"));
const builtCMaps = new Set(
  await readdir(resolve(outputDirectory, "pdfjs", "cmaps")),
);
if (
  packageCMaps.length === 0 ||
  packageCMaps.some((fileName) => !builtCMaps.has(fileName)) ||
  !["UniKS-UCS2-H.bcmap", "KSCms-UHC-H.bcmap", "Adobe-Korea1-UCS2.bcmap"].every(
    (fileName) => builtCMaps.has(fileName),
  )
) {
  throw new Error("pdf.js CMap 묶음 전체가 빌드에 포함되어야 합니다.");
}
if (!accessible.has("pdfjs/cmaps/*")) {
  throw new Error("pdf.js CMap 파일이 web_accessible_resources에 필요합니다.");
}
if (pdfjsFiles.some((fileName) => !accessible.has(fileName))) {
  throw new Error(
    "이력서 PDF 글자 추출 파일이 web_accessible_resources에 필요합니다.",
  );
}
if (autofillArtifact.includes("Invalid PDF structure")) {
  throw new Error("autofill content script에 pdf.js가 들어가서는 안 됩니다.");
}

const assetNames = await readdir(resolve(outputDirectory, "assets"));
const fontAssets = assetNames.filter((fileName) => fileName.endsWith(".woff2"));

if (fontAssets.length === 0) {
  throw new Error("Pretendard 로컬 WOFF2 폰트가 빌드에 포함되어야 합니다.");
}

const styleSheets = await Promise.all(
  assetNames
    .filter((fileName) => fileName.endsWith(".css"))
    .map((fileName) =>
      readFile(resolve(outputDirectory, "assets", fileName), "utf8"),
    ),
);

if (
  !styleSheets.some((styleSheet) => styleSheet.includes("Pretendard Variable"))
) {
  throw new Error("확장 프로그램의 기본 서체가 Pretendard여야 합니다.");
}
