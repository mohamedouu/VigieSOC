"use client";

import { useEffect, useState } from "react";
import { appelerApi, ErreurApi } from "@/api/client";
import {
  CATEGORIES,
  CHAMPS_MODIFIABLES,
  CLASSIFICATIONS,
  entrees,
  GRAVITES,
  RECUPERABILITES,
  reponsesDe,
  valeurLisible,
} from "@/api/libelles";
import type {
  AnalysteDto,
  CategorieEnisa,
  ChampModifiable,
  DemandeDto,
  Gravite as CodeGravite,
  IncidentDto,
  NiveauClassification,
  PropositionDto,
  Recuperabilite,
} from "@/api/types";
import { Bandeau } from "@/composants/Bandeau";
import { Bouton } from "@/composants/Bouton";
import { useMoi } from "@/composants/Coquille";
import { Chargement, Erreur } from "@/composants/Etats";
import { Avatar, Classification } from "@/composants/Etiquettes";
import { Fenetre as Modale } from "@/composants/Fenetre";
import { dateComplete } from "@/composants/format";
import styles from "./Fenetres.module.css";

export type Fenetre = "qualification" | "affectation" | "resolution" | "rejet" | "cloture" | "demande" | "decision" | null;

interface Commun {
  ouverte: boolean;
  onFermer: () => void;
}

/** Un envoi vers l'API avec son état d'attente et son erreur, partagé par toutes les fenêtres. */
function useEnvoi() {
  const [enCours, setEnCours] = useState(false);
  const [erreur, setErreur] = useState<unknown>(null);
  async function envoyer(appel: () => Promise<unknown>, puis: () => void) {
    setEnCours(true);
    setErreur(null);
    try {
      await appel();
      puis();
    } catch (e) {
      setErreur(e);
    } finally {
      setEnCours(false);
    }
  }
  return { enCours, erreur, envoyer, effacer: () => setErreur(null) };
}

function chemin(incidentId: string, suite: string) {
  return `/api/incidents/${encodeURIComponent(incidentId)}/${suite}`;
}

// ---------------------------------------------------------------------------------------------------------------
// E07 — Qualification

interface PropsQualification extends Commun {
  incident: IncidentDto;
  onFait: () => void;
}

export function FenetreQualification({ incident, ouverte, onFermer, onFait }: PropsQualification) {
  const moi = useMoi();
  const { enCours, erreur, envoyer } = useEnvoi();
  const [proposition, setProposition] = useState<PropositionDto | null>(null);
  const [erreurChargement, setErreurChargement] = useState<unknown>(null);
  const [categorie, setCategorie] = useState<CategorieEnisa>("OTHER");
  const [gravite, setGravite] = useState<CodeGravite>("MOYENNE");
  const [classification, setClassification] = useState<NiveauClassification>("INTERNE");
  const [technique, setTechnique] = useState("");
  const [recuperabilite, setRecuperabilite] = useState<Recuperabilite | "">("");
  const [justification, setJustification] = useState("");

  function adopter(p: PropositionDto) {
    setProposition(p);
    setCategorie(p.categorie);
    setGravite(p.gravite);
    setClassification(p.classification);
    setTechnique(p.technique?.identifiant ?? "");
  }

  useEffect(() => {
    if (!ouverte) return;
    appelerApi<PropositionDto>("GET", chemin(incident.id, "proposition"))
      .then((p) => {
        adopter(p);
        setErreurChargement(null);
      })
      .catch(setErreurChargement);
  }, [ouverte, incident.id]);

  // Même règle que le serveur : retirer ou changer la technique proposée est aussi une correction (RG-15)
  const corrigee =
    !!proposition &&
    (categorie !== proposition.categorie ||
      gravite !== proposition.gravite ||
      classification !== proposition.classification ||
      (!!proposition.technique && technique !== proposition.technique.identifiant));
  const peutSecret = moi.permissions.includes("INCIDENT_CLASSIFY_SECRET");

  function recalculer() {
    if (!recuperabilite) return;
    void envoyer(
      () =>
        appelerApi<PropositionDto>("POST", chemin(incident.id, "proposition/recalcul"), { recuperabilite }).then(adopter),
      () => undefined,
    );
  }

  function valider(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    void envoyer(
      () =>
        appelerApi("POST", chemin(incident.id, "qualification"), {
          categorie,
          gravite,
          classification,
          techniques: technique ? [technique] : [],
          justification: corrigee ? justification.trim() : null,
        }),
      onFait,
    );
  }

  const regleGravite = proposition?.regles.find((r) => r.code.startsWith("G"));
  const regleClassification = proposition?.regles.find((r) => r.code.startsWith("C"));

  return (
    <Modale
      titre="Qualifier l’incident"
      ouverte={ouverte}
      onFermer={onFermer}
      large
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton type="submit" form="formulaire-qualification" variante="primaire" disabled={enCours || !proposition}>
            Valider la qualification
          </Bouton>
        </>
      }
    >
      {erreurChargement !== null && <Erreur erreur={erreurChargement} />}
      {!proposition && !erreurChargement && <Chargement />}
      {proposition && (
        <form id="formulaire-qualification" className={styles.formulaire} onSubmit={valider} noValidate>
          {erreur !== null && <Erreur erreur={erreur} />}
          <Bandeau type="info">
            <b>Proposition automatique : gravité {GRAVITES[proposition.gravite]}.</b>{" "}
            {regleGravite && (
              <>
                Règle <code>{regleGravite.code}</code> : {regleGravite.explication}.{" "}
              </>
            )}
            Classification {CLASSIFICATIONS[proposition.classification]}
            {regleClassification && (
              <>
                {" "}
                : règle <code>{regleClassification.code}</code>, {regleClassification.explication}
              </>
            )}
            .
          </Bandeau>

          <div className={styles.deuxColonnes}>
            <label className={styles.champ}>
              <span>Catégorie (ENISA)</span>
              <select value={categorie} onChange={(e) => setCategorie(e.target.value as CategorieEnisa)}>
                {entrees(CATEGORIES).map(([v, l]) => (
                  <option key={v} value={v}>
                    {l}
                  </option>
                ))}
              </select>
            </label>
            <label className={styles.champ}>
              <span>Technique ATT&amp;CK</span>
              <select value={technique} onChange={(e) => setTechnique(e.target.value)}>
                <option value="">Aucune</option>
                {proposition.techniquesPossibles.map((t) => (
                  <option key={t.identifiant} value={t.identifiant}>
                    {t.identifiant} {t.nom}
                  </option>
                ))}
              </select>
            </label>
            <div className={styles.champ}>
              <label htmlFor="recuperabilite">Récupérabilité (question 4)</label>
              <div className={styles.enLigne}>
                <select
                  id="recuperabilite"
                  value={recuperabilite}
                  onChange={(e) => setRecuperabilite(e.target.value as Recuperabilite | "")}
                >
                  <option value="">Non renseignée</option>
                  {entrees(RECUPERABILITES).map(([v, l]) => (
                    <option key={v} value={v}>
                      {l}
                    </option>
                  ))}
                </select>
                <Bouton onClick={recalculer} disabled={!recuperabilite || enCours}>
                  Recalculer
                </Bouton>
              </div>
            </div>
            <label className={styles.champ}>
              <span>Classification</span>
              <select value={classification} onChange={(e) => setClassification(e.target.value as NiveauClassification)}>
                {entrees(CLASSIFICATIONS)
                  .filter(([v]) => v !== "SECRET" || peutSecret || classification === "SECRET")
                  .map(([v, l]) => (
                    <option key={v} value={v}>
                      {l}
                    </option>
                  ))}
              </select>
              {!peutSecret && <small>« Secret » est réservé au Responsable SOC.</small>}
            </label>
          </div>

          <label className={styles.champ}>
            <span>Gravité</span>
            <select value={gravite} onChange={(e) => setGravite(e.target.value as CodeGravite)}>
              {entrees(GRAVITES).map(([v, l]) => (
                <option key={v} value={v}>
                  {l}
                </option>
              ))}
            </select>
            {gravite !== proposition.gravite && (
              <small>Modifiée : la proposition était « {GRAVITES[proposition.gravite]} ».</small>
            )}
          </label>

          {corrigee && (
            <label className={styles.champ}>
              <span>
                Justification de la correction <em>obligatoire</em>
              </span>
              <textarea
                rows={2}
                value={justification}
                onChange={(e) => setJustification(e.target.value)}
                maxLength={1000}
                aria-invalid={erreur instanceof ErreurApi && !justification.trim() ? true : undefined}
              />
            </label>
          )}
        </form>
      )}
    </Modale>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// E09 — Affectation

interface PropsAffectation extends Commun {
  incident: IncidentDto;
  onFait: () => void;
}

export function FenetreAffectation({ incident, ouverte, onFermer, onFait }: PropsAffectation) {
  const { enCours, erreur, envoyer } = useEnvoi();
  const [analystes, setAnalystes] = useState<AnalysteDto[] | null>(null);
  const [erreurChargement, setErreurChargement] = useState<unknown>(null);
  const [choix, setChoix] = useState("");
  const reassignation = incident.statut !== "QUALIFIE";

  useEffect(() => {
    if (!ouverte) return;
    appelerApi<AnalysteDto[]>("GET", chemin(incident.id, "analystes-possibles"))
      .then((liste) => {
        setAnalystes(liste);
        setErreurChargement(null);
      })
      .catch(setErreurChargement);
  }, [ouverte, incident.id]);

  function assigner(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    void envoyer(() => appelerApi("POST", chemin(incident.id, "affectation"), { analysteId: choix }), onFait);
  }

  return (
    <Modale
      titre={reassignation ? "Réassigner l’incident" : "Assigner l’incident"}
      ouverte={ouverte}
      onFermer={onFermer}
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton type="submit" form="formulaire-affectation" variante="primaire" disabled={enCours || !choix}>
            {reassignation ? "Réassigner" : "Assigner"}
          </Bouton>
        </>
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      {erreurChargement !== null && <Erreur erreur={erreurChargement} />}
      {incident.analyse && (
        <p className="sec">
          Incident classé <Classification valeur={incident.analyse.classification} />. Seuls les analystes assez habilités
          sont proposés.
        </p>
      )}
      {!analystes && !erreurChargement && <Chargement />}
      {analystes && analystes.length === 0 && <p>Aucun analyste assez habilité n’est disponible.</p>}
      {analystes && analystes.length > 0 && (
        <form id="formulaire-affectation" onSubmit={assigner}>
          <div role="radiogroup" aria-label="Analyste">
            {analystes.map((a) => (
              <label key={a.id} className={styles.choixAnalyste}>
                <input type="radio" name="analyste" value={a.id} checked={choix === a.id} onChange={() => setChoix(a.id)} />
                <Avatar nom={a.nomComplet} />
                <span>
                  <b>{a.nomComplet}</b>
                  <small>
                    {a.incidentsOuverts} incident{a.incidentsOuverts > 1 ? "s" : ""} ouvert{a.incidentsOuverts > 1 ? "s" : ""}
                  </small>
                </span>
                <Classification valeur={a.habilitation} />
              </label>
            ))}
          </div>
        </form>
      )}
    </Modale>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// Résolution, rejet, clôture

interface PropsSimple extends Commun {
  incidentId: string;
  onFait: () => void;
}

export function FenetreResolution({ incidentId, ouverte, onFermer, onFait }: PropsSimple) {
  const { enCours, erreur, envoyer } = useEnvoi();
  function resoudre(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const compteRendu = String(new FormData(e.currentTarget).get("compteRendu") ?? "").trim();
    void envoyer(() => appelerApi("POST", chemin(incidentId, "resolution"), { compteRendu }), onFait);
  }
  return (
    <Modale
      titre="Marquer comme résolu"
      ouverte={ouverte}
      onFermer={onFermer}
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton type="submit" form="formulaire-resolution" variante="primaire" disabled={enCours}>
            Marquer comme résolu
          </Bouton>
        </>
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      <form id="formulaire-resolution" className={styles.formulaire} onSubmit={resoudre} noValidate>
        <label className={styles.champ}>
          <span>
            Compte rendu <em>obligatoire</em>
          </span>
          <textarea name="compteRendu" rows={4} maxLength={5000} placeholder="Ce qui a été constaté et ce qui a été fait." />
        </label>
      </form>
    </Modale>
  );
}

export function FenetreRejet({ incidentId, ouverte, onFermer, onFait }: PropsSimple) {
  const { enCours, erreur, envoyer } = useEnvoi();
  function rejeter(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const motif = String(new FormData(e.currentTarget).get("motif") ?? "").trim();
    void envoyer(() => appelerApi("POST", chemin(incidentId, "rejet"), { motif }), onFait);
  }
  return (
    <Modale
      titre="Rejeter l’incident"
      ouverte={ouverte}
      onFermer={onFermer}
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton type="submit" form="formulaire-rejet" variante="primaire" disabled={enCours}>
            Rejeter
          </Bouton>
        </>
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      <p>Cette action est définitive : l’incident sera marqué comme rejeté (faux positif) et ne pourra plus être traité.</p>
      <form id="formulaire-rejet" className={styles.formulaire} onSubmit={rejeter} noValidate>
        <label className={styles.champ}>
          <span>
            Motif <em>obligatoire</em>
          </span>
          <textarea name="motif" rows={2} maxLength={1000} />
        </label>
      </form>
    </Modale>
  );
}

export function FenetreCloture({ incidentId, ouverte, onFermer, onFait }: PropsSimple) {
  const { enCours, erreur, envoyer } = useEnvoi();
  return (
    <Modale
      titre="Clôturer l’incident"
      ouverte={ouverte}
      onFermer={onFermer}
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton
            variante="primaire"
            disabled={enCours}
            onClick={() => envoyer(() => appelerApi("POST", chemin(incidentId, "cloture")), onFait)}
          >
            Confirmer la clôture
          </Bouton>
        </>
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      <p>Cette action est définitive : l’incident clôturé ne pourra plus être modifié ni commenté.</p>
    </Modale>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// E08 — Demande de modification (déclarant)

interface PropsDemande extends Commun {
  incident: IncidentDto;
  onFait: () => void;
}

export function FenetreDemande({ incident, ouverte, onFermer, onFait }: PropsDemande) {
  const { enCours, erreur, envoyer } = useEnvoi();
  const [champ, setChamp] = useState<ChampModifiable>("DESCRIPTION");
  const reponses = reponsesDe(champ);

  function demander(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const donnees = new FormData(e.currentTarget);
    const corps = {
      champ,
      nouvelleValeur: String(donnees.get("nouvelleValeur") ?? "").trim(),
      justification: String(donnees.get("justification") ?? "").trim(),
    };
    void envoyer(() => appelerApi("POST", chemin(incident.id, "demandes"), corps), onFait);
  }

  return (
    <Modale
      titre="Demander une modification"
      ouverte={ouverte}
      onFermer={onFermer}
      actions={
        <>
          <Bouton variante="fantome" onClick={onFermer}>
            Annuler
          </Bouton>
          <Bouton type="submit" form="formulaire-demande" variante="primaire" disabled={enCours}>
            Envoyer la demande
          </Bouton>
        </>
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      <form id="formulaire-demande" className={styles.formulaire} onSubmit={demander} noValidate>
        <label className={styles.champ}>
          <span>Information à corriger</span>
          <select value={champ} onChange={(e) => setChamp(e.target.value as ChampModifiable)}>
            {entrees(CHAMPS_MODIFIABLES).map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        <label className={styles.champ} key={champ}>
          <span>
            Nouvelle valeur <em>obligatoire</em>
          </span>
          {reponses ? (
            <select name="nouvelleValeur" defaultValue="">
              <option value="">Choisir…</option>
              {reponses.map((r) => (
                <option key={r.valeur} value={r.valeur}>
                  {r.libelle}
                </option>
              ))}
            </select>
          ) : champ === "TITRE" ? (
            <input type="text" name="nouvelleValeur" maxLength={150} defaultValue={incident.titre} />
          ) : (
            <textarea
              name="nouvelleValeur"
              rows={4}
              maxLength={5000}
              defaultValue={champ === "DESCRIPTION" ? incident.description : (incident.elementsTechniques ?? "")}
            />
          )}
        </label>
        <label className={styles.champ}>
          <span>
            Justification <em>obligatoire</em>
          </span>
          <textarea name="justification" rows={2} maxLength={1000} />
        </label>
      </form>
    </Modale>
  );
}

// ---------------------------------------------------------------------------------------------------------------
// E08 — Décision (analyste assigné ou Responsable)

interface PropsDecision extends Commun {
  incidentId: string;
  demande: DemandeDto;
  onFait: (texte: string) => void;
}

export function FenetreDecision({ incidentId, demande, ouverte, onFermer, onFait }: PropsDecision) {
  const { enCours, erreur, envoyer, effacer } = useEnvoi();
  const [motif, setMotif] = useState("");
  const [motifManquant, setMotifManquant] = useState(false);
  const base = chemin(incidentId, `demandes/${encodeURIComponent(demande.id)}`);

  function accepter() {
    void envoyer(() => appelerApi("POST", `${base}/acceptation`), () => onFait("Modification acceptée."));
  }

  function refuser() {
    if (!motif.trim()) {
      setMotifManquant(true); // le serveur l'exige aussi (RG-14)
      return;
    }
    setMotifManquant(false);
    void envoyer(() => appelerApi("POST", `${base}/refus`, { motif: motif.trim() }), () => onFait("Modification refusée."));
  }

  return (
    <Modale
      titre="Demande de modification"
      ouverte={ouverte}
      onFermer={() => {
        effacer();
        onFermer();
      }}
      large
      actions={
        <>
          <Bouton onClick={refuser} disabled={enCours}>
            Refuser
          </Bouton>
          <Bouton variante="primaire" onClick={accepter} disabled={enCours}>
            Accepter
          </Bouton>
        </>
      }
    >
      {erreur !== null && <Erreur erreur={erreur} />}
      <p className="sec">
        Demandée par <b>{demande.demandeur.nomComplet}</b> le <code>{dateComplete(demande.dateDemande)}</code>. Information :{" "}
        <b>{CHAMPS_MODIFIABLES[demande.champ]}</b>.
      </p>
      <div className={styles.comparaison}>
        <div>
          <h3>Valeur actuelle</h3>
          <p>{valeurLisible(demande.champ, demande.ancienneValeur)}</p>
        </div>
        <div>
          <h3>Valeur demandée</h3>
          <p>{valeurLisible(demande.champ, demande.nouvelleValeur)}</p>
        </div>
      </div>
      <p>
        <b>Justification :</b> {demande.justification}
      </p>
      <label className={styles.champ}>
        <span>Motif</span>
        <textarea
          rows={2}
          value={motif}
          onChange={(e) => setMotif(e.target.value)}
          maxLength={1000}
          placeholder="Obligatoire pour un refus. Il sera visible par le déclarant."
          aria-invalid={motifManquant ? true : undefined}
        />
        {motifManquant && <small className={styles.erreur}>Le motif est obligatoire pour refuser.</small>}
      </label>
      <p className="sec">L’ancienne valeur restera visible dans l’activité.</p>
    </Modale>
  );
}
