import { expect, test, type Page } from "@playwright/test";
import { connecter, deconnecter, DEMO } from "../aide/session";

function entreesDuMenu(page: Page) {
  return page.getByRole("navigation", { name: "Menu principal" }).getByRole("link");
}

function lignes(page: Page) {
  return page.getByRole("table").locator("tbody tr");
}

test.describe("Coquille, tableau de bord, liste et déclaration", () => {
  test("(1) le menu dépend du rôle : déclarant, puis auditeur", async ({ page }) => {
    await connecter(page, DEMO.declarant);
    await expect(entreesDuMenu(page)).toHaveText(["Tableau de bord", "Mes incidents"]);
    await deconnecter(page);

    await connecter(page, DEMO.auditeur);
    await expect(entreesDuMenu(page)).toHaveText(["Tableau de bord", "Journal d’audit"]);
  });

  test("(2) le responsable Secret voit tous les incidents (15 de démonstration au moins), un analyste Confidentiel moins", async ({
    page,
  }) => {
    // Les tests déclarent des incidents à chaque passage : le total dépasse les 15 de la démonstration
    await connecter(page, DEMO.responsable);
    await page.goto("/incidents");
    const titre = page.getByRole("heading", { name: /^Incidents/ });
    await expect(titre).toContainText(/\d+/);
    const total = Number(/(\d+)/.exec((await titre.textContent()) ?? "")?.[1]);
    expect(total).toBeGreaterThanOrEqual(15);
    await expect(lignes(page)).toHaveCount(Math.min(total, 15)); // 15 par page
    await deconnecter(page);

    await connecter(page, DEMO.analyste);
    await page.goto("/incidents");
    await expect(lignes(page).first()).toBeVisible();
    const titreAnalyste = page.getByRole("heading", { name: /^Incidents/ });
    const totalAnalyste = Number(/(\d+)/.exec((await titreAnalyste.textContent()) ?? "")?.[1]);
    expect(totalAnalyste).toBeGreaterThan(0);
    expect(totalAnalyste).toBeLessThan(total); // les incidents Secret lui sont cachés (RG-04)
  });

  test("(3) un filtre par statut se retrouve dans l'adresse et survit au rechargement", async ({ page }) => {
    await connecter(page, DEMO.responsable);
    await page.goto("/incidents");
    await expect(lignes(page)).toHaveCount(15);

    await page.getByLabel("Statut").selectOption("RESOLU");
    await expect(page).toHaveURL(/statut=RESOLU/);
    await expect(lignes(page).first()).toBeVisible();
    const avant = await lignes(page).count();
    expect(avant).toBeLessThan(15);
    for (const ligne of await lignes(page).all()) {
      await expect(ligne).toContainText("Résolu");
    }

    await page.reload();
    await expect(page.getByLabel("Statut")).toHaveValue("RESOLU");
    await expect(lignes(page)).toHaveCount(avant);
  });

  test("(4) une déclaration valide mène à la fiche du nouvel incident", async ({ page }) => {
    await connecter(page, DEMO.declarant);
    await page.goto("/incidents/nouveau");
    const titre = `Courriel suspect reçu ce matin (${Date.now().toString(36)})`;
    await page.getByLabel("Titre").fill(titre);
    await page.getByLabel("Description").fill("Un courriel demandait de saisir mon mot de passe sur un site inconnu.");
    await page.getByLabel("Éléments techniques").fill("paie-portail.example");
    await page.getByLabel("1. Que s’est-il passé ?").selectOption("FRAUD");
    await page.getByRole("radio", { name: "Oui, mais avec une gêne" }).check();
    await page.getByRole("radio", { name: /^Peut-être/ }).check();
    await page.getByRole("button", { name: "Envoyer la déclaration" }).click();

    await expect(page).toHaveURL(/\/incidents\/[0-9a-f-]{36}/);
    await expect(page.getByRole("heading", { name: titre })).toBeVisible();
    await expect(page.getByText("Déclaration envoyée.")).toBeVisible();
    await expect(page.getByText("Nouveau")).toBeVisible();
  });

  test("(5) une déclaration vide : erreurs sous les champs, aucune requête réussie", async ({ page }) => {
    const reussies: number[] = [];
    page.on("response", (r) => {
      if (r.request().method() === "POST" && r.url().endsWith("/api/incidents") && r.ok()) reussies.push(r.status());
    });
    await connecter(page, DEMO.declarant);
    await page.goto("/incidents/nouveau");
    await page.getByRole("button", { name: "Envoyer la déclaration" }).click();

    const titre = page.getByLabel("Titre");
    await expect(titre).toHaveAttribute("aria-invalid", "true");
    await expect(page.getByLabel("Description")).toHaveAttribute("aria-invalid", "true");
    await expect(page.getByLabel("1. Que s’est-il passé ?")).toHaveAttribute("aria-invalid", "true");
    const erreurs = page.locator("small[id^=erreur-]");
    expect(await erreurs.count()).toBeGreaterThanOrEqual(5);
    await expect(page).toHaveURL(/\/incidents\/nouveau$/);
    expect(reussies).toEqual([]);
  });

  test("(6) le déclarant ne voit que ses 3 incidents et jamais la gravité (RG-05)", async ({ page }) => {
    await connecter(page, DEMO.declarant);
    await page.goto("/incidents");
    await expect(page.getByRole("heading", { name: /^Mes incidents/ })).toBeVisible();
    await expect(lignes(page).first()).toBeVisible();
    // 3 incidents de démonstration, plus ceux déclarés par les tests (4) des passages précédents
    const nombre = await lignes(page).count();
    expect(nombre).toBeGreaterThanOrEqual(3);
    await expect(page.getByRole("columnheader", { name: "Gravité" })).toHaveCount(0);
    await expect(page.getByRole("columnheader", { name: "Classification" })).toHaveCount(0);
    await expect(page.getByLabel("Gravité")).toHaveCount(0);
    await expect(page.getByText(/Critique|Élevée|Moyenne|Faible/)).toHaveCount(0);
    for (const ligne of await lignes(page).all()) {
      await expect(ligne).not.toContainText(/SECRET|CONFIDENTIEL/);
    }
  });
});
