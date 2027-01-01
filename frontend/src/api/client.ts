import type { ProblemDetail } from "./types";

export type Methode = "GET" | "POST" | "PATCH";

/** Erreur renvoyée par l'API, déjà traduite en message affichable (jamais de détail technique, ES-13). */
export class ErreurApi extends Error {
  readonly statut: number;
  readonly titre: string;
  readonly detail: string;
  readonly erreursParChamp: Record<string, string>;

  constructor(statut: number, titre: string, detail: string, erreursParChamp: Record<string, string> = {}) {
    super(detail);
    this.name = "ErreurApi";
    this.statut = statut;
    this.titre = titre;
    this.detail = detail;
    this.erreursParChamp = erreursParChamp;
  }
}

interface Options {
  /** Par défaut, un 401 renvoie à la connexion (session expirée). Les étapes de connexion le traitent elles-mêmes. */
  rediriger401?: boolean;
}

/**
 * Un seul point d'appel vers l'API, sur la même origine : le navigateur envoie seul le cookie de session, et le jeton
 * CSRF lu dans le cookie XSRF-TOKEN repart dans l'en-tête X-XSRF-TOKEN de chaque POST et PATCH (ES-08).
 */
export async function appelerApi<T = void>(
  methode: Methode,
  chemin: string,
  corps?: unknown,
  options: Options = {},
): Promise<T> {
  const entetes: Record<string, string> = { Accept: "application/json" };
  if (corps !== undefined) {
    entetes["Content-Type"] = "application/json";
  }
  if (methode !== "GET") {
    entetes["X-XSRF-TOKEN"] = lireCookie("XSRF-TOKEN");
  }

  let reponse: Response;
  try {
    reponse = await fetch(chemin, {
      method: methode,
      headers: entetes,
      credentials: "same-origin",
      cache: "no-store",
      body: corps === undefined ? undefined : JSON.stringify(corps),
    });
  } catch {
    throw new ErreurApi(0, "Service indisponible", "Le service est indisponible. Réessayez dans un instant.");
  }

  if (reponse.ok) {
    const texte = await reponse.text(); // 204, ou 201 sans corps
    return (texte ? JSON.parse(texte) : undefined) as T;
  }

  const erreur = await lireErreur(reponse);
  if (erreur.statut === 401 && options.rediriger401 !== false && typeof window !== "undefined") {
    // Rechargement complet voulu : plus aucun état de l'ancienne session ne reste dans le navigateur
    // eslint-disable-next-line @next/next/no-location-assign-relative-destination
    window.location.assign("/connexion?expiree=1");
  }
  throw erreur;
}

async function lireErreur(reponse: Response): Promise<ErreurApi> {
  const type = reponse.headers.get("Content-Type") ?? "";
  if (type.includes("json")) {
    try {
      const probleme = (await reponse.json()) as ProblemDetail;
      return new ErreurApi(
        reponse.status,
        probleme.title ?? "",
        probleme.detail ?? messageParDefaut(reponse.status),
        probleme.erreurs ?? {},
      );
    } catch {
      // corps illisible : message par défaut
    }
  }
  return new ErreurApi(reponse.status, "", messageParDefaut(reponse.status));
}

/** Réponses sans corps JSON (frontal, pare-feu applicatif) : un message neutre. */
function messageParDefaut(statut: number): string {
  switch (statut) {
    case 400:
      return "La requête contient une donnée absente ou invalide.";
    case 401:
      return "Connectez-vous pour continuer.";
    case 403:
      return "Requête refusée.";
    case 404:
      return "Cette page n'existe pas ou vous n'y avez pas accès.";
    case 409:
      return "Cette action est incompatible avec les données actuelles.";
    case 429:
      return "Trop de tentatives. Réessayez dans un instant.";
    default:
      return "Une erreur est survenue. Réessayez dans un instant.";
  }
}

function lireCookie(nom: string): string {
  if (typeof document === "undefined") {
    return "";
  }
  const prefixe = nom + "=";
  for (const morceau of document.cookie.split(";")) {
    const valeur = morceau.trim();
    if (valeur.startsWith(prefixe)) {
      return decodeURIComponent(valeur.substring(prefixe.length));
    }
  }
  return "";
}
