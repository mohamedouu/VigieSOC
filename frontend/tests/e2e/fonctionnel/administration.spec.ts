import { expect, test, type Page } from "@playwright/test";
import { connecter, creerCompte, deconnecter, DEMO, enroler, saisirIdentifiants } from "../aide/session";

function ligne(page: Page, identifiant: string) {
  return page.locator(`[data-test=compte][data-identifiant="${identifiant}"]`);
}

function fenetre(page: Page) {
  return page.getByRole("dialog");
}

function motDePasseAffiche(page: Page) {
  return page.locator("[data-test=mot-de-passe]");
}

/** Première connexion d'un compte neuf ou réinitialisé : mot de passe temporaire, nouveau mot de passe, enrôlement. */
async function premiereConnexion(page: Page, identifiant: string, motDePasseTemporaire: string, nouveau: string) {
  await saisirIdentifiants(page, identifiant, motDePasseTemporaire);
  await expect(page.getByRole("heading", { name: "Choisir un mot de passe" })).toBeVisible();
  await page.getByLabel("Nouveau mot de passe").fill(nouveau);
  await page.getByLabel("Confirmer le mot de passe").fill(nouveau);
  await page.getByRole("button", { name: "Continuer" }).click();
  await enroler(page, identifiant);
  await expect(page).toHaveURL(/\/$/);
}

test.describe("Journal d'audit et utilisateurs", () => {
  test.slow();

  test("(1) l'auditeur voit le journal et la vérification d'intégrité est verte", async ({ page }) => {
    await connecter(page, DEMO.auditeur);
    await page.getByRole("link", { name: "Journal d’audit" }).click();
    await expect(page).toHaveURL(/\/audit$/);
    const lignes = page.getByRole("table").locator("tbody tr");
    await expect(lignes.first()).toBeVisible();
    expect(await lignes.count()).toBeGreaterThan(5);
    await expect(lignes.first()).toContainText(/Succès|Refusé|Échec/);

    await page.getByRole("button", { name: "Vérifier l’intégrité" }).click();
    const bandeau = page.getByRole("status").filter({ hasText: "Journal intègre." });
    await expect(bandeau).toBeVisible();
    await expect(bandeau).toContainText(/\d+ lignes vérifiées le \d{2}\/\d{2}\/\d{4} \d{2}:\d{2}/);
    await expect(page.getByText("Altération détectée")).toHaveCount(0);

    // le filtre « Résultat » se retrouve dans l'adresse
    await page.getByLabel("Résultat").selectOption("REFUS");
    await expect(page).toHaveURL(/resultat=REFUS/);
    await expect(lignes.first()).toBeVisible();
    for (const texte of await lignes.allInnerTexts()) expect(texte).toContain("Refusé");
  });

  test("(2) l'Administrateur crée un compte : le mot de passe temporaire est montré une seule fois", async ({ page }) => {
    await connecter(page, DEMO.administrateur);
    await page.goto("/utilisateurs");
    await expect(ligne(page, DEMO.analyste)).toBeVisible();

    const identifiant = `e2e-ui-${Date.now().toString(36)}`;
    await page.getByRole("button", { name: "Créer un compte" }).click();
    await fenetre(page).getByLabel("Nom complet").fill("Amine Bennani");
    await fenetre(page).getByLabel("Identifiant").fill(identifiant);
    await fenetre(page).getByLabel("Adresse e-mail").fill(`${identifiant}@organisation.example`);
    await fenetre(page).getByLabel("Rôle").selectOption("ANALYSTE");
    await fenetre(page).getByLabel("Habilitation").selectOption("CONFIDENTIEL");
    await fenetre(page).getByRole("button", { name: "Créer le compte" }).click();

    await expect(fenetre(page).getByRole("heading", { name: "Compte créé" })).toBeVisible();
    await expect(motDePasseAffiche(page)).toBeVisible();
    const motDePasse = (await motDePasseAffiche(page).textContent()) ?? "";
    expect(motDePasse.length).toBeGreaterThanOrEqual(12);
    await expect(fenetre(page)).toContainText("montré qu’une seule fois");

    await fenetre(page).getByRole("button", { name: "Fermer", exact: true }).click();
    await expect(motDePasseAffiche(page)).toHaveCount(0);
    expect(await page.content()).not.toContain(motDePasse);
    await expect(page.getByText("Compte créé.")).toBeVisible();
    const nouvelle = ligne(page, identifiant);
    await expect(nouvelle).toContainText("Amine Bennani");
    await expect(nouvelle).toContainText("Analyste SOC");
    await expect(nouvelle).toContainText("CONFIDENTIEL");
    await expect(nouvelle).toContainText("À activer");
  });

  test("(3) changer le rôle d'un analyste qui traite des incidents est refusé (RG-19, 409)", async ({ page }) => {
    await connecter(page, DEMO.administrateur);
    await page.goto("/utilisateurs");
    const analyste = ligne(page, DEMO.analyste);
    await expect(analyste).toContainText("Analyste SOC");
    await analyste.getByRole("button", { name: "Modifier" }).click();
    await expect(fenetre(page).getByRole("heading", { name: /Modifier le compte de/ })).toBeVisible();
    await expect(fenetre(page).getByRole("button", { name: "Enregistrer" })).toBeDisabled(); // rien à changer
    await fenetre(page).getByLabel("Rôle").selectOption("AUDITEUR");
    await fenetre(page).getByRole("button", { name: "Enregistrer" }).click();
    await expect(fenetre(page).getByRole("alert")).toContainText(/incident\(s\) en traitement/);
    await fenetre(page).getByRole("button", { name: "Annuler" }).click();
    await expect(analyste).toContainText("Analyste SOC"); // rien n'a changé
  });

  test("(4) réinitialisation : nouveau mot de passe, puis le compte se reconnecte, le change et ré-enrôle la MFA", async ({
    page,
  }) => {
    await connecter(page, DEMO.administrateur);
    const compte = await creerCompte(page, "DECLARANT", "INTERNE");
    await deconnecter(page);
    await premiereConnexion(page, compte.identifiant, compte.motDePasseTemporaire, "premiere phrase secrete 2026");
    await deconnecter(page);

    await connecter(page, DEMO.administrateur);
    await page.goto("/utilisateurs");
    const ligneCompte = ligne(page, compte.identifiant);
    await expect(ligneCompte).toContainText("Activée");
    await ligneCompte.getByRole("button", { name: "Réinitialiser" }).click();
    await expect(fenetre(page)).toContainText("mot de passe temporaire");
    await fenetre(page).getByRole("button", { name: "Confirmer la réinitialisation" }).click();
    await expect(motDePasseAffiche(page)).toBeVisible();
    const nouveauTemporaire = (await motDePasseAffiche(page).textContent()) ?? "";
    expect(nouveauTemporaire).not.toBe(compte.motDePasseTemporaire);
    await fenetre(page).getByRole("button", { name: "Fermer", exact: true }).click();
    await expect(motDePasseAffiche(page)).toHaveCount(0);
    await expect(page.getByText("Compte réinitialisé.")).toBeVisible();
    await expect(ligneCompte).toContainText("À activer"); // la MFA est à refaire
    await deconnecter(page);

    await premiereConnexion(page, compte.identifiant, nouveauTemporaire, "seconde phrase secrete 2026");
    await expect(page.getByText("Compte de test")).toBeVisible();
  });

  test("(5) pas de réinitialisation de son propre compte : ni bouton, ni appel direct (403)", async ({ page }) => {
    await connecter(page, DEMO.administrateur);
    await page.goto("/utilisateurs");
    const moiMeme = ligne(page, DEMO.administrateur);
    await expect(moiMeme).toBeVisible();
    await expect(moiMeme.getByRole("button", { name: "Réinitialiser" })).toHaveCount(0);
    await expect(ligne(page, DEMO.analyste).getByRole("button", { name: "Réinitialiser" })).toHaveCount(1);

    const moi = (await (await page.request.get("/api/auth/moi")).json()) as { id: string };
    const jeton = (await page.context().cookies()).find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
    const reponse = await page.request.post(`/api/utilisateurs/${moi.id}/reinitialisation`, {
      headers: { "X-XSRF-TOKEN": jeton },
    });
    expect(reponse.status()).toBe(403);
  });
});
