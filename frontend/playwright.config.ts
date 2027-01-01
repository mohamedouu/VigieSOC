import { defineConfig, devices } from "@playwright/test";

/**
 * Tests de bout en bout contre la pile lancée par Docker Compose (aucun serveur démarré ici).
 * Par défaut, ils passent par Nginx (https://localhost) ; VIGIESOC_URL permet de viser une autre adresse.
 */
export default defineConfig({
  testDir: "./tests/e2e",
  // Sous-dossier : Playwright vide outputDir à chaque lancement, et test-results/secrets-mfa.json doit survivre
  outputDir: "./test-results/playwright",
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 90_000, // un test peut attendre le pas TOTP suivant (30 s), parfois pour deux comptes
  reporter: [["list"], ["html", { open: "never" }]],
  use: {
    baseURL: process.env.VIGIESOC_URL ?? "https://localhost",
    ignoreHTTPSErrors: true, // certificat local auto-signé
    viewport: { width: 1440, height: 900 },
    locale: "fr-FR",
    timezoneId: "Africa/Casablanca",
    trace: "retain-on-failure",
  },
  projects: [
    { name: "fonctionnel", testMatch: /fonctionnel\/.*\.spec\.ts/, use: { ...devices["Desktop Chrome"] } },
    {
      name: "securite",
      testMatch: /securite\/.*\.spec\.ts/,
      dependencies: ["fonctionnel"],
      use: { ...devices["Desktop Chrome"] },
    },
    {
      // En dernier : ce projet déclenche la limitation de débit et verrouille un compte
      name: "verrouillage",
      testMatch: /verrouillage\/.*\.spec\.ts/,
      dependencies: ["securite"],
      use: { ...devices["Desktop Chrome"] },
    },
  ],
});
