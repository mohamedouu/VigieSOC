"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { ArrowBendRightUp, Check, PencilSimple, Play, Prohibit, UserPlus } from "@phosphor-icons/react";
import { appelerApi, ErreurApi } from "@/api/client";
import { CATEGORIES, IMPACTS_FONCTIONNELS, IMPACTS_INFORMATION, QUESTION_1, RECUPERABILITES } from "@/api/libelles";
import type { DemandeDto, IncidentDto } from "@/api/types";
import { Bandeau } from "@/composants/Bandeau";
import { Bouton } from "@/composants/Bouton";
import { useMoi } from "@/composants/Coquille";
import { EnTete } from "@/composants/EnTete";
import { Chargement, Erreur } from "@/composants/Etats";
import { Classification, Gravite, Personne, Statut } from "@/composants/Etiquettes";
import { dateComplete } from "@/composants/format";
import { Message } from "@/composants/Message";
import { PageIndisponible } from "@/composants/PageIndisponible";
import { Activite } from "./Activite";
import { Demandes } from "./Demandes";
import {
  FenetreAffectation,
  FenetreCloture,
  FenetreDecision,
  FenetreDemande,
  FenetreQualification,
  FenetreRejet,
  FenetreResolution,
  type Fenetre,
} from "./Fenetres";
import styles from "./FicheIncident.module.css";

const TERMINES = ["CLOTURE", "REJETE"];

/** E06 : détail d'un incident, vue complète ou limitée (RG-05), action principale selon le statut et le rôle. */
export function FicheIncident({ id }: { id: string }) {
  const moi = useMoi();
  const declare = useSearchParams().get("declare") === "1";
  const [incident, setIncident] = useState<IncidentDto | null>(null);
  const [demandes, setDemandes] = useState<DemandeDto[]>([]);
  const [erreur, setErreur] = useState<unknown>(null);
  const [erreurAction, setErreurAction] = useState<unknown>(null);
  const [message, setMessage] = useState(declare ? "Déclaration envoyée." : "");
  const [fenetre, setFenetre] = useState<Fenetre>(null);
  const [version, setVersion] = useState(0);
  const fermerMessage = useCallback(() => setMessage(""), []);

  // Rechargé à chaque changement de `version` (après chaque action réussie)
  useEffect(() => {
    let actif = true; // une réponse arrivée après un changement d'incident est ignorée
    const chemin = `/api/incidents/${encodeURIComponent(id)}`;
    Promise.all([appelerApi<IncidentDto>("GET", chemin), appelerApi<DemandeDto[]>("GET", `${chemin}/demandes`)])
      .then(([i, d]) => {
        if (!actif) return;
        setIncident(i);
        setDemandes(d);
      })
      .catch((e: unknown) => {
        if (actif) setErreur(e);
      });
    return () => {
      actif = false;
    };
  }, [id, version]);

  // Introuvable, interdit ou identifiant mal formé : toujours la même page (T4)
  if (erreur instanceof ErreurApi && [400, 403, 404].includes(erreur.statut)) {
    return <PageIndisponible />;
  }
  if (erreur) return <Erreur erreur={erreur} />;
  if (!incident) return <Chargement />;

  const peut = (permission: string) => moi.permissions.includes(permission);
  const analyse = incident.analyse;
  const estLeDeclarant = incident.declarant?.id === moi.id;
  const estAssigneAMoi = analyse?.analyste?.id === moi.id;
  const termine = TERMINES.includes(incident.statut);
  const demandeEnAttente = demandes.find((d) => d.statut === "EN_ATTENTE");
  const raisonBlocage = demandeEnAttente ? "Une demande de modification est en attente" : undefined;
  // RG-12 : l'analyste assigné décide, sauf s'il est le demandeur ; sinon le Responsable (le serveur reste juge)
  const analysteDecide = !!analyse?.analyste && analyse.analyste.id !== demandeEnAttente?.demandeur.id;
  const peutDecider =
    !!demandeEnAttente &&
    peut("MODIFICATION_DECIDE") &&
    demandeEnAttente.demandeur.id !== moi.id &&
    (analysteDecide ? estAssigneAMoi : moi.role === "RESPONSABLE");

  /** Après une action réussie : fermer la fenêtre, recharger, confirmer en bas de l'écran. */
  function termineAvec(texte: string) {
    setFenetre(null);
    setErreurAction(null);
    setVersion((v) => v + 1);
    setMessage(texte);
  }

  async function action(chemin: string, texte: string) {
    setErreurAction(null);
    try {
      await appelerApi("POST", `/api/incidents/${encodeURIComponent(id)}/${chemin}`);
      termineAvec(texte);
    } catch (e) {
      setErreurAction(e);
    }
  }

  // --- Action principale et actions secondaires (DESIGN.md § 6) ---
  const actions: React.ReactNode[] = [];
  switch (incident.statut) {
    case "NOUVEAU":
      if (peut("INCIDENT_QUALIFY") && analyse) {
        actions.push(
          <Bouton key="qualifier" variante="primaire" onClick={() => setFenetre("qualification")}>
            <Check size={16} aria-hidden="true" />
            Qualifier
          </Bouton>,
        );
      }
      break;
    case "QUALIFIE":
      if (peut("INCIDENT_REJECT") && analyse) {
        actions.push(
          <span key="rejeter" className={styles.actionAvecRaison}>
            <Bouton onClick={() => setFenetre("rejet")} disabled={!!raisonBlocage}>
              <Prohibit size={16} aria-hidden="true" />
              Rejeter
            </Bouton>
            {raisonBlocage && <small>{raisonBlocage}</small>}
          </span>,
        );
      }
      if (peut("INCIDENT_ASSIGN") && analyse) {
        actions.push(
          <Bouton key="assigner" variante="primaire" onClick={() => setFenetre("affectation")}>
            <UserPlus size={16} aria-hidden="true" />
            Assigner
          </Bouton>,
        );
      }
      break;
    case "ASSIGNE":
    case "EN_COURS":
      if (incident.statut === "EN_COURS" && estAssigneAMoi && peut("INCIDENT_ESCALATE") && !analyse?.escaladeLe) {
        actions.push(
          <Bouton key="escalader" onClick={() => action("escalade", "Incident escaladé au Responsable SOC.")}>
            <ArrowBendRightUp size={16} aria-hidden="true" />
            Escalader
          </Bouton>,
        );
      }
      if (incident.statut === "ASSIGNE" && estAssigneAMoi && peut("INCIDENT_START")) {
        actions.push(
          <Bouton key="demarrer" variante="primaire" onClick={() => action("demarrage", "Traitement démarré.")}>
            <Play size={16} aria-hidden="true" />
            Démarrer
          </Bouton>,
        );
      }
      if (incident.statut === "EN_COURS" && estAssigneAMoi && peut("INCIDENT_RESOLVE")) {
        actions.push(
          <Bouton key="resoudre" variante="primaire" onClick={() => setFenetre("resolution")}>
            <Check size={16} aria-hidden="true" />
            Marquer comme résolu
          </Bouton>,
        );
      }
      if (peut("INCIDENT_ASSIGN") && analyse) {
        actions.push(
          <Bouton key="reassigner" variante="primaire" onClick={() => setFenetre("affectation")}>
            <UserPlus size={16} aria-hidden="true" />
            Réassigner
          </Bouton>,
        );
      }
      break;
    case "RESOLU":
      // RG-07 : ni l'incident qu'on a déclaré, ni celui qu'on a résolu
      if (peut("INCIDENT_CLOSE") && analyse && !estLeDeclarant && analyse.resoluPar?.id !== moi.id) {
        actions.push(
          <span key="cloturer" className={styles.actionAvecRaison}>
            <Bouton variante="primaire" onClick={() => setFenetre("cloture")} disabled={!!raisonBlocage}>
              <Check size={16} aria-hidden="true" />
              Clôturer
            </Bouton>
            {raisonBlocage && <small>{raisonBlocage}</small>}
          </span>,
        );
      }
      break;
  }
  // Le déclarant, tant que l'incident est ouvert et qu'aucune demande n'attend (RG-13)
  if (estLeDeclarant && peut("MODIFICATION_REQUEST") && !termine && !demandeEnAttente) {
    actions.push(
      <Bouton key="demander" variante={actions.length ? "secondaire" : "primaire"} onClick={() => setFenetre("demande")}>
        <PencilSimple size={16} aria-hidden="true" />
        Demander une modification
      </Bouton>,
    );
  }

  const listeIncidents = moi.role === "DECLARANT" ? "Mes incidents" : "Incidents";

  return (
    <>
      <EnTete
        filAriane={
          <>
            <Link href="/incidents">{listeIncidents}</Link> / <span className="mono">{incident.reference}</span>
          </>
        }
        titre={incident.titre}
        actions={actions.length ? actions : undefined}
      />

      {erreurAction !== null && <Erreur erreur={erreurAction} />}

      {peutDecider && (
        <div className={styles.bandeauAvecAction}>
          <Bandeau type="info">
            <b>Une demande de modification est en attente.</b> L’incident ne peut pas être clôturé avant votre réponse.
          </Bandeau>
          <Bouton onClick={() => setFenetre("decision")}>Traiter la demande</Bouton>
        </div>
      )}
      {!peutDecider && demandeEnAttente && estLeDeclarant && (
        <Bandeau type="info">
          <b>Votre demande de modification est en attente.</b> Vous serez informé de la réponse dans l’activité.
        </Bandeau>
      )}
      {!analyse && !demandeEnAttente && !termine && (
        <Bandeau type="info">
          <b>Votre déclaration est en cours de traitement.</b> Vous voyez le statut et les informations que vous avez
          fournies.
        </Bandeau>
      )}

      <div className={styles.detail}>
        <div className={styles.principal}>
          <h2>Description</h2>
          <p className={styles.texte}>{incident.description}</p>

          {incident.elementsTechniques && (
            <>
              <h2>Éléments techniques</h2>
              <p className={`${styles.texte} mono`}>{incident.elementsTechniques}</p>
            </>
          )}

          <h2>Réponses du déclarant</h2>
          <dl className={styles.indicateurs}>
            <dt>Que s’est-il passé ?</dt>
            <dd>{QUESTION_1.find((q) => q.valeur === incident.natureDeclaree)?.libelle ?? "—"}</dd>
            <dt>Travail possible ?</dt>
            <dd>{incident.impactFonctionnel ? IMPACTS_FONCTIONNELS[incident.impactFonctionnel] : "—"}</dd>
            <dt>Données touchées ?</dt>
            <dd>{incident.impactInformation ? IMPACTS_INFORMATION[incident.impactInformation] : "—"}</dd>
            {incident.fichiersChiffres && (
              <>
                <dt>Fichiers chiffrés</dt>
                <dd>Oui</dd>
              </>
            )}
          </dl>

          {analyse && analyse.indicateurs.length > 0 && (
            <>
              <h2>Indicateurs</h2>
              <dl className={styles.indicateurs}>
                {analyse.indicateurs.map((x, i) => (
                  <div key={i} className={styles.ligne}>
                    <dt>{x.type}</dt>
                    <dd>{x.valeur}</dd>
                  </div>
                ))}
              </dl>
            </>
          )}

          {analyse?.compteRendu && (
            <>
              <h2>Compte rendu de résolution</h2>
              <p className={styles.texte}>{analyse.compteRendu}</p>
            </>
          )}
          {analyse?.motifRejet && (
            <>
              <h2>Motif du rejet</h2>
              <p className={styles.texte}>{analyse.motifRejet}</p>
            </>
          )}

          {demandes.length > 0 && (
            <>
              <h2>Demandes de modification</h2>
              <Demandes demandes={demandes} peutDecider={peutDecider} onTraiter={() => setFenetre("decision")} />
            </>
          )}

          <h2>Activité</h2>
          <Activite
            incident={incident}
            peutCommenter={peut("COMMENT_CREATE") && !termine}
            onCommentaire={() => termineAvec("Commentaire ajouté.")}
          />
        </div>

        <aside className={styles.proprietes}>
          <h2>Propriétés</h2>
          <dl>
            <dt>Statut</dt>
            <dd>
              <Statut valeur={incident.statut} />
            </dd>
            {analyse && (
              <>
                <dt>Gravité</dt>
                <dd>
                  <Gravite valeur={analyse.gravite} />
                </dd>
                <dt>Classification</dt>
                <dd>
                  <Classification valeur={analyse.classification} />
                </dd>
                <dt>Assigné à</dt>
                <dd>
                  <Personne valeur={analyse.analyste} />
                </dd>
                <dt>Catégorie</dt>
                <dd>{analyse.categorie ? CATEGORIES[analyse.categorie] : <span className="mut">À qualifier</span>}</dd>
                <dt>Technique ATT&amp;CK</dt>
                <dd>
                  {analyse.techniques.length === 0 && "—"}
                  {analyse.techniques.map((t) => (
                    <div key={t.identifiant}>
                      <code>{t.identifiant}</code> {t.nom}
                    </div>
                  ))}
                </dd>
                {analyse.recuperabilite && (
                  <>
                    <dt>Récupérabilité</dt>
                    <dd>{RECUPERABILITES[analyse.recuperabilite]}</dd>
                  </>
                )}
                {analyse.escaladeLe && (
                  <>
                    <dt>Escaladé le</dt>
                    <dd>
                      <code>{dateComplete(analyse.escaladeLe)}</code>
                    </dd>
                  </>
                )}
              </>
            )}
            <dt>Déclaré par</dt>
            <dd>{incident.declarant?.nomComplet ?? "Détection automatique"}</dd>
            <dt>Déclaré le</dt>
            <dd>
              <code>{dateComplete(incident.dateDeclaration)}</code>
            </dd>
            {incident.dateResolution && (
              <>
                <dt>Résolu le</dt>
                <dd>
                  <code>{dateComplete(incident.dateResolution)}</code>
                  {analyse?.resoluPar && <> par {analyse.resoluPar.nomComplet}</>}
                </dd>
              </>
            )}
            {incident.dateCloture && (
              <>
                <dt>Clôturé le</dt>
                <dd>
                  <code>{dateComplete(incident.dateCloture)}</code>
                  {analyse?.cloturePar && <> par {analyse.cloturePar.nomComplet}</>}
                </dd>
              </>
            )}
          </dl>
        </aside>
      </div>

      {analyse && (
        <FenetreQualification
          incident={incident}
          ouverte={fenetre === "qualification"}
          onFermer={() => setFenetre(null)}
          onFait={() => termineAvec("Qualification enregistrée.")}
        />
      )}
      {analyse && (
        <FenetreAffectation
          incident={incident}
          ouverte={fenetre === "affectation"}
          onFermer={() => setFenetre(null)}
          onFait={() => termineAvec(incident.statut === "QUALIFIE" ? "Incident assigné." : "Incident réassigné.")}
        />
      )}
      <FenetreResolution
        incidentId={incident.id}
        ouverte={fenetre === "resolution"}
        onFermer={() => setFenetre(null)}
        onFait={() => termineAvec("Incident marqué comme résolu.")}
      />
      <FenetreRejet
        incidentId={incident.id}
        ouverte={fenetre === "rejet"}
        onFermer={() => setFenetre(null)}
        onFait={() => termineAvec("Incident rejeté.")}
      />
      <FenetreCloture
        incidentId={incident.id}
        ouverte={fenetre === "cloture"}
        onFermer={() => setFenetre(null)}
        onFait={() => termineAvec("Incident clôturé.")}
      />
      <FenetreDemande
        incident={incident}
        ouverte={fenetre === "demande"}
        onFermer={() => setFenetre(null)}
        onFait={() => termineAvec("Demande envoyée.")}
      />
      {demandeEnAttente && (
        <FenetreDecision
          incidentId={incident.id}
          demande={demandeEnAttente}
          ouverte={fenetre === "decision"}
          onFermer={() => setFenetre(null)}
          onFait={(texte) => termineAvec(texte)}
        />
      )}

      {message && <Message texte={message} onFermer={fermerMessage} />}
    </>
  );
}
