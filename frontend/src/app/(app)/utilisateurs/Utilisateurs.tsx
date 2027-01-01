"use client";

import { useCallback, useEffect, useState } from "react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { CheckCircle, LockSimple, Prohibit, UserPlus } from "@phosphor-icons/react";
import { appelerApi } from "@/api/client";
import { entrees, ETATS_COMPTE } from "@/api/libelles";
import type { EtatCompte, PageDto, UtilisateurDto } from "@/api/types";
import { Bouton } from "@/composants/Bouton";
import { useMoi } from "@/composants/Coquille";
import { EnTete } from "@/composants/EnTete";
import { Chargement, Erreur, Vide } from "@/composants/Etats";
import { Avatar, Classification } from "@/composants/Etiquettes";
import { Filtres, Selection } from "@/composants/Filtres";
import { Message } from "@/composants/Message";
import tableau from "@/composants/Tableau.module.css";
import { FenetreCreation, FenetreModification, FenetreReinitialisation } from "./FenetresCompte";
import styles from "./Utilisateurs.module.css";

const ETAT = {
  ACTIF: { Icone: CheckCircle, couleur: "var(--success)", poids: "fill" },
  VERROUILLE: { Icone: LockSimple, couleur: "var(--warning)", poids: "regular" },
  DESACTIVE: { Icone: Prohibit, couleur: "var(--text-secondary)", poids: "regular" },
} as const;

type Fenetre = { type: "creation" } | { type: "modification"; compte: UtilisateurDto } | { type: "reinitialisation"; compte: UtilisateurDto } | null;

/** E11 : comptes, création, modification des droits, réinitialisation (BF-28). */
export function Utilisateurs() {
  const moi = useMoi();
  const routeur = useRouter();
  const chemin = usePathname();
  const parametres = useSearchParams();
  const [comptes, setComptes] = useState<UtilisateurDto[] | null>(null);
  const [erreur, setErreur] = useState<unknown>(null);
  const [version, setVersion] = useState(0);
  const [fenetre, setFenetre] = useState<Fenetre>(null);
  const [message, setMessage] = useState("");
  const fermerMessage = useCallback(() => setMessage(""), []);
  const etat = parametres.get("etat") as EtatCompte | null;

  useEffect(() => {
    // Une page de 100 suffit largement pour une organisation de cette taille (l'API n'offre pas de filtre)
    appelerApi<PageDto<UtilisateurDto>>("GET", "/api/utilisateurs?taille=100")
      .then((page) => setComptes(page.contenu))
      .catch(setErreur);
  }, [version]);

  function termineAvec(texte: string) {
    setFenetre(null);
    setVersion((v) => v + 1);
    setMessage(texte);
  }

  function filtrer(valeur: EtatCompte | "") {
    routeur.replace(valeur ? `${chemin}?etat=${valeur}` : chemin);
  }

  const visibles = comptes?.filter((c) => !etat || c.etat === etat) ?? [];

  return (
    <>
      <EnTete
        titre="Utilisateurs"
        compte={comptes?.length}
        actions={
          <Bouton variante="primaire" onClick={() => setFenetre({ type: "creation" })}>
            <UserPlus size={16} aria-hidden="true" />
            Créer un compte
          </Bouton>
        }
      />

      <Filtres>
        <Selection libelle="État" tous="État : tous" valeur={etat ?? ""} options={entrees(ETATS_COMPTE)} onChange={filtrer} />
      </Filtres>

      {erreur !== null && <Erreur erreur={erreur} />}
      {!comptes && erreur === null && <Chargement />}
      {comptes && visibles.length === 0 && (
        <Vide texte="Aucun compte dans cet état." action={<Bouton onClick={() => filtrer("")}>Effacer le filtre</Bouton>} />
      )}
      {visibles.length > 0 && (
        <table className={tableau.tableau}>
          <thead>
            <tr>
              <th scope="col">Nom</th>
              <th scope="col">Identifiant</th>
              <th scope="col">Rôle</th>
              <th scope="col">Habilitation</th>
              <th scope="col">MFA</th>
              <th scope="col">État</th>
              <th scope="col">
                <span className="visuellement-cache">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {visibles.map((c) => {
              const { Icone, couleur, poids } = ETAT[c.etat];
              const moiMeme = c.id === moi.id;
              return (
                <tr key={c.id} data-test="compte" data-identifiant={c.identifiant}>
                  <td>
                    <span className={styles.nom}>
                      <Avatar nom={c.nomComplet} />
                      {c.nomComplet}
                    </span>
                  </td>
                  <td className="mono sec">{c.identifiant}</td>
                  <td>{c.libelleRole}</td>
                  <td>{c.habilitation ? <Classification valeur={c.habilitation} /> : <span className="mut">Aucune</span>}</td>
                  <td>{c.mfaActive ? "Activée" : <span className="mut">À activer</span>}</td>
                  <td>
                    <span className={styles.etat}>
                      <Icone size={16} color={couleur} weight={poids} aria-hidden="true" />
                      {ETATS_COMPTE[c.etat]}
                    </span>
                  </td>
                  <td className={`${tableau.droite} ${styles.actions}`}>
                    {/* Ni ses propres droits (RG-08), ni son propre compte à réinitialiser (BF-28) */}
                    {!moiMeme && (
                      <>
                        <Bouton petit onClick={() => setFenetre({ type: "modification", compte: c })}>
                          Modifier
                        </Bouton>
                        <Bouton petit onClick={() => setFenetre({ type: "reinitialisation", compte: c })}>
                          Réinitialiser
                        </Bouton>
                      </>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      )}

      <FenetreCreation ouverte={fenetre?.type === "creation"} onFermer={() => setFenetre(null)} onFait={() => termineAvec("Compte créé.")} />
      {fenetre?.type === "modification" && (
        <FenetreModification compte={fenetre.compte} ouverte onFermer={() => setFenetre(null)} onFait={() => termineAvec("Compte modifié.")} />
      )}
      {fenetre?.type === "reinitialisation" && (
        <FenetreReinitialisation
          compte={fenetre.compte}
          ouverte
          onFermer={() => setFenetre(null)}
          onFait={() => termineAvec("Compte réinitialisé.")}
        />
      )}

      {message && <Message texte={message} onFermer={fermerMessage} />}
    </>
  );
}
