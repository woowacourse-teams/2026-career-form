import { fileURLToPath } from "node:url";
import { defineConfig } from "vite";
const sitePath = (path: string) =>
  fileURLToPath(new URL(`./site/${path}`, import.meta.url));
export default defineConfig({
  root: sitePath(""),
  envDir: sitePath(""),
  // Files that need an address that survives a rebuild, such as the link
  // preview image the home page names by absolute URL.
  publicDir: sitePath("public"),
  resolve: { alias: { "wxt/browser": sitePath("demo/browser.ts") } },
  build: {
    outDir: "../dist-site",
    emptyOutDir: true,
    rollupOptions: {
      input: {
        home: sitePath("index.html"),
        onboarding: sitePath("onboarding/index.html"),
        privacy: sitePath("privacy/index.html"),
        terms: sitePath("terms/index.html"),
        tech: sitePath("tech/index.html"),
        try: sitePath("try/index.html"),
        demo: sitePath("demo/index.html"),
        experiment: sitePath("experiment/index.html"),
      },
    },
  },
  server: { host: "127.0.0.1", port: 4175, strictPort: true },
  preview: { host: "127.0.0.1", port: 4175, strictPort: true },
});
