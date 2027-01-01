"use client";

import Link from "next/link";
import { CaretDown, CaretUp } from "@phosphor-icons/react";
import type { IncidentResumeDto, TriIncident } from "@/api/types";
import { Classification, Gravite, Personne, Statut } from "./Etiquettes";
import { dateComplete, dateRelative } from "./format";
import styles from "./Tableau.module.css";

export interface Tri {
  cle: TriIncident;
  croissant: boolean;
  onChange: (cle: TriIncident) => void;
}

interface Props {
  incidents: IncidentResumeDto[];
  /** Colonnes de l'analyse du SOC : gravité, classification, analyste. Un déclarant ne les voit pas (RG-05). */
  avecAnalyse: boolean;
  avecClassification?: boolean;
  tri?: Tri;
}

/** Le tableau des incidents, partagé par le tableau de bord et la liste. */
export function TableauIncidents({ incidents, avecAnalyse, avecClassification = false, tri }: Props) {
  function enTete(libelle: string, cle?: TriIncident, droite = false) {
    const actif = tri && cle && tri.cle === cle;
    const Caret = tri?.croissant ? CaretUp : CaretDown;
    return (
      <th
        scope="col"
        className={droite ? styles.droite : undefined}
        aria-sort={actif ? (tri.croissant ? "ascending" : "descending") : undefined}
      >
        {tri && cle ? (
          <button type="button" onClick={() => tri.onChange(cle)}>
            {libelle}
            {actif && <Caret size={12} aria-hidden="true" />}
          </button>
        ) : (
          libelle
        )}
      </th>
    );
  }

  return (
    <table className={styles.tableau}>
      <thead>
        <tr>
          {avecAnalyse && enTete("Gravité", "GRAVITE")}
          {enTete("Identifiant", "REFERENCE")}
          {enTete("Titre")}
          {avecAnalyse && avecClassification && enTete("Classification")}
          {enTete("Statut")}
          {avecAnalyse && enTete("Assigné à")}
          {enTete("Dernière activité", "DERNIERE_ACTIVITE", true)}
        </tr>
      </thead>
      <tbody>
        {incidents.map((incident) => (
          <tr key={incident.id}>
            {avecAnalyse && (
              <td>
                <Gravite valeur={incident.analyse?.gravite} />
              </td>
            )}
            <td className="mono sec">{incident.reference}</td>
            <td className={styles.titre}>
              <Link href={`/incidents/${incident.id}`}>{incident.titre}</Link>
            </td>
            {avecAnalyse && avecClassification && (
              <td>{incident.analyse && <Classification valeur={incident.analyse.classification} />}</td>
            )}
            <td>
              <Statut valeur={incident.statut} />
            </td>
            {avecAnalyse && (
              <td>
                <Personne valeur={incident.analyse?.analyste} />
              </td>
            )}
            <td className={`${styles.droite} sec`}>
              <time dateTime={incident.derniereActivite} title={dateComplete(incident.derniereActivite)}>
                {dateRelative(incident.derniereActivite)}
              </time>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
