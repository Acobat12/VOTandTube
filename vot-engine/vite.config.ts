import path from "node:path";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { defineConfig } from "vite";
import { availableLangs, availableTTS } from "@vot.js/shared/consts";

const rootDir = path.dirname(fileURLToPath(import.meta.url));
const assetsDir = path.resolve(rootDir, "../vot-android/src/main/assets/vot");
const legacyCatalog = JSON.parse(readFileSync(path.join(assetsDir, "catalog.json"), "utf8"));

export default defineConfig({
  plugins: [{
    name: "vot-android-catalog",
    generateBundle() {
      this.emitFile({ type: "asset", fileName: "catalog.json", source: JSON.stringify({
        sourceLanguages: availableLangs,
        targetLanguages: availableTTS,
        oauthClientId: legacyCatalog.oauthClientId,
        oauthRedirectUri: legacyCatalog.oauthRedirectUri,
      }, null, 2) });
    },
  }],
  resolve: {
    alias: [
      { find: "@vot.js/shared/config", replacement: path.join(rootDir, "src/shims/votSharedConfig.ts") },
      { find: "@vot.js/shared/secure", replacement: path.join(rootDir, "src/shims/votSharedSecure.ts") },
    ],
  },
  build: {
    target: "es2020",
    outDir: assetsDir,
    emptyOutDir: false,
    minify: false,
    lib: {
      entry: path.join(rootDir, "src/runtime/android/engine.ts"),
      name: "VotAndroid",
      formats: ["iife"],
      fileName: () => "engine.js",
    },
  },
});
