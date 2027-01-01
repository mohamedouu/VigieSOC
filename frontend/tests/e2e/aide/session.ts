import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { expect, type Page } from "@playwright/test";
import { codeTotp } from "./totp";

/** Comptes de démonstration (profil « demo » du backend). */
export const DEMO = {
  administrateur: "h.ouazzani",
  responsable: "k.alaoui",
  analyste: "y.benali",
  analysteSecret: "n.berrada",
  declarant: "f.elidrissi",
  autreDeclarant: "r.lahlou",
  auditeur: "l.chraibi",
} as const;

const FICHIER_SECRETS = join(__dirname, "..", "..", "..", "test-results", "secrets-mfa.json");

interface Memoire {
  [identifiant: string]: { secret: string; dernierPas?: number };
}

function lireMemoire(): Memoire {
  return existsSync(FICHIER_SECRETS) ? (JSON.parse(readFileSync(FICHIER_SECRETS, "utf8")) as Memoire) : {};
}

function ecrireMemoire(memoire: Memoire) {
  mkdirSync(dirname(FICHIER_SECRETS), { recursive: true });
  writeFileSync(FICHIER_SECRETS, JSON.stringify(memoire, null, 2));
}

export function secretDe(identifiant: string): string | undefined {
  return lireMemoire()[identifiant]?.secret;
}

export function memoriserSecret(identifiant: string, secret: string) {
  const memoire = lireMemoire();
  memoire[identifiant] = { secret };
  ecrireMemoire(memoire);
}

const PAS_MS = 30_000;

/**
 * Un code encore jamais présenté pour ce compte : le serveur refuse de réutiliser un pas de 30 secondes déjà accepté
 * (protection contre le rejeu), donc on attend le pas suivant si le précédent vient de servir.
 */
export async function codeFrais(identifiant: string): Promise<string> {
  const memoire = lireMemoire();
  const compte = memoire[identifiant];
  if (!compte) throw new Error(`Secret TOTP inconnu pour ${identifiant} : réinitialisez le compte ou la base.`);
  let pas = Math.floor(Date.now() / PAS_MS);
  if (compte.dernierPas !== undefined && pas <= compte.dernierPas) {
    await new Promise((r) => setTimeout(r, (compte.dernierPas! + 1) * PAS_MS - Date.now() + 200));
    pas = Math.floor(Date.now() / PAS_MS);
  }
  compte.dernierPas = pas;
  ecrireMemoire(memoire);
  return codeTotp(compte.secret, pas * PAS_MS);
}

/** Mot de passe commun des comptes de démonstration, lu dans le .env du projet (jamais écrit dans le code). */
export function motDePasseDemo(): string {
  const env = readFileSync(join(__dirname, "..", "..", "..", "..", ".env"), "utf8");
  const ligne = env.split(/\r?\n/).find((l) => l.startsWith("VIGIESOC_DEMO_MOT_DE_PASSE="));
  const valeur = ligne?.slice("VIGIESOC_DEMO_MOT_DE_PASSE=".length).trim();
  if (!valeur) throw new Error("VIGIESOC_DEMO_MOT_DE_PASSE est vide dans .env : lancez la pile avec le profil demo.");
  return valeur;
}

/** Le bandeau d'erreur de la page (sans l'annonceur de navigation de Next.js, lui aussi role="alert"). */
export function messageErreur(page: Page) {
  return page.locator("[role=alert]:not(#__next-route-announcer__)");
}

export async function remplirCode(page: Page, code: string) {
  await page.getByLabel("Chiffre 1").fill(code);
}

/** Première étape : identifiant et mot de passe. */
export async function saisirIdentifiants(page: Page, identifiant: string, motDePasse: string) {
  await page.goto("/connexion");
  await page.getByLabel("Identifiant").fill(identifiant);
  await page.getByLabel("Mot de passe", { exact: true }).fill(motDePasse);
  await page.getByRole("button", { name: "Se connecter" }).click();
}

/** Enrôle la double authentification sur l'écran E02 et mémorise le secret du compte. */
export async function enroler(page: Page, identifiant: string): Promise<string> {
  await expect(page).toHaveURL(/\/connexion\/mfa$/);
  const champCle = page.locator("[data-test=cle]");
  await expect(champCle).toHaveText(/^[A-Z2-7 ]{16,}$/); // la clé arrive après l'appel d'enrôlement
  const cle = (await champCle.textContent()) ?? "";
  const secret = cle.replace(/\s/g, "");
  expect(secret).toMatch(/^[A-Z2-7]{16,}$/);
  memoriserSecret(identifiant, secret);
  await remplirCode(page, await codeFrais(identifiant));
  await page.getByRole("button", { name: "Activer" }).click();
  return secret;
}

/**
 * Connexion complète : mot de passe, puis enrôlement (premier accès) ou vérification du code.
 * Le secret TOTP de chaque compte est gardé dans test-results/secrets-mfa.json entre deux exécutions.
 */
export async function connecter(page: Page, identifiant: string, motDePasse = motDePasseDemo()) {
  await saisirIdentifiants(page, identifiant, motDePasse);
  const code = page.getByRole("heading", { name: "Code de vérification" });
  await expect(code.or(page.getByRole("heading", { name: "Activer la double authentification" }))).toBeVisible();
  if (await code.isVisible()) {
    await remplirCode(page, await codeFrais(identifiant));
    await page.getByRole("button", { name: "Vérifier" }).click();
  } else {
    await enroler(page, identifiant);
  }
  await expect(page).toHaveURL(/\/$/);
}

export async function deconnecter(page: Page) {
  await page.getByRole("button", { name: "Se déconnecter" }).click();
  await expect(page).toHaveURL(/\/connexion$/);
}

/** Crée un compte neuf par l'API, avec la session de l'administrateur ouverte dans la page. */
export async function creerCompte(page: Page, role: string, habilitation: string | null) {
  const identifiant = `e2e-${Date.now().toString(36)}`;
  const jeton = (await page.context().cookies()).find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
  const reponse = await page.request.post("/api/utilisateurs", {
    headers: { "X-XSRF-TOKEN": jeton },
    data: { nomComplet: "Compte de test", identifiant, email: `${identifiant}@exemple.test`, role, habilitation },
  });
  expect(reponse.status(), await reponse.text()).toBe(201);
  const corps = (await reponse.json()) as { motDePasseTemporaire: string };
  return { identifiant, motDePasseTemporaire: corps.motDePasseTemporaire };
}
