import { execFileSync } from "node:child_process";
import { join } from "node:path";
import { expect, test } from "@playwright/test";
import { SessionApi } from "../aide/api";
import { DEMO } from "../aide/session";
import { COMMENTAIRES_TECHNIQUES, DECLARATIONS_DEMO } from "./textes-legitimes";

/** Tests du frontal : ils passent par https://localhost (Nginx + ModSecurity), jamais par le port 8080. */
test.describe("Frontal Nginx + ModSecurity", () => {
  test.slow();

  test.beforeAll(({ baseURL }) => {
    test.skip(!baseURL?.startsWith("https://"), "Ces tests exigent la pile complète sur https://localhost.");
  });

  test("(1) HSTS et CSP sur l'interface ; 401 avec HSTS sur l'API sans session", async ({ request }) => {
    const accueil = await request.get("/", { maxRedirects: 0 });
    expect(accueil.status()).toBe(200);
    expect(accueil.headers()["strict-transport-security"]).toMatch(/max-age=31536000/);
    expect(accueil.headers()["content-security-policy"]).toMatch(/default-src 'self'/);
    expect(accueil.headers()["content-security-policy"]).toMatch(/script-src 'nonce-/);
    expect(accueil.headers()["server"]).toBe("nginx"); // jamais de version
    expect(accueil.headers()["x-powered-by"]).toBeUndefined();

    const moi = await request.get("/api/auth/moi");
    expect(moi.status()).toBe(401);
    expect(moi.headers()["strict-transport-security"]).toMatch(/max-age=31536000/);
    expect(moi.headersArray().filter((h) => h.name.toLowerCase() === "strict-transport-security")).toHaveLength(1);
  });

  test("(2) PATCH /api/utilisateurs/{id} par l'Administrateur passe le WAF", async ({ baseURL }) => {
    const administrateur = await SessionApi.ouvrir(DEMO.administrateur, baseURL!);
    const page = await administrateur.get<{ contenu: { id: string; identifiant: string; nomComplet: string }[] }>(
      "/api/utilisateurs?taille=100",
    );
    const compte = page.contenu.find((c) => c.identifiant === DEMO.declarant)!;
    // Un PATCH sans changement : la méthode traverse Nginx et ModSecurity, le compte reste identique
    const modifie = await administrateur.patch<{ identifiant: string; nomComplet: string }>(`/api/utilisateurs/${compte.id}`, {});
    expect(modifie.identifiant).toBe(compte.identifiant);
    expect(modifie.nomComplet).toBe(compte.nomComplet);
    await administrateur.fermer();
  });

  test("(3) une injection SQL dans la recherche est bloquée par ModSecurity (403) et inoffensive sans WAF", async ({
    request,
  }) => {
    const injection = "/api/incidents?recherche=" + encodeURIComponent("' OR 1=1--");
    const bloquee = await request.get(injection);
    expect(bloquee.status()).toBe(403);

    // Sans le frontal (port de développement) : le backend paramètre et valide, jamais d'erreur 500 (ES-15)
    const responsable = await SessionApi.ouvrir(DEMO.responsable, "http://127.0.0.1:8080");
    const directe = await responsable.brute("GET", injection);
    expect([200, 400]).toContain(directe.status());
    if (directe.status() === 200) {
      const page = (await directe.json()) as { contenu: { titre: string }[] };
      expect(page.contenu.every((i) => !i.titre.includes("OR 1=1"))).toBeTruthy();
    }
    await responsable.fermer();
  });

  test("(4) les 15 déclarations de démonstration et 5 commentaires techniques passent le WAF", async ({ baseURL }) => {
    const declarant = await SessionApi.ouvrir(DEMO.declarant, baseURL!);
    const ids: string[] = [];
    for (const d of DECLARATIONS_DEMO) {
      const reponse = await declarant.brute("POST", "/api/incidents", d);
      expect(reponse.status(), `${d.titre} : ${reponse.status()} ${await reponse.text()}`).toBe(201);
      ids.push(((await reponse.json()) as { id: string }).id);
    }
    for (const [i, contenu] of COMMENTAIRES_TECHNIQUES.entries()) {
      const reponse = await declarant.brute("POST", `/api/incidents/${ids[i]}/commentaires`, { contenu });
      expect(reponse.status(), `commentaire ${i + 1} : ${reponse.status()} ${await reponse.text()}`).toBe(201);
    }
    await declarant.fermer();
  });

  test("(5) compose.yaml seul ne publie que le port 443 du frontal", () => {
    const racine = join(__dirname, "..", "..", "..", "..");
    const sortie = execFileSync("docker", ["compose", "-f", "compose.yaml", "config", "--format", "json"], {
      cwd: racine,
      encoding: "utf8",
    });
    const config = JSON.parse(sortie) as { services: Record<string, { ports?: { published?: string | number; host_ip?: string }[] }> };
    const publies = Object.entries(config.services).flatMap(([nom, s]) =>
      (s.ports ?? []).map((p) => `${nom}:${p.host_ip ?? "0.0.0.0"}:${p.published}`),
    );
    expect(publies).toEqual(["nginx:127.0.0.1:443"]);
  });
});
