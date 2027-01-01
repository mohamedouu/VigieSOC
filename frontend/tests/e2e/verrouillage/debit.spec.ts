import { writeFileSync } from "node:fs";
import { join } from "node:path";
import { expect, test } from "@playwright/test";
import { SessionApi } from "../aide/api";
import { DEMO } from "../aide/session";

/**
 * Ce test déclenche la limitation de débit du frontal et verrouille un compte : il s'exécute en dernier, dans son
 * propre projet Playwright, pour ne gêner aucun autre test.
 */
test.describe("Force brute sur la connexion (S3)", () => {
  test.slow();

  test.beforeAll(({ baseURL }) => {
    test.skip(!baseURL?.startsWith("https://"), "Ce test exige la pile complète sur https://localhost.");
  });

  test("100 connexions rapides : au moins un 429, et le compte visé est verrouillé par le backend (ES-03)", async ({
    request,
    baseURL,
  }) => {
    const administrateur = await SessionApi.ouvrir(DEMO.administrateur, baseURL!);
    const identifiant = `e2e-verrou-${Date.now().toString(36)}`;
    const cree = await administrateur.post<{ motDePasseTemporaire: string }>("/api/utilisateurs", {
      nomComplet: "Compte à verrouiller",
      identifiant,
      email: `${identifiant}@exemple.test`,
      role: "DECLARANT",
      habilitation: "INTERNE",
    });
    await administrateur.fermer();

    const jeton = async () => (await request.storageState()).cookies.find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
    await request.get("/api/auth/moi"); // cookie CSRF
    const entetes = { "X-XSRF-TOKEN": await jeton() };
    const mauvais = { identifiant, motDePasse: "mauvais mot de passe" };

    const temoin = await request.post("/api/auth/connexion", { headers: entetes, data: mauvais });
    expect(temoin.status()).toBe(401);
    const messageTemoin = ((await temoin.json()) as { detail: string }).detail;

    // 100 tentatives à la suite, aussi vite que possible : on note la première 429 et le temps écoulé
    const debut = Date.now();
    const statuts: number[] = [];
    for (let i = 0; i < 100; i++) {
      statuts.push((await request.post("/api/auth/connexion", { headers: entetes, data: mauvais })).status());
    }
    const duree = Date.now() - debut;
    const premier429 = statuts.indexOf(429) + 1; // numéro (1-based) de la première tentative limitée
    const mesure = {
      tentatives: statuts.length,
      dureeMs: duree,
      premiere429: premier429,
      reponses401: statuts.filter((s) => s === 401).length,
      reponses429: statuts.filter((s) => s === 429).length,
      verrouillageBackendApres: 5,
    };
    writeFileSync(join(__dirname, "..", "..", "..", "test-results", "mesure-s3.json"), JSON.stringify(mesure, null, 2));
    expect(premier429).toBeGreaterThan(0);
    expect(mesure.reponses401).toBeGreaterThanOrEqual(5); // assez d'échecs pour le verrouillage
    expect(statuts.every((s) => s === 401 || s === 429)).toBeTruthy();

    // Le bon mot de passe est maintenant refusé, avec exactement le même message qu'un mauvais mot de passe
    await new Promise((r) => setTimeout(r, 2_500)); // laisse retomber la limitation de débit
    const verrouille = await request.post("/api/auth/connexion", {
      headers: entetes,
      data: { identifiant, motDePasse: cree.motDePasseTemporaire },
    });
    expect(verrouille.status()).toBe(401);
    expect(((await verrouille.json()) as { detail: string }).detail).toBe(messageTemoin);
  });
});
