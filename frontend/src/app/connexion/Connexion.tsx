"use client";

import { useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { appelerApi, ErreurApi } from "@/api/client";
import type { EtapeDto, MoiDto } from "@/api/types";
import { Bandeau } from "@/composants/Bandeau";
import { Bouton } from "@/composants/Bouton";
import { Champ } from "@/composants/Champ";
import { CodeOtp } from "@/composants/CodeOtp";
import { PageCentree } from "@/composants/PageCentree";

type Ecran = "identifiants" | "mot-de-passe" | "code";

/** Un seul message, quel que soit le cas (ES-03). */
const MESSAGE_CONNEXION = "Identifiant ou mot de passe incorrect.";

/** Connexion en deux étapes (E01, E01b), changement du mot de passe temporaire et page « session expirée » (E12). */
export function Connexion() {
  const routeur = useRouter();
  const expiree = useSearchParams().get("expiree") === "1";
  const [ecran, setEcran] = useState<Ecran>("identifiants");
  const [erreur, setErreur] = useState("");
  const [enCours, setEnCours] = useState(false);
  const [code, setCode] = useState("");

  // Reçoit le jeton CSRF ; une personne déjà connectée est renvoyée à l'application.
  useEffect(() => {
    appelerApi<MoiDto>("GET", "/api/auth/moi", undefined, { rediriger401: false })
      .then(() => routeur.replace("/"))
      .catch(() => undefined);
  }, [routeur]);

  function suivre(etape: EtapeDto) {
    setErreur("");
    setCode("");
    switch (etape.etape) {
      case "CHANGER_MOT_DE_PASSE":
        setEcran("mot-de-passe");
        break;
      case "ENROLER_MFA":
        routeur.push("/connexion/mfa");
        break;
      case "CODE_MFA":
        setEcran("code");
        break;
    }
  }

  async function envoyer<T>(appel: () => Promise<T>, puis: (r: T) => void, message?: string) {
    setEnCours(true);
    setErreur("");
    try {
      puis(await appel());
    } catch (e) {
      // Le message générique ne couvre que le refus d'authentification (401) : un 429 du frontal garde son message
      const generique = e instanceof ErreurApi && e.statut === 401 ? message : undefined;
      setErreur(generique ?? (e instanceof ErreurApi ? e.detail : "Une erreur est survenue. Réessayez."));
    } finally {
      setEnCours(false);
    }
  }

  function connexion(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const formulaire = e.currentTarget;
    const donnees = new FormData(formulaire);
    const corps = { identifiant: String(donnees.get("identifiant")), motDePasse: String(donnees.get("motDePasse")) };
    // Le mot de passe ne reste ni dans le champ ni dans l'état ; l'identifiant reste pour une nouvelle tentative
    (formulaire.elements.namedItem("motDePasse") as HTMLInputElement).value = "";
    void envoyer(() => appelerApi<EtapeDto>("POST", "/api/auth/connexion", corps, { rediriger401: false }), suivre,
      MESSAGE_CONNEXION);
  }

  function changerMotDePasse(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const donnees = new FormData(e.currentTarget);
    const nouveau = String(donnees.get("nouveau"));
    if (nouveau !== String(donnees.get("confirmation"))) {
      setErreur("Les deux mots de passe ne sont pas identiques.");
      return;
    }
    e.currentTarget.reset();
    void envoyer(
      () => appelerApi<EtapeDto>("POST", "/api/auth/mot-de-passe", { nouveauMotDePasse: nouveau }, { rediriger401: false }),
      suivre,
    );
  }

  function verifierCode(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    void envoyer(
      () => appelerApi("POST", "/api/auth/mfa/verification", { code }, { rediriger401: false }),
      () => routeur.push("/"),
    );
    setCode("");
  }

  async function revenir() {
    await appelerApi("POST", "/api/auth/deconnexion", undefined, { rediriger401: false }).catch(() => undefined);
    setErreur("");
    setCode("");
    setEcran("identifiants");
  }

  if (expiree) {
    return (
      <PageCentree>
        <h1>Session expirée</h1>
        <p className="sec">Vous avez été déconnecté après une période d’inactivité.</p>
        <Bouton href="/connexion" variante="primaire" plein>
          Se reconnecter
        </Bouton>
      </PageCentree>
    );
  }

  if (ecran === "code") {
    return (
      <PageCentree>
        <h1>Code de vérification</h1>
        <p className="sec">Ouvrez votre application d’authentification et saisissez le code à 6 chiffres.</p>
        {erreur && <Bandeau type="erreur"><b>{erreur}</b></Bandeau>}
        <form onSubmit={verifierCode}>
          <CodeOtp valeur={code} onChange={setCode} autoFocus />
          <Bouton type="submit" variante="primaire" plein disabled={enCours || code.length !== 6}>
            Vérifier
          </Bouton>
        </form>
        <Bouton variante="fantome" plein onClick={revenir}>
          Revenir à la connexion
        </Bouton>
      </PageCentree>
    );
  }

  if (ecran === "mot-de-passe") {
    return (
      <PageCentree>
        <h1>Choisir un mot de passe</h1>
        <p className="sec">Votre mot de passe est temporaire : choisissez-en un nouveau pour continuer.</p>
        {erreur && <Bandeau type="erreur"><b>{erreur}</b></Bandeau>}
        <form onSubmit={changerMotDePasse}>
          <Champ libelle="Nouveau mot de passe" name="nouveau" type="password" autoComplete="new-password"
            aide="12 caractères au minimum." required autoFocus />
          <Champ libelle="Confirmer le mot de passe" name="confirmation" type="password" autoComplete="new-password"
            required />
          <Bouton type="submit" variante="primaire" plein disabled={enCours}>
            Continuer
          </Bouton>
        </form>
      </PageCentree>
    );
  }

  return (
    <PageCentree>
      <h1>Se connecter</h1>
      {erreur && <Bandeau type="erreur"><b>{erreur}</b></Bandeau>}
      <form onSubmit={connexion}>
        <Champ libelle="Identifiant" name="identifiant" type="text" mono autoComplete="username" autoCapitalize="none"
          spellCheck={false} required autoFocus />
        <Champ libelle="Mot de passe" name="motDePasse" type="password" autoComplete="current-password" required />
        <Bouton type="submit" variante="primaire" plein disabled={enCours}>
          Se connecter
        </Bouton>
      </form>
    </PageCentree>
  );
}
