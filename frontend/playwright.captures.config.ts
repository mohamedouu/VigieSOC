import { defineConfig } from "@playwright/test";
import base from "./playwright.config";

/** Captures d'écran des 21 vues (hors suite de tests) : npx playwright test -c playwright.captures.config.ts */
export default defineConfig({
  ...base,
  testDir: "./tests/captures",
  projects: [{ name: "captures", use: base.use }],
});
