import { expect, request, type APIRequestContext, type APIResponse } from "@playwright/test";
import { codeFrais, memoriserSecret, motDePasseDemo } from "./session";

/**
 * Une session ouverte directement sur l'API (mot de passe puis double authentification), pour préparer les données
 * d'un test sans passer par l'interface. Le jeton CSRF est relu dans le cookie à chaque envoi.
 */
export class SessionApi {
  private constructor(
    private readonly contexte: APIRequestContext,
    readonly identifiant: string,
  ) {}

  static async ouvrir(identifiant: string, baseURL: string): Promise<SessionApi> {
    const contexte = await request.newContext({ baseURL, ignoreHTTPSErrors: true });
    const session = new SessionApi(contexte, identifiant);
    await contexte.get("/api/auth/moi"); // pose le cookie CSRF
    const premiere = await session.post<{ etape: string }>("/api/auth/connexion", {
      identifiant,
      motDePasse: motDePasseDemo(),
    });
    if (premiere.etape === "ENROLER_MFA") {
      const { secret } = await session.post<{ secret: string }>("/api/auth/mfa/enrolement");
      memoriserSecret(identifiant, secret);
      await session.post("/api/auth/mfa/activation", { code: await codeFrais(identifiant) });
    } else if (premiere.etape === "CODE_MFA") {
      await session.post("/api/auth/mfa/verification", { code: await codeFrais(identifiant) });
    } else {
      throw new Error(`Étape de connexion inattendue pour ${identifiant} : ${premiere.etape}`);
    }
    return session;
  }

  private async jeton(): Promise<string> {
    const cookies = await this.contexte.storageState();
    return cookies.cookies.find((c) => c.name === "XSRF-TOKEN")?.value ?? "";
  }

  async get<T>(chemin: string): Promise<T> {
    const reponse = await this.contexte.get(chemin);
    expect(reponse.ok(), `${chemin} : ${reponse.status()} ${await reponse.text()}`).toBeTruthy();
    return (await reponse.json()) as T;
  }

  /** La réponse telle quelle, sans vérification du statut (pour observer un refus). */
  async brute(methode: "GET" | "POST" | "PATCH", chemin: string, donnees?: unknown): Promise<APIResponse> {
    if (methode === "GET") return this.contexte.get(chemin);
    return this.contexte.fetch(chemin, {
      method: methode,
      headers: { "X-XSRF-TOKEN": await this.jeton() },
      data: donnees ?? {},
    });
  }

  async post<T = void>(chemin: string, donnees?: unknown): Promise<T> {
    return this.envoyer<T>("POST", chemin, donnees);
  }

  async patch<T = void>(chemin: string, donnees?: unknown): Promise<T> {
    return this.envoyer<T>("PATCH", chemin, donnees);
  }

  private async envoyer<T>(methode: "POST" | "PATCH", chemin: string, donnees?: unknown): Promise<T> {
    const reponse = await this.brute(methode, chemin, donnees);
    expect(reponse.ok(), `${methode} ${chemin} : ${reponse.status()} ${await reponse.text()}`).toBeTruthy();
    const texte = await reponse.text(); // 204, ou 201 sans corps
    return (texte ? JSON.parse(texte) : undefined) as T;
  }

  async fermer() {
    await this.post("/api/auth/deconnexion").catch(() => undefined);
    await this.contexte.dispose();
  }
}

export const DECLARATION_TEST = {
  titre: "Message suspect reçu sur la messagerie",
  description: "Un message demandant mes identifiants est arrivé ce matin. Je n'ai pas cliqué.",
  elementsTechniques: "expediteur@exemple.test",
  natureDeclaree: "FRAUD",
  fichiersChiffres: false,
  impactFonctionnel: "FAIBLE",
  impactInformation: "SUSPECTE",
};

/** Déclare un incident de test et renvoie son identifiant. */
export async function declarerParApi(declarant: SessionApi, titre = DECLARATION_TEST.titre): Promise<string> {
  const { id } = await declarerEtLire(declarant, titre);
  return id;
}

async function declarerEtLire(declarant: SessionApi, titre: string) {
  return declarant.post<{ id: string; reference: string }>("/api/incidents", { ...DECLARATION_TEST, titre });
}

/** Valide la proposition automatique telle quelle (RG-15 : validation sans correction). */
export async function qualifierParApi(analyste: SessionApi, id: string) {
  const p = await analyste.get<{
    categorie: string;
    gravite: string;
    classification: string;
    technique?: { identifiant: string };
  }>(`/api/incidents/${id}/proposition`);
  await analyste.post(`/api/incidents/${id}/qualification`, {
    categorie: p.categorie,
    gravite: p.gravite,
    classification: p.classification,
    techniques: p.technique ? [p.technique.identifiant] : [],
    justification: null,
  });
}

/** Assigne l'incident à l'analyste dont le nom complet est donné (parmi les analystes habilités, RG-17). */
export async function affecterParApi(responsable: SessionApi, id: string, nomComplet: string) {
  const possibles = await responsable.get<{ id: string; nomComplet: string }[]>(`/api/incidents/${id}/analystes-possibles`);
  const analyste = possibles.find((a) => a.nomComplet === nomComplet);
  expect(analyste, `${nomComplet} n'est pas proposé : ${possibles.map((a) => a.nomComplet).join(", ")}`).toBeTruthy();
  await responsable.post(`/api/incidents/${id}/affectation`, { analysteId: analyste!.id });
}
