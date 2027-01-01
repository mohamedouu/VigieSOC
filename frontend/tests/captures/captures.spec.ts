import { mkdirSync } from "node:fs";
import { join } from "node:path";
import { expect, test, type Page } from "@playwright/test";
import { affecterParApi, DECLARATION_TEST, declarerParApi, qualifierParApi, SessionApi } from "../e2e/aide/api";
import { codeFrais, connecter, creerCompte, deconnecter, DEMO, motDePasseDemo, remplirCode, saisirIdentifiants } from "../e2e/aide/session";

/** Une capture par vue des maquettes, en 1440 × 900, dans VIGIESOC_CAPTURES (sinon test-results/captures). */
const DOSSIER = process.env.VIGIESOC_CAPTURES ?? join(__dirname, "..", "..", "test-results", "captures");
mkdirSync(DOSSIER, { recursive: true });

async function capturer(page: Page, vue: string) {
  await page.waitForTimeout(400); // fin des transitions
  await page.screenshot({ path: join(DOSSIER, `${vue}.png`) });
}

/** L'incident de démonstration d'origine : la plus petite référence (les tests en créent des copies). */
function plusAncien(liste: { id: string; reference: string }[]) {
  return [...liste].sort((a, b) => a.reference.localeCompare(b.reference))[0]?.id;
}

function fenetre(page: Page) {
  return page.getByRole("dialog");
}

test.describe("Captures des 21 vues", () => {
  test.slow();

  test("E01, E01-erreur, E01b, E12-session, puis le déclarant : E05, E06-declarant, E08, E12", async ({ page }) => {
    await page.goto("/connexion");
    await capturer(page, "E01");

    await saisirIdentifiants(page, DEMO.declarant, "mauvais mot de passe");
    await expect(page.getByRole("alert")).toBeVisible();
    await capturer(page, "E01-erreur");

    await page.goto("/connexion?expiree=1");
    await expect(page.getByRole("heading", { name: "Session expirée" })).toBeVisible();
    await capturer(page, "E12-session");

    await saisirIdentifiants(page, DEMO.declarant, motDePasseDemo());
    await expect(page.getByRole("heading", { name: "Code de vérification" })).toBeVisible();
    await capturer(page, "E01b");
    await remplirCode(page, await codeFrais(DEMO.declarant));
    await page.getByRole("button", { name: "Vérifier" }).click();
    await expect(page).toHaveURL(/\/$/);

    await page.goto("/incidents/nouveau");
    await expect(page.getByRole("heading", { name: /Déclarer/ })).toBeVisible();
    await capturer(page, "E05");

    // La vue limitée du déclarant sur un incident traité par le SOC (incident de démonstration « Connexions VPN »)
    const mien = await page.request.get("/api/incidents?recherche=VPN");
    const { contenu } = (await mien.json()) as { contenu: { id: string; reference: string }[] };
    const idVpn = plusAncien(contenu) ?? (await page.request.get("/api/incidents").then(async (r) => ((await r.json()) as { contenu: { id: string }[] }).contenu[0].id));
    await page.goto(`/incidents/${idVpn}`);
    await expect(page.getByRole("heading", { name: "Propriétés" })).toBeVisible();
    await capturer(page, "E06-declarant");

    // E08 : une demande de modification sur un incident neuf (sans demande en attente)
    const jeton = (await page.context().cookies()).find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
    const neuf = await page.request.post("/api/incidents", {
      headers: { "X-XSRF-TOKEN": jeton },
      data: { ...DECLARATION_TEST, titre: "Incident pour la capture de la demande" },
    });
    const { id: idNeuf } = (await neuf.json()) as { id: string };
    await page.goto(`/incidents/${idNeuf}`);
    await page.getByRole("button", { name: "Demander une modification" }).click();
    await expect(fenetre(page)).toBeVisible();
    await capturer(page, "E08");
    await page.keyboard.press("Escape");

    await page.goto("/incidents/00000000-0000-0000-0000-000000000000");
    await expect(page.getByRole("heading", { name: "Page indisponible" })).toBeVisible();
    await capturer(page, "E12");
  });

  test("Analyste et Responsable : E03, E06, E07, E09, E08-decision, E04, E04-vide", async ({ page, baseURL }) => {
    const declarant = await SessionApi.ouvrir(DEMO.declarant, baseURL!);
    const id = await declarerParApi(declarant, "Connexion inhabituelle sur la messagerie partagée");

    await connecter(page, DEMO.analyste);
    await capturer(page, "E03");

    const vpn = await page.request.get("/api/incidents?recherche=VPN");
    const { contenu } = (await vpn.json()) as { contenu: { id: string; reference: string }[] };
    await page.goto(`/incidents/${plusAncien(contenu) ?? id}`);
    await expect(page.getByRole("heading", { name: "Propriétés" })).toBeVisible();
    await capturer(page, "E06");

    await page.goto(`/incidents/${id}`);
    await page.getByRole("button", { name: /^Qualifier/ }).click();
    await expect(fenetre(page).getByText(/Proposition automatique/)).toBeVisible();
    await capturer(page, "E07");
    await page.keyboard.press("Escape");

    const analyste = await SessionApi.ouvrir(DEMO.analyste, baseURL!);
    await qualifierParApi(analyste, id);
    await deconnecter(page);

    await connecter(page, DEMO.responsable);
    await page.goto(`/incidents/${id}`);
    await page.getByRole("button", { name: "Assigner" }).click();
    await expect(fenetre(page).getByRole("radiogroup")).toBeVisible();
    await capturer(page, "E09");
    await page.keyboard.press("Escape");

    await page.goto("/incidents");
    await expect(page.locator("tbody tr").first()).toBeVisible();
    await capturer(page, "E04");
    await page.goto("/incidents?recherche=aucun-resultat-xyz");
    await expect(page.getByRole("button", { name: "Effacer les filtres" })).toBeVisible();
    await capturer(page, "E04-vide");
    await deconnecter(page);

    const responsable = await SessionApi.ouvrir(DEMO.responsable, baseURL!);
    await affecterParApi(responsable, id, "Youssef Benali");
    await responsable.fermer();
    await declarant.post(`/api/incidents/${id}/demandes`, {
      champ: "TITRE",
      nouvelleValeur: "Connexion inhabituelle sur la messagerie partagée du service",
      justification: "Le titre doit préciser la messagerie concernée.",
    });
    await declarant.fermer();
    await analyste.fermer();

    await connecter(page, DEMO.analyste);
    await page.goto(`/incidents/${id}`);
    await page.getByRole("button", { name: "Traiter la demande" }).first().click();
    await expect(fenetre(page).getByText("Valeur demandée")).toBeVisible();
    await capturer(page, "E08-decision");
  });

  test("Auditeur : E10, E10-altere (réponse de vérification simulée)", async ({ page }) => {
    await connecter(page, DEMO.auditeur);
    await page.goto("/audit");
    await expect(page.locator("tbody tr").first()).toBeVisible();
    await page.getByRole("button", { name: /Vérifier l.intégrité/ }).click();
    await expect(page.getByText("Journal intègre.")).toBeVisible();
    await capturer(page, "E10");

    // Le journal local est intact : la réponse « altéré » est simulée pour montrer le bandeau rouge de la maquette
    await page.route("**/api/audit/verification", (route) =>
      route.fulfill({ json: { intact: false, lignesVerifiees: 2, premiereLigneAlteree: 2 } }),
    );
    await page.reload();
    await page.getByRole("button", { name: /Vérifier l.intégrité/ }).click();
    await expect(page.getByText(/Altération détectée/)).toBeVisible();
    await capturer(page, "E10-altere");
  });

  test("Administrateur : E11, E11-creer, E11-modifier, puis E02 avec un compte neuf", async ({ page }) => {
    await connecter(page, DEMO.administrateur);
    await page.goto("/utilisateurs");
    await expect(page.locator("tbody tr").first()).toBeVisible();
    await capturer(page, "E11");

    await page.getByRole("button", { name: "Créer un compte" }).click();
    await expect(fenetre(page)).toBeVisible();
    await capturer(page, "E11-creer");
    await page.keyboard.press("Escape");

    await page.locator(`tr[data-identifiant="${DEMO.analyste}"]`).getByRole("button", { name: "Modifier" }).click();
    await expect(fenetre(page)).toBeVisible();
    await capturer(page, "E11-modifier");
    await page.keyboard.press("Escape");

    const compte = await creerCompte(page, "DECLARANT", "INTERNE");
    await deconnecter(page);

    await saisirIdentifiants(page, compte.identifiant, compte.motDePasseTemporaire);
    await expect(page.getByRole("heading", { name: "Choisir un mot de passe" })).toBeVisible();
    await page.getByLabel("Nouveau mot de passe").fill("phrase secrete pour la capture 2027");
    await page.getByLabel("Confirmer le mot de passe").fill("phrase secrete pour la capture 2027");
    await page.getByRole("button", { name: "Continuer" }).click();
    await expect(page).toHaveURL(/\/connexion\/mfa$/);
    await expect(page.locator("[data-test=cle]")).toHaveText(/^[A-Z2-7 ]{16,}$/);
    await capturer(page, "E02");
  });
});
