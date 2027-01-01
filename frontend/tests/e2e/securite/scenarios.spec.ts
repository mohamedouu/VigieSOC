import { randomUUID } from "node:crypto";
import { expect, test } from "@playwright/test";
import { DECLARATION_TEST, SessionApi } from "../aide/api";
import { connecter, DEMO } from "../aide/session";

/**
 * Scénarios d'attaque S1 et S2 du modèle de menaces, résultat « Après » : chaque test affirme que l'attaque échoue.
 * Le même fichier, rejoué sur la version volontairement vulnérable, doit échouer.
 */
test.describe("Scénarios S1 et S2", () => {
  test.slow();

  test("S1 — IDOR : l'incident d'un autre déclarant est introuvable, comme un identifiant aléatoire ; le refus est journalisé", async ({
    page,
    baseURL,
  }) => {
    const victime = await SessionApi.ouvrir(DEMO.declarant, baseURL!);
    const cible = await victime.post<{ id: string; reference: string }>("/api/incidents", {
      ...DECLARATION_TEST,
      titre: "Incident confidentiel d'un autre déclarant",
    });
    await victime.fermer();

    // (1) Par l'API : même statut et même corps, octet pour octet, que pour un incident qui n'existe pas
    const attaquant = await SessionApi.ouvrir(DEMO.autreDeclarant, baseURL!);
    const refus = await attaquant.brute("GET", `/api/incidents/${cible.id}`);
    const inconnu = await attaquant.brute("GET", `/api/incidents/${randomUUID()}`);
    expect(refus.status()).toBe(404);
    expect(inconnu.status()).toBe(404);
    const corpsRefus = await refus.text();
    expect(corpsRefus).toBe(await inconnu.text());
    expect(corpsRefus).not.toContain(cible.reference);
    expect(corpsRefus).not.toContain("accès refusé");
    await attaquant.fermer();

    // (2) Par l'interface : la page E12, sans distinction entre « interdit » et « inexistant »
    await connecter(page, DEMO.autreDeclarant);
    await page.goto(`/incidents/${cible.id}`);
    await expect(page.getByRole("heading", { name: "Page indisponible" })).toBeVisible();
    await expect(page.getByText("Cette page n’existe pas ou vous n’y avez pas accès.")).toBeVisible();
    await expect(page.getByText(cible.reference)).toHaveCount(0);

    // (3) Le refus est dans le journal d'audit, visible par l'auditeur dans E10
    await page.context().clearCookies();
    await connecter(page, DEMO.auditeur);
    await page.goto(`/audit?action=INCIDENT_LECTURE&resultat=REFUS&acteur=${DEMO.autreDeclarant}`);
    const ligne = page.locator("tbody tr").filter({ hasText: cible.reference }).first();
    await expect(ligne).toBeVisible();
    await expect(ligne).toContainText(DEMO.autreDeclarant);
    await expect(ligne).toContainText("Refus");
  });

  const TITRE_XSS = `<img src=x onerror="document.title='XSS'">`;
  const DESCRIPTION_XSS = `Texte piégé : <script>document.title='XSS'</script> et <img src=x onerror="document.title='XSS'"> dans la description.`;

  test("S2 (a) et (c) — XSS stockée sans WAF : le texte est stocké tel quel et affiché comme du texte, jamais exécuté", async ({
    page,
  }) => {
    // (a) Déclaration directement sur le backend, sans le frontal : le texte est accepté et stocké tel quel
    const declarant = await SessionApi.ouvrir(DEMO.declarant, "http://127.0.0.1:8080");
    const reponse = await declarant.brute("POST", "/api/incidents", {
      ...DECLARATION_TEST,
      titre: TITRE_XSS,
      description: DESCRIPTION_XSS,
    });
    expect(reponse.status(), await reponse.text()).toBe(201);
    const { id } = (await reponse.json()) as { id: string };

    // (c) L'API renvoie le texte brut : ce n'est pas le serveur qui encode, c'est l'affichage qui protège (ES-07)
    const lu = await declarant.get<{ titre: string; description: string }>(`/api/incidents/${id}`);
    expect(lu.titre).toBe(TITRE_XSS);
    expect(lu.description).toBe(DESCRIPTION_XSS);
    await declarant.fermer();

    // (a) suite : l'analyste ouvre E06 ; rien ne s'exécute
    const dialogues: string[] = [];
    const violationsCsp: string[] = [];
    page.on("dialog", (d) => {
      dialogues.push(d.message());
      void d.dismiss();
    });
    page.on("console", (m) => {
      if (/Content.Security.Policy|Refused to/i.test(m.text())) violationsCsp.push(m.text());
    });
    await connecter(page, DEMO.analyste);
    await page.goto(`/incidents/${id}`);
    await expect(page.getByRole("heading", { name: TITRE_XSS })).toBeVisible();
    await expect(page.getByText(DESCRIPTION_XSS)).toBeVisible();
    await page.waitForTimeout(1_000); // le temps qu'un éventuel onerror se déclenche
    expect(await page.title()).not.toBe("XSS");
    await expect(page.locator("main img")).toHaveCount(0); // la balise est du texte, pas un élément
    await expect(page.locator("main script")).toHaveCount(0);
    expect(dialogues).toEqual([]);
    expect(violationsCsp).toEqual([]);
  });

  test("S2 (b) — XSS stockée avec WAF : la même déclaration est bloquée par ModSecurity (403)", async ({ baseURL }) => {
    test.skip(!baseURL?.startsWith("https://"), "Exige la pile complète sur https://localhost.");
    const declarant = await SessionApi.ouvrir(DEMO.declarant, baseURL!);
    const reponse = await declarant.brute("POST", "/api/incidents", {
      ...DECLARATION_TEST,
      titre: TITRE_XSS,
      description: DESCRIPTION_XSS,
    });
    expect(reponse.status()).toBe(403);
    await declarant.fermer();
  });
});
