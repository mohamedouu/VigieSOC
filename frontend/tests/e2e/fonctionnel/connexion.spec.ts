import { expect, test } from "@playwright/test";
import { codeFaux } from "../aide/totp";
import {
  codeFrais,
  connecter,
  creerCompte,
  deconnecter,
  DEMO,
  enroler,
  messageErreur,
  motDePasseDemo,
  remplirCode,
  saisirIdentifiants,
  secretDe,
} from "../aide/session";

test.describe("Connexion et double authentification", () => {
  test("(1) connexion complète d'un compte de démonstration, avec enrôlement MFA au premier accès", async ({ page }) => {
    await connecter(page, DEMO.analyste);
    await expect(page.getByRole("heading", { name: "Tableau de bord" })).toBeVisible();
    await expect(page.getByText("Youssef Benali")).toBeVisible();
    expect(secretDe(DEMO.analyste)).toBeTruthy();
  });

  test("(2) mauvais mot de passe et compte inexistant donnent le même message", async ({ page }) => {
    const message = "Identifiant ou mot de passe incorrect.";
    await saisirIdentifiants(page, DEMO.analyste, "mauvais-mot-de-passe-123");
    await expect(messageErreur(page)).toHaveText(message);
    await expect(page.getByLabel("Mot de passe", { exact: true })).toHaveValue("");

    await saisirIdentifiants(page, "compte.inexistant", motDePasseDemo());
    await expect(messageErreur(page)).toHaveText(message);
  });

  test("(3) mauvais code TOTP refusé, puis bon code accepté", async ({ page }) => {
    const secret = secretDe(DEMO.analyste);
    if (!secret) throw new Error("Le test (1) doit avoir enrôlé le compte.");
    await saisirIdentifiants(page, DEMO.analyste, motDePasseDemo());
    await expect(page.getByRole("heading", { name: "Code de vérification" })).toBeVisible();

    await remplirCode(page, codeFaux(secret));
    await page.getByRole("button", { name: "Vérifier" }).click();
    await expect(messageErreur(page)).toHaveText("Code invalide.");
    await expect(page).toHaveURL(/\/connexion$/);

    await remplirCode(page, await codeFrais(DEMO.analyste));
    await page.getByRole("button", { name: "Vérifier" }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole("heading", { name: "Tableau de bord" })).toBeVisible();
  });

  test("(4) mot de passe temporaire : écran de changement, puis enrôlement MFA", async ({ page }) => {
    await connecter(page, DEMO.administrateur);
    const compte = await creerCompte(page, "DECLARANT", "INTERNE");
    await deconnecter(page);

    await saisirIdentifiants(page, compte.identifiant, compte.motDePasseTemporaire);
    await expect(page.getByRole("heading", { name: "Choisir un mot de passe" })).toBeVisible();
    const nouveau = "une phrase bien a moi 2026";
    await page.getByLabel("Nouveau mot de passe").fill(nouveau);
    await page.getByLabel("Confirmer le mot de passe").fill(nouveau);
    await page.getByRole("button", { name: "Continuer" }).click();

    await enroler(page, compte.identifiant);
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByText("Compte de test")).toBeVisible();

    // l'ancien mot de passe temporaire ne sert plus
    await deconnecter(page);
    await saisirIdentifiants(page, compte.identifiant, compte.motDePasseTemporaire);
    await expect(messageErreur(page)).toHaveText("Identifiant ou mot de passe incorrect.");
  });

  test("(5) sans session, /incidents renvoie vers /connexion", async ({ page }) => {
    await page.goto("/incidents");
    await expect(page).toHaveURL(/\/connexion$/);
    await expect(page.getByRole("heading", { name: "Se connecter" })).toBeVisible();
  });

  test("(6) en-têtes de sécurité sur /connexion", async ({ page }) => {
    const reponse = await page.goto("/connexion");
    expect(reponse).not.toBeNull();
    const entetes = reponse!.headers();
    const csp = entetes["content-security-policy"] ?? "";
    const scriptSrc = csp.split(";").map((d) => d.trim()).find((d) => d.startsWith("script-src")) ?? "";
    expect(scriptSrc).toMatch(/'nonce-[A-Za-z0-9+/=]+'/);
    expect(scriptSrc).not.toContain("unsafe-inline");
    expect(csp).toContain("frame-ancestors 'none'");
    expect(entetes["x-content-type-options"]).toBe("nosniff");
    expect(entetes["referrer-policy"]).toBe("no-referrer");
    expect(entetes["x-powered-by"]).toBeUndefined();
  });

  test("(7) aucune requête vers un autre hôte pendant la connexion et l'enrôlement", async ({ page }) => {
    const hotesEtrangers = new Set<string>();
    page.on("request", (requete) => {
      const hote = new URL(requete.url()).hostname;
      if (hote !== "localhost" && hote !== "127.0.0.1") hotesEtrangers.add(hote);
    });

    await connecter(page, DEMO.administrateur);
    const compte = await creerCompte(page, "ANALYSTE", "CONFIDENTIEL");
    await deconnecter(page);
    await saisirIdentifiants(page, compte.identifiant, compte.motDePasseTemporaire);
    const nouveau = "une autre phrase bien a moi";
    await page.getByLabel("Nouveau mot de passe").fill(nouveau);
    await page.getByLabel("Confirmer le mot de passe").fill(nouveau);
    await page.getByRole("button", { name: "Continuer" }).click();
    await enroler(page, compte.identifiant);
    await expect(page).toHaveURL(/\/$/);

    expect([...hotesEtrangers]).toEqual([]);
  });
});
