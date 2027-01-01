"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { appelerApi, ErreurApi } from "@/api/client";
import { QUESTION_1, QUESTION_2, QUESTION_3 } from "@/api/libelles";
import type { CategorieEnisa, DeclarationRequete } from "@/api/types";
import { Bouton } from "@/composants/Bouton";
import { useMoi } from "@/composants/Coquille";
import { EnTete } from "@/composants/EnTete";
import { Erreur } from "@/composants/Etats";
import styles from "./Declaration.module.css";

/** E05 : le serveur valide tout (D-047) ; ses erreurs sont écrites sous les champs. */
export function Declaration() {
  const moi = useMoi();
  const routeur = useRouter();
  const [nature, setNature] = useState<CategorieEnisa | "">("");
  const [erreurs, setErreurs] = useState<Record<string, string>>({});
  const [erreur, setErreur] = useState<unknown>(null);
  const [enCours, setEnCours] = useState(false);

  async function envoyer(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const donnees = new FormData(e.currentTarget);
    const texte = (nom: string) => String(donnees.get(nom) ?? "").trim();
    const corps: DeclarationRequete = {
      titre: texte("titre"),
      description: texte("description"),
      elementsTechniques: texte("elementsTechniques"),
      natureDeclaree: (texte("natureDeclaree") || null) as CategorieEnisa | null,
      fichiersChiffres: donnees.get("fichiersChiffres") === "on",
      impactFonctionnel: (texte("impactFonctionnel") || null) as DeclarationRequete["impactFonctionnel"],
      impactInformation: (texte("impactInformation") || null) as DeclarationRequete["impactInformation"],
    };
    setEnCours(true);
    setErreur(null);
    setErreurs({});
    try {
      const incident = await appelerApi<{ id: string }>("POST", "/api/incidents", corps);
      routeur.push(`/incidents/${incident.id}?declare=1`);
    } catch (err) {
      if (err instanceof ErreurApi && err.statut === 400 && Object.keys(err.erreursParChamp).length > 0) {
        setErreurs(err.erreursParChamp);
      } else {
        setErreur(err);
      }
      setEnCours(false);
    }
  }

  const listeIncidents = moi.role === "DECLARANT" ? "Mes incidents" : "Incidents";

  return (
    <>
      <EnTete
        filAriane={
          <>
            <Link href="/incidents">{listeIncidents}</Link> / Nouvelle déclaration
          </>
        }
        titre="Déclarer un incident"
      />
      {erreur && <Erreur erreur={erreur} />}
      <form className={styles.formulaire} onSubmit={envoyer} noValidate>
        <Texte nom="titre" libelle="Titre" obligatoire erreur={erreurs.titre} maxLength={150} />
        <Texte nom="description" libelle="Description" obligatoire erreur={erreurs.description} lignes={4} />
        <Texte
          nom="elementsTechniques"
          libelle="Éléments techniques"
          aide="Adresse du site, nom du poste, adresse IP… si vous les connaissez."
          erreur={erreurs.elementsTechniques}
          mono
        />

        <div className={styles.champ}>
          <label htmlFor="natureDeclaree">
            1. Que s’est-il passé ? <em>obligatoire</em>
          </label>
          <select
            id="natureDeclaree"
            name="natureDeclaree"
            value={nature}
            onChange={(e) => setNature(e.target.value as CategorieEnisa | "")}
            aria-invalid={erreurs.natureDeclaree ? true : undefined}
            aria-describedby={erreurs.natureDeclaree ? "erreur-natureDeclaree" : undefined}
          >
            <option value="">Choisir…</option>
            {QUESTION_1.map((o) => (
              <option key={o.valeur} value={o.valeur}>
                {o.libelle}
              </option>
            ))}
          </select>
          {erreurs.natureDeclaree && (
            <small id="erreur-natureDeclaree" className={styles.erreur}>
              {erreurs.natureDeclaree}
            </small>
          )}
          {nature === "MALICIOUS_CODE" && (
            <label className={styles.caseACocher}>
              <input type="checkbox" name="fichiersChiffres" />
              <span>Des fichiers sont devenus illisibles ou chiffrés</span>
            </label>
          )}
        </div>

        <Choix
          nom="impactFonctionnel"
          legende="2. Pouvez-vous encore travailler normalement ?"
          options={QUESTION_2}
          erreur={erreurs.impactFonctionnel}
        />
        <Choix
          nom="impactInformation"
          legende="3. Des données ont-elles été vues, volées, modifiées ou détruites ?"
          options={QUESTION_3}
          erreur={erreurs.impactInformation}
        />

        <div className={styles.pied}>
          <Bouton type="submit" variante="primaire" disabled={enCours}>
            Envoyer la déclaration
          </Bouton>
          <Bouton href="/incidents" variante="fantome">
            Annuler
          </Bouton>
        </div>
      </form>
    </>
  );
}

function Texte({
  nom,
  libelle,
  obligatoire,
  aide,
  erreur,
  lignes,
  mono,
  maxLength = 5000,
}: {
  nom: string;
  libelle: string;
  obligatoire?: boolean;
  aide?: string;
  erreur?: string;
  lignes?: number;
  mono?: boolean;
  maxLength?: number;
}) {
  const idErreur = `erreur-${nom}`;
  const commun = {
    id: nom,
    name: nom,
    maxLength,
    className: mono ? "mono" : undefined,
    "aria-invalid": erreur ? true : undefined,
    "aria-describedby": erreur ? idErreur : aide ? `aide-${nom}` : undefined,
  };
  return (
    <div className={styles.champ}>
      <label htmlFor={nom}>
        {libelle} {obligatoire && <em>obligatoire</em>}
      </label>
      {lignes ? <textarea rows={lignes} {...commun} /> : <input type="text" {...commun} />}
      {aide && !erreur && <small id={`aide-${nom}`}>{aide}</small>}
      {erreur && (
        <small id={idErreur} className={styles.erreur}>
          {erreur}
        </small>
      )}
    </div>
  );
}

function Choix({
  nom,
  legende,
  options,
  erreur,
}: {
  nom: string;
  legende: string;
  options: { valeur: string; libelle: string; detail?: string }[];
  erreur?: string;
}) {
  const idErreur = `erreur-${nom}`;
  return (
    <fieldset className={styles.champ} aria-describedby={erreur ? idErreur : undefined} aria-invalid={erreur ? true : undefined}>
      <legend>
        {legende} <em>obligatoire</em>
      </legend>
      <div className={styles.radios}>
        {options.map((o) => (
          <label key={o.valeur}>
            <input type="radio" name={nom} value={o.valeur} />
            <span>
              <b>{o.libelle}</b>
              {o.detail && <> — {o.detail}</>}
            </span>
          </label>
        ))}
      </div>
      {erreur && (
        <small id={idErreur} className={styles.erreur}>
          {erreur}
        </small>
      )}
    </fieldset>
  );
}
