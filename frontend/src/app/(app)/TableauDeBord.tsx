"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { appelerApi } from "@/api/client";
import { GRAVITES } from "@/api/libelles";
import type { Gravite as CodeGravite, IncidentsTableauDto, TableauDeBordDto } from "@/api/types";
import { useMoi } from "@/composants/Coquille";
import { EnTete } from "@/composants/EnTete";
import { Chargement, Erreur } from "@/composants/Etats";
import { Gravite } from "@/composants/Etiquettes";
import { dateRelative, duree, jourMois } from "@/composants/format";
import { TableauIncidents } from "@/composants/TableauIncidents";
import styles from "./TableauDeBord.module.css";

const GRAVITES_AFFICHEES: CodeGravite[] = ["CRITIQUE", "ELEVEE", "MOYENNE", "FAIBLE"];

/** E03 : chiffres selon le rôle (l'API ne renvoie que les blocs permis), puis la liste « À traiter ». */
export function TableauDeBord() {
  const moi = useMoi();
  const [donnees, setDonnees] = useState<TableauDeBordDto | null>(null);
  const [erreur, setErreur] = useState<unknown>(null);

  useEffect(() => {
    appelerApi<TableauDeBordDto>("GET", "/api/tableau-de-bord").then(setDonnees).catch(setErreur);
  }, []);

  const peut = (permission: string) => moi.permissions.includes(permission);

  return (
    <>
      <EnTete titre="Tableau de bord" />
      {erreur && <Erreur erreur={erreur} />}
      {!donnees && !erreur && <Chargement />}
      {donnees && (
        <>
          <div className={styles.chiffres}>
            {donnees.incidents && (
              <>
                <Chiffre
                  href="/incidents"
                  libelle={moi.role === "DECLARANT" ? "Mes incidents ouverts" : "Incidents ouverts"}
                  valeur={donnees.incidents.ouverts}
                  detail={pluriel(declaresAujourdhui(donnees.incidents), "déclaré") + " aujourd’hui"}
                />
                {peut("INCIDENT_ASSIGN") && (
                  <Chiffre
                    href="/incidents?statut=QUALIFIE"
                    libelle="À assigner"
                    valeur={donnees.incidents.aAssigner}
                    detail={
                      donnees.incidents.plusAncienAAssigner
                        ? `le plus ancien : ${dateRelative(donnees.incidents.plusAncienAAssigner).replace("il y a ", "")}`
                        : "aucun en attente"
                    }
                  />
                )}
                {peut("INCIDENT_CLOSE") && (
                  <Chiffre
                    href="/incidents?statut=RESOLU"
                    libelle="À clôturer"
                    valeur={donnees.incidents.aCloturer}
                    detail="résolus, en attente"
                  />
                )}
                <Chiffre
                  libelle="Délai moyen de résolution"
                  valeur={donnees.incidents.delaiMoyenMinutes === null ? "—" : duree(donnees.incidents.delaiMoyenMinutes)}
                  detail={
                    donnees.incidents.delaiMoyenSemainePrecedenteMinutes === null
                      ? "7 derniers jours"
                      : `semaine précédente : ${duree(donnees.incidents.delaiMoyenSemainePrecedenteMinutes)}`
                  }
                />
              </>
            )}
            {donnees.comptes && (
              <>
                <Chiffre href="/utilisateurs" libelle="Comptes actifs" valeur={donnees.comptes.ACTIF ?? 0} />
                <Chiffre
                  href="/utilisateurs?etat=VERROUILLE"
                  libelle="Comptes verrouillés"
                  valeur={donnees.comptes.VERROUILLE ?? 0}
                  detail="après des échecs répétés"
                />
                <Chiffre
                  href="/utilisateurs?etat=DESACTIVE"
                  libelle="Comptes désactivés"
                  valeur={donnees.comptes.DESACTIVE ?? 0}
                />
              </>
            )}
            {donnees.journal24h && (
              <>
                <Chiffre
                  href="/audit?resultat=REFUS"
                  libelle="Accès refusés"
                  valeur={donnees.journal24h.REFUS ?? 0}
                  detail="dernières 24 heures"
                />
                <Chiffre
                  href="/audit?resultat=ECHEC"
                  libelle="Échecs"
                  valeur={donnees.journal24h.ECHEC ?? 0}
                  detail="connexions et codes, 24 heures"
                />
              </>
            )}
          </div>

          {donnees.incidents && (
            <div className={styles.deux}>
              <section>
                <h2>Incidents déclarés, 7 derniers jours</h2>
                <ParJour jours={donnees.incidents.declaresParJour} />
              </section>
              {moi.role !== "DECLARANT" && (
                <section>
                  <h2>Incidents ouverts par gravité</h2>
                  <ParGravite comptes={donnees.incidents.ouvertsParGravite} />
                </section>
              )}
            </div>
          )}

          {donnees.incidents && moi.role !== "DECLARANT" && (
            <>
              <h2 className={styles.titreListe}>À traiter maintenant</h2>
              {donnees.incidents.aTraiter.length === 0 ? (
                <p className="sec">Rien n’attend votre action.</p>
              ) : (
                <TableauIncidents incidents={donnees.incidents.aTraiter} avecAnalyse />
              )}
            </>
          )}
        </>
      )}
    </>
  );
}

function pluriel(nombre: number, mot: string): string {
  return `${nombre} ${mot}${nombre > 1 ? "s" : ""}`;
}

function declaresAujourdhui(incidents: IncidentsTableauDto): number {
  return incidents.declaresParJour[incidents.declaresParJour.length - 1]?.nombre ?? 0;
}

function Chiffre({
  href,
  libelle,
  valeur,
  detail,
}: {
  href?: string;
  libelle: string;
  valeur: number | string;
  detail?: string;
}) {
  const contenu = (
    <>
      <span>{libelle}</span>
      <b>{valeur}</b>
      {detail && <small>{detail}</small>}
    </>
  );
  return href ? (
    <Link href={href} className={styles.chiffre}>
      {contenu}
    </Link>
  ) : (
    <div className={styles.chiffre}>{contenu}</div>
  );
}

const HAUTEUR = 150;
const LARGEUR_COLONNE = 48;

/** Histogramme en SVG : les dimensions sont des attributs, pas des styles en ligne (CSP). */
function ParJour({ jours }: { jours: { jour: string; nombre: number }[] }) {
  const maximum = Math.max(1, ...jours.map((j) => j.nombre));
  const description = jours.map((j) => `${jourMois(j.jour)} : ${j.nombre}`).join(", ");
  const largeur = jours.length * LARGEUR_COLONNE;
  return (
    <svg
      className={styles.barres}
      viewBox={`0 0 ${largeur} ${HAUTEUR + 40}`}
      width={largeur}
      height={HAUTEUR + 40}
      role="img"
      aria-label={`Incidents déclarés par jour : ${description}`}
    >
      {jours.map((j, i) => {
        const hauteur = Math.round((j.nombre / maximum) * (HAUTEUR - 24));
        const x = i * LARGEUR_COLONNE + 6;
        const dernier = i === jours.length - 1;
        return (
          <g key={j.jour}>
            <text x={x + 18} y={HAUTEUR - hauteur - 6} textAnchor="middle" className={styles.valeur}>
              {j.nombre}
            </text>
            <rect
              x={x}
              y={HAUTEUR - hauteur}
              width={36}
              height={hauteur}
              rx={2}
              fill={dernier ? "var(--accent)" : "var(--border-strong)"}
            />
            <text x={x + 18} y={HAUTEUR + 22} textAnchor="middle" className={styles.valeur}>
              {jourMois(j.jour)}
            </text>
          </g>
        );
      })}
      <line x1={0} y1={HAUTEUR + 4} x2={largeur} y2={HAUTEUR + 4} stroke="var(--border)" />
    </svg>
  );
}

function ParGravite({ comptes }: { comptes: Partial<Record<CodeGravite, number>> }) {
  const maximum = Math.max(1, ...GRAVITES_AFFICHEES.map((g) => comptes[g] ?? 0));
  return (
    <div className={styles.horizontales}>
      {GRAVITES_AFFICHEES.map((g) => {
        const nombre = comptes[g] ?? 0;
        return (
          <div key={g}>
            <Gravite valeur={g} />
            <svg height={8} width="100%" role="img" aria-label={`${GRAVITES[g]} : ${nombre}`}>
              <rect height={8} width={`${Math.round((nombre / maximum) * 100)}%`} rx={2} fill="#a1a1aa" />
            </svg>
            <b>{nombre}</b>
          </div>
        );
      })}
    </div>
  );
}
