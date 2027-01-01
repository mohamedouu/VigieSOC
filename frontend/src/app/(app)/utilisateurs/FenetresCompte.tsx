"use client";

import { useState } from "react";
import { Copy } from "@phosphor-icons/react";
import { appelerApi, ErreurApi } from "@/api/client";
import { CLASSIFICATIONS, entrees, roleAvecHabilitation, ROLES } from "@/api/libelles";
import type {
  CodeRole,
  CompteCreeDto,
  CompteReinitialiseDto,
  ModificationCompteRequete,
  NiveauClassification,
  UtilisateurDto,
} from "@/api/types";
import { Bandeau } from "@/composants/Bandeau";
import { Bouton } from "@/composants/Bouton";
import { Champ } from "@/composants/Champ";
import { Erreur } from "@/composants/Etats";
import { Fenetre } from "@/composants/Fenetre";
import styles from "./Utilisateurs.module.css";

interface Commun {
  ouverte: boolean;
  onFermer: () => void;
  onFait: () => void;
}

/**
 * Mot de passe temporaire, montré une seule fois : il vit dans l'état de la fenêtre et disparaît du DOM avec elle.
 * Le bouton « Copier » passe par le presse-papiers du navigateur, jamais par le serveur.
 */
function MotDePasseTemporaire({ identifiant, motDePasse }: { identifiant: string; motDePasse: string }) {
  const [copie, setCopie] = useState(false);
  return (
    <>
      <Bandeau type="avertissement">
        <b>Ce mot de passe temporaire n’est montré qu’une seule fois.</b> Transmettez-le à la personne par un canal sûr ;
        elle devra le changer et activer la double authentification à sa première connexion.
      </Bandeau>
      <dl className={styles.remise}>
        <dt>Identifiant</dt>
        <dd>
          <code>{identifiant}</code>
        </dd>
        <dt>Mot de passe temporaire</dt>
        <dd className={styles.motDePasse}>
          <code data-test="mot-de-passe">{motDePasse}</code>
          <Bouton
            petit
            onClick={() =>
              navigator.clipboard
                .writeText(motDePasse)
                .then(() => setCopie(true))
                .catch(() => setCopie(false))
            }
          >
            <Copy size={14} aria-hidden="true" />
            {copie ? "Copié" : "Copier"}
          </Bouton>
        </dd>
      </dl>
    </>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// Création

export function FenetreCreation({ ouverte, onFermer, onFait }: Commun) {
  const [role, setRole] = useState<CodeRole>("DECLARANT");
  const [erreur, setErreur] = useState<unknown>(null);
  const [enCours, setEnCours] = useState(false);
  const [cree, setCree] = useState<CompteCreeDto | null>(null);
  const erreurs = erreur instanceof ErreurApi ? erreur.erreursParChamp : {};

  function fermer() {
    // Le mot de passe temporaire ne survit pas à la fermeture
    setCree(null);
    setErreur(null);
    setRole("DECLARANT");
    if (cree) onFait();
    else onFermer();
  }

  async function creer(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const d = new FormData(e.currentTarget);
    setEnCours(true);
    setErreur(null);
    try {
      const resultat = await appelerApi<CompteCreeDto>("POST", "/api/utilisateurs", {
        nomComplet: String(d.get("nomComplet") ?? "").trim(),
        identifiant: String(d.get("identifiant") ?? "").trim(),
        email: String(d.get("email") ?? "").trim(),
        role,
        habilitation: roleAvecHabilitation(role) ? (String(d.get("habilitation")) as NiveauClassification) : null,
      });
      setCree(resultat);
    } catch (err) {
      setErreur(err);
    } finally {
      setEnCours(false);
    }
  }

  return (
    <Fenetre
      titre={cree ? "Compte créé" : "Créer un compte"}
      ouverte={ouverte}
      onFermer={fermer}
      actions={
        cree ? (
          <Bouton variante="primaire" onClick={fermer}>
            Fermer
          </Bouton>
        ) : (
          <>
            <Bouton variante="fantome" onClick={fermer}>
              Annuler
            </Bouton>
            <Bouton type="submit" form="formulaire-creation" variante="primaire" disabled={enCours}>
              Créer le compte
            </Bouton>
          </>
        )
      }
    >
      {cree ? (
        <MotDePasseTemporaire identifiant={cree.utilisateur.identifiant} motDePasse={cree.motDePasseTemporaire} />
      ) : (
        <form id="formulaire-creation" className={styles.formulaire} onSubmit={creer} noValidate>
          {erreur !== null && !Object.keys(erreurs).length && <Erreur erreur={erreur} />}
          <div className={styles.deuxColonnes}>
            <Champ libelle="Nom complet" name="nomComplet" maxLength={100} autoComplete="off" erreur={erreurs.nomComplet} />
            <Champ
              libelle="Identifiant"
              name="identifiant"
              maxLength={50}
              mono
              autoComplete="off"
              aide="3 à 50 caractères : minuscules, chiffres, point, tiret."
              erreur={erreurs.identifiant}
            />
          </div>
          <Champ libelle="Adresse e-mail" name="email" type="email" maxLength={254} autoComplete="off" erreur={erreurs.email} />
          <div className={styles.deuxColonnes}>
            <label className={styles.champ}>
              <span>Rôle</span>
              <select name="role" value={role} onChange={(e) => setRole(e.target.value as CodeRole)}>
                {entrees(ROLES).map(([v, l]) => (
                  <option key={v} value={v}>
                    {l}
                  </option>
                ))}
              </select>
            </label>
            {roleAvecHabilitation(role) && (
              <label className={styles.champ}>
                <span>Habilitation</span>
                <select name="habilitation" defaultValue="INTERNE">
                  {entrees(CLASSIFICATIONS).map(([v, l]) => (
                    <option key={v} value={v}>
                      {l}
                    </option>
                  ))}
                </select>
                {erreurs.habilitation && <small className={styles.erreur}>{erreurs.habilitation}</small>}
              </label>
            )}
          </div>
          <p className="sec">La double authentification sera demandée à la première connexion.</p>
        </form>
      )}
    </Fenetre>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// Modification des droits

interface PropsCompte extends Commun {
  compte: UtilisateurDto;
}

export function FenetreModification({ compte, ouverte, onFermer, onFait }: PropsCompte) {
  const [role, setRole] = useState<CodeRole>(compte.role);
  const [habilitation, setHabilitation] = useState<NiveauClassification>(compte.habilitation ?? "INTERNE");
  const [actif, setActif] = useState(compte.etat !== "DESACTIVE");
  const [erreur, setErreur] = useState<unknown>(null);
  const [enCours, setEnCours] = useState(false);

  // Seuls les champs qui changent sont envoyés
  const changements: ModificationCompteRequete = {};
  if (role !== compte.role) changements.role = role;
  if (roleAvecHabilitation(role) && habilitation !== compte.habilitation) changements.habilitation = habilitation;
  if (actif !== (compte.etat !== "DESACTIVE")) changements.actif = actif;
  const rienAChanger = Object.keys(changements).length === 0;

  async function enregistrer(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setEnCours(true);
    setErreur(null);
    try {
      await appelerApi("PATCH", `/api/utilisateurs/${encodeURIComponent(compte.id)}`, changements);
      onFait();
    } catch (err) {
      setErreur(err);
    } finally {
      setEnCours(false);
    }
  }

  return (
    <Fenetre
      titre={`Modifier le compte de ${compte.nomComplet}`}
      ouverte={ouverte}
      onFermer={onFermer}
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton type="submit" form="formulaire-modification" variante="primaire" disabled={enCours || rienAChanger}>
            Enregistrer
          </Bouton>
        </>
      }
    >
      <form id="formulaire-modification" className={styles.formulaire} onSubmit={enregistrer} noValidate>
        {erreur !== null && <Erreur erreur={erreur} />}
        <div className={styles.deuxColonnes}>
          <label className={styles.champ}>
            <span>Rôle</span>
            <select value={role} onChange={(e) => setRole(e.target.value as CodeRole)}>
              {entrees(ROLES).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
          </label>
          {roleAvecHabilitation(role) && (
            <label className={styles.champ}>
              <span>Habilitation</span>
              <select value={habilitation} onChange={(e) => setHabilitation(e.target.value as NiveauClassification)}>
                {entrees(CLASSIFICATIONS).map(([v, l]) => (
                  <option key={v} value={v}>
                    {l}
                  </option>
                ))}
              </select>
            </label>
          )}
        </div>
        <label className={styles.caseACocher}>
          <input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />
          Compte actif
        </label>
        {compte.etat === "VERROUILLE" && <p className="sec">Ce compte est verrouillé après des échecs de connexion ; une réinitialisation le déverrouille.</p>}
      </form>
    </Fenetre>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// Réinitialisation (BF-28)

export function FenetreReinitialisation({ compte, ouverte, onFermer, onFait }: PropsCompte) {
  const [erreur, setErreur] = useState<unknown>(null);
  const [enCours, setEnCours] = useState(false);
  const [resultat, setResultat] = useState<CompteReinitialiseDto | null>(null);

  function fermer() {
    setResultat(null);
    if (resultat) onFait();
    else onFermer();
  }

  async function reinitialiser() {
    setEnCours(true);
    setErreur(null);
    try {
      setResultat(await appelerApi<CompteReinitialiseDto>("POST", `/api/utilisateurs/${encodeURIComponent(compte.id)}/reinitialisation`));
    } catch (err) {
      setErreur(err);
    } finally {
      setEnCours(false);
    }
  }

  return (
    <Fenetre
      titre={`Réinitialiser le compte de ${compte.nomComplet}`}
      ouverte={ouverte}
      onFermer={fermer}
      actions={
        resultat ? (
          <Bouton variante="primaire" onClick={fermer}>
            Fermer
          </Bouton>
        ) : (
          <>
            <Bouton variante="fantome" onClick={fermer}>
              Annuler
            </Bouton>
            <Bouton variante="primaire" onClick={reinitialiser} disabled={enCours}>
              Confirmer la réinitialisation
            </Bouton>
          </>
        )
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      {resultat ? (
        <MotDePasseTemporaire identifiant={compte.identifiant} motDePasse={resultat.motDePasseTemporaire} />
      ) : (
        <p>
          Le compte <code>{compte.identifiant}</code> repartira avec un mot de passe temporaire : sa double authentification
          sera à réactiver, son verrouillage éventuel levé et ses sessions ouvertes fermées. Cette action est journalisée.
        </p>
      )}
    </Fenetre>
  );
}
