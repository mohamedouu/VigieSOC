"use client";

import { CHAMPS_MODIFIABLES, STATUTS_DEMANDE, valeurLisible } from "@/api/libelles";
import type { DemandeDto } from "@/api/types";
import { Bouton } from "@/composants/Bouton";
import { dateComplete } from "@/composants/format";
import styles from "./Demandes.module.css";

interface Props {
  demandes: DemandeDto[];
  peutDecider: boolean;
  onTraiter: () => void;
}

/** Historique des demandes de modification ; le motif d'un refus est visible par le déclarant (RG-14). */
export function Demandes({ demandes, peutDecider, onTraiter }: Props) {
  return (
    <ul className={styles.liste}>
      {demandes.map((d) => (
        <li key={d.id} data-test="demande" data-statut={d.statut}>
          <div className={styles.entete}>
            <b>{CHAMPS_MODIFIABLES[d.champ]}</b>
            <span className={d.statut === "REFUSEE" ? styles.refusee : d.statut === "ACCEPTEE" ? styles.acceptee : styles.attente}>
              {STATUTS_DEMANDE[d.statut]}
            </span>
            <span className="sec">
              {d.demandeur.nomComplet}, <time dateTime={d.dateDemande}>{dateComplete(d.dateDemande)}</time>
            </span>
            {d.statut === "EN_ATTENTE" && peutDecider && (
              <Bouton petit onClick={onTraiter}>
                Traiter la demande
              </Bouton>
            )}
          </div>
          <p>
            <span className="sec">Valeur demandée :</span> {valeurLisible(d.champ, d.nouvelleValeur)}
          </p>
          <p>
            <span className="sec">Justification :</span> {d.justification}
          </p>
          {d.statut !== "EN_ATTENTE" && d.decideur && d.dateDecision && (
            <p className="sec">
              {d.statut === "ACCEPTEE" ? "Acceptée" : "Refusée"} par {d.decideur.nomComplet} le{" "}
              <time dateTime={d.dateDecision}>{dateComplete(d.dateDecision)}</time>
            </p>
          )}
          {d.motifRefus && (
            <p>
              <span className="sec">Motif du refus :</span> {d.motifRefus}
            </p>
          )}
        </li>
      ))}
    </ul>
  );
}
