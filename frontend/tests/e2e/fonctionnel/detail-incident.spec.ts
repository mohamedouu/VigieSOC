import { expect, test, type Page } from "@playwright/test";
import { affecterParApi, declarerParApi, qualifierParApi, SessionApi } from "../aide/api";
import { connecter, deconnecter, DEMO } from "../aide/session";

const NOMS = { analyste: "Youssef Benali" };
const INEXISTANT = "00000000-0000-0000-0000-000000000000";

function proprietes(page: Page) {
  return page.locator("aside").filter({ hasText: "Propriétés" });
}

function fenetre(page: Page) {
  return page.getByRole("dialog");
}

async function ouvrirIncident(page: Page, id: string) {
  await page.goto(`/incidents/${id}`);
  await expect(proprietes(page)).toBeVisible();
}

test.describe("Détail d'un incident et ses fenêtres", () => {
  test.slow(); // plusieurs connexions successives, chacune pouvant attendre un nouveau pas TOTP

  test("(1) parcours complet : déclaration, qualification, affectation, traitement, résolution, clôture", async ({
    page,
  }) => {
    // Déclarant
    await connecter(page, DEMO.declarant);
    await page.goto("/incidents/nouveau");
    await page.getByLabel("Titre").fill("Clé USB inconnue branchée sur mon poste");
    await page.getByLabel("Description").fill("Une clé USB trouvée dans le couloir a été branchée par erreur ce matin.");
    await page.getByLabel("1. Que s’est-il passé ?").selectOption("MALICIOUS_CODE");
    await page.getByLabel("Oui, mais avec une gêne").check();
    await page.getByLabel(/^Peut-être/).check();
    await page.getByRole("button", { name: "Envoyer la déclaration" }).click();
    await expect(page).toHaveURL(/\/incidents\/[0-9a-f-]{36}/);
    const id = new URL(page.url()).pathname.split("/").pop()!;
    await expect(proprietes(page)).toContainText("Nouveau");
    await expect(proprietes(page)).not.toContainText("Gravité"); // vue limitée (RG-05)
    await deconnecter(page);

    // Analyste : qualification (E07)
    await connecter(page, DEMO.analyste);
    await ouvrirIncident(page, id);
    await page.getByRole("button", { name: "Qualifier" }).click();
    await expect(fenetre(page)).toContainText("Proposition automatique");
    await expect(fenetre(page)).toContainText(/Règle G\d/);
    await fenetre(page).getByRole("button", { name: "Valider la qualification" }).click();
    await expect(page.getByText("Qualification enregistrée.")).toBeVisible();
    await expect(proprietes(page)).toContainText("Qualifié");
    await expect(page.getByRole("button", { name: "Qualifier" })).toHaveCount(0);
    await deconnecter(page);

    // Responsable : affectation (E09)
    await connecter(page, DEMO.responsable);
    await ouvrirIncident(page, id);
    await page.getByRole("button", { name: "Assigner" }).click();
    await expect(fenetre(page)).toContainText("Seuls les analystes assez habilités sont proposés.");
    await fenetre(page).getByLabel(new RegExp(NOMS.analyste)).check();
    await fenetre(page).getByRole("button", { name: "Assigner", exact: true }).click();
    await expect(page.getByText("Incident assigné.")).toBeVisible();
    await expect(proprietes(page)).toContainText("Assigné");
    await expect(proprietes(page)).toContainText(NOMS.analyste);
    await deconnecter(page);

    // Analyste : démarrage, commentaire, résolution
    await connecter(page, DEMO.analyste);
    await ouvrirIncident(page, id);
    await page.getByRole("button", { name: "Démarrer" }).click();
    await expect(page.getByText("Traitement démarré.")).toBeVisible();
    await expect(proprietes(page)).toContainText("En cours");
    await page.getByLabel("Commentaire").fill("Clé analysée sur un poste isolé : un exécutable malveillant est présent.");
    await page.getByRole("button", { name: "Commenter" }).click();
    await expect(page.getByText("Commentaire ajouté.")).toBeVisible();
    await expect(page.getByText("Clé analysée sur un poste isolé")).toBeVisible();
    await page.getByRole("button", { name: "Marquer comme résolu" }).click();
    await fenetre(page).getByLabel(/^Compte rendu/).fill("Poste réinstallé, clé détruite, sensibilisation faite.");
    await fenetre(page).getByRole("button", { name: "Marquer comme résolu" }).click();
    await expect(page.getByText("Incident marqué comme résolu.")).toBeVisible();
    await expect(proprietes(page)).toContainText("Résolu");
    await expect(page.getByRole("button", { name: "Clôturer" })).toHaveCount(0); // pas de clôture par l'analyste
    await deconnecter(page);

    // Responsable (ni déclarant, ni résolveur, RG-07) : clôture avec confirmation
    await connecter(page, DEMO.responsable);
    await ouvrirIncident(page, id);
    await page.getByRole("button", { name: "Clôturer" }).click();
    await expect(fenetre(page)).toContainText("Cette action est définitive");
    await fenetre(page).getByRole("button", { name: "Confirmer la clôture" }).click();
    await expect(page.getByText("Incident clôturé.")).toBeVisible();
    await expect(proprietes(page)).toContainText("Clôturé");
    await expect(page.getByText(/a clôturé l.incident/)).toBeVisible();
  });

  test("(2) demande de modification du déclarant : acceptée, puis refusée avec un motif visible", async ({
    page,
    baseURL,
  }) => {
    const declarant = await SessionApi.ouvrir(DEMO.declarant, baseURL!);
    const analyste = await SessionApi.ouvrir(DEMO.analyste, baseURL!);
    const responsable = await SessionApi.ouvrir(DEMO.responsable, baseURL!);
    const id = await declarerParApi(declarant, "Message suspect à corriger");
    await qualifierParApi(analyste, id);
    await affecterParApi(responsable, id, NOMS.analyste);
    await responsable.fermer();
    await analyste.fermer();

    // Déclarant : formulaire E08
    await connecter(page, DEMO.declarant);
    await ouvrirIncident(page, id);
    await page.getByRole("button", { name: "Demander une modification" }).click();
    await expect(fenetre(page).getByLabel("Information à corriger")).toHaveValue("DESCRIPTION");
    await fenetre(page).getByLabel(/^Nouvelle valeur/).fill("Le message demandait mes identifiants ET mon numéro de badge.");
    await fenetre(page).getByLabel(/^Justification/).fill("J'avais oublié le numéro de badge.");
    await fenetre(page).getByRole("button", { name: "Envoyer la demande" }).click();
    await expect(page.getByText("Demande envoyée.")).toBeVisible();
    await expect(page.getByText("Votre demande de modification est en attente.")).toBeVisible();
    await expect(page.getByRole("button", { name: "Demander une modification" })).toHaveCount(0);
    await deconnecter(page);

    // Analyste assigné : décision E08, acceptation
    await connecter(page, DEMO.analyste);
    await ouvrirIncident(page, id);
    await expect(page.getByText("Une demande de modification est en attente.")).toBeVisible();
    await page.getByRole("button", { name: "Traiter la demande" }).first().click();
    await expect(fenetre(page)).toContainText("Valeur actuelle");
    await expect(fenetre(page)).toContainText("Valeur demandée");
    await fenetre(page).getByRole("button", { name: "Accepter" }).click();
    await expect(page.getByText("Modification acceptée.")).toBeVisible();
    await expect(page.getByText("Le message demandait mes identifiants ET mon numéro de badge.", { exact: true })).toBeVisible();
    await expect(page.getByText("a accepté la modification de la description")).toBeVisible();
    await expect(page.getByText("Ancienne valeur :")).toBeVisible(); // RG-14

    // Deuxième demande (par l'API), refusée : le motif est obligatoire
    await declarant.post(`/api/incidents/${id}/demandes`, {
      champ: "TITRE",
      nouvelleValeur: "Message frauduleux reçu",
      justification: "Le mot « suspect » est trop faible.",
    });
    await declarant.fermer();
    await page.reload();
    await page.getByRole("button", { name: "Traiter la demande" }).first().click();
    await fenetre(page).getByRole("button", { name: "Refuser" }).click();
    await expect(fenetre(page).getByText("Le motif est obligatoire pour refuser.")).toBeVisible();
    await fenetre(page).getByLabel("Motif").fill("Le titre actuel décrit bien les faits.");
    await fenetre(page).getByRole("button", { name: "Refuser" }).click();
    await expect(page.getByText("Modification refusée.")).toBeVisible();
    await deconnecter(page);

    // Déclarant : le refus et son motif sont visibles
    await connecter(page, DEMO.declarant);
    await ouvrirIncident(page, id);
    const refusee = page.locator("[data-test=demande][data-statut=REFUSEE]");
    await expect(refusee).toHaveCount(1);
    await expect(refusee).toContainText("Motif du refus : Le titre actuel décrit bien les faits.");
    await expect(page.locator("[data-test=demande][data-statut=ACCEPTEE]")).toHaveCount(1);
  });

  test("(3) l'incident d'un autre déclarant et un identifiant inexistant donnent la même page indisponible", async ({
    page,
    baseURL,
  }) => {
    const analyste = await SessionApi.ouvrir(DEMO.analyste, baseURL!);
    const autres = await analyste.get<{ contenu: { id: string }[] }>("/api/incidents?declareParMoi=1");
    await analyste.fermer();
    expect(autres.contenu.length).toBeGreaterThan(0);

    await connecter(page, DEMO.declarant);
    for (const chemin of [`/incidents/${autres.contenu[0].id}`, `/incidents/${INEXISTANT}`, "/incidents/inconnu"]) {
      await page.goto(chemin);
      await expect(page.getByRole("heading", { name: "Page indisponible" })).toBeVisible();
      await expect(page.getByText("Cette page n’existe pas ou vous n’y avez pas accès.")).toBeVisible();
      await expect(page.getByText(/Introuvable|Interdit|403|404/)).toHaveCount(0);
    }
  });

  test("(4) une demande en attente désactive « Clôturer » et en donne la raison (RG-18)", async ({ page, baseURL }) => {
    const declarant = await SessionApi.ouvrir(DEMO.declarant, baseURL!);
    const analyste = await SessionApi.ouvrir(DEMO.analyste, baseURL!);
    const responsable = await SessionApi.ouvrir(DEMO.responsable, baseURL!);
    const id = await declarerParApi(declarant, "Incident résolu avec une demande en attente");
    await qualifierParApi(analyste, id);
    await affecterParApi(responsable, id, NOMS.analyste);
    await analyste.post(`/api/incidents/${id}/demarrage`);
    await analyste.post(`/api/incidents/${id}/resolution`, { compteRendu: "Faux positif confirmé, poste sain." });
    await declarant.post(`/api/incidents/${id}/demandes`, {
      champ: "ELEMENTS_TECHNIQUES",
      nouvelleValeur: "expediteur@exemple.test, reçu à 08 h 12",
      justification: "Heure de réception retrouvée.",
    });
    await Promise.all([declarant.fermer(), analyste.fermer(), responsable.fermer()]);

    await connecter(page, DEMO.responsable);
    await ouvrirIncident(page, id);
    await expect(proprietes(page)).toContainText("Résolu");
    const cloturer = page.getByRole("button", { name: "Clôturer" });
    await expect(cloturer).toBeVisible();
    await expect(cloturer).toBeDisabled();
    await expect(page.getByText("Une demande de modification est en attente")).toBeVisible();
  });

  test("(5) l'auditeur qui ouvre un incident par son adresse voit la page indisponible", async ({ page, baseURL }) => {
    const responsable = await SessionApi.ouvrir(DEMO.responsable, baseURL!);
    const liste = await responsable.get<{ contenu: { id: string }[] }>("/api/incidents?taille=1");
    await responsable.fermer();

    await connecter(page, DEMO.auditeur);
    await page.goto(`/incidents/${liste.contenu[0].id}`);
    await expect(page.getByRole("heading", { name: "Page indisponible" })).toBeVisible();
    await expect(page.getByRole("navigation", { name: "Menu principal" })).not.toContainText("Incidents");
  });
});
