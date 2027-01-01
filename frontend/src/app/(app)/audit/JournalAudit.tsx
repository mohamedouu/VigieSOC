"use client";

import { useEffect, useState } from "react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { CheckCircle, Prohibit, ShieldCheck, XCircle } from "@phosphor-icons/react";
import { appelerApi } from "@/api/client";
import { ACTIONS_AUDIT, entrees, RESULTATS_AUDIT } from "@/api/libelles";
import type { EvenementAudit, PageDto, ResultatAudit, VerificationJournalDto } from "@/api/types";
import { Bandeau } from "@/composants/Bandeau";
import { Bouton } from "@/composants/Bouton";
import { EnTete } from "@/composants/EnTete";
import { Chargement, Erreur, Vide } from "@/composants/Etats";
import { Filtres, Selection } from "@/composants/Filtres";
import { dateComplete, dateSecondes } from "@/composants/format";
import { Pagination } from "@/composants/Pagination";
import tableau from "@/composants/Tableau.module.css";
import styles from "./JournalAudit.module.css";

const TAILLE = 20;
const PERIODES = { "1": "aujourd’hui", "7": "7 derniers jours", "30": "30 derniers jours" } as const;
type Periode = keyof typeof PERIODES;

const RESULTAT = {
  SUCCES: { Icone: CheckCircle, couleur: "var(--success)", poids: "fill" },
  REFUS: { Icone: Prohibit, couleur: "var(--text-secondary)", poids: "regular" },
  ECHEC: { Icone: XCircle, couleur: "var(--danger)", poids: "fill" },
} as const;

/** Début de la période, en UTC, pour le paramètre `debut` de l'API. */
function debutDe(periode: Periode): string {
  const d = new Date();
  d.setHours(0, 0, 0, 0);
  d.setDate(d.getDate() - (Number(periode) - 1));
  return d.toISOString();
}

/** E10 : journal d'audit paginé, filtres de l'API, vérification de la chaîne d'empreintes. */
export function JournalAudit() {
  const routeur = useRouter();
  const chemin = usePathname();
  const parametres = useSearchParams();
  const [resultat, setResultat] = useState<{ requete: string; page?: PageDto<EvenementAudit>; erreur?: unknown }>();
  const [verification, setVerification] = useState<{ resultat?: VerificationJournalDto; date?: string; erreur?: unknown; enCours: boolean }>({
    enCours: false,
  });

  const requete = parametres.toString();
  const page = resultat?.requete === requete ? resultat.page : undefined;
  const erreur = resultat?.requete === requete ? resultat.erreur : undefined;
  const numeroPage = Number(parametres.get("page") ?? 0);
  const periode = parametres.get("periode") as Periode | null;
  const filtresActifs = ["action", "resultat", "acteur", "periode"].some((f) => parametres.get(f));

  useEffect(() => {
    const p = new URLSearchParams(requete);
    const periode = p.get("periode") as Periode | null;
    p.delete("periode");
    if (periode && periode in PERIODES) p.set("debut", debutDe(periode));
    p.set("taille", String(TAILLE));
    appelerApi<PageDto<EvenementAudit>>("GET", `/api/audit?${p}`)
      .then((page) => setResultat({ requete, page }))
      .catch((erreur: unknown) => setResultat({ requete, erreur }));
  }, [requete]);

  function modifier(changements: Record<string, string | null>) {
    const p = new URLSearchParams(requete);
    for (const [cle, valeur] of Object.entries(changements)) {
      if (valeur) p.set(cle, valeur);
      else p.delete(cle);
    }
    if (!("page" in changements)) p.delete("page");
    const texte = p.toString();
    routeur.replace(texte ? `${chemin}?${texte}` : chemin);
  }

  function verifier() {
    setVerification({ enCours: true });
    appelerApi<VerificationJournalDto>("POST", "/api/audit/verification")
      .then((resultat) => setVerification({ resultat, date: new Date().toISOString(), enCours: false }))
      .catch((erreur: unknown) => setVerification({ erreur, enCours: false }));
  }

  const ligneAlteree = verification.resultat?.premiereLigneAlteree;

  return (
    <>
      <EnTete
        titre="Journal d’audit"
        compte={page?.total}
        actions={
          <Bouton variante="primaire" onClick={verifier} disabled={verification.enCours}>
            <ShieldCheck size={16} aria-hidden="true" />
            Vérifier l’intégrité
          </Bouton>
        }
      />

      {verification.erreur !== undefined && <Erreur erreur={verification.erreur} />}
      {verification.resultat && verification.date && (
        verification.resultat.intact ? (
          <Bandeau type="succes">
            <b>Journal intègre.</b> {verification.resultat.lignesVerifiees.toLocaleString("fr-FR")} lignes vérifiées le{" "}
            <code>{dateComplete(verification.date)}</code>.
          </Bandeau>
        ) : (
          <Bandeau type="erreur">
            <b>Altération détectée à la ligne {ligneAlteree}.</b> Son empreinte ne correspond plus à son contenu. Prévenez
            le Responsable SOC et conservez une copie du journal.
          </Bandeau>
        )
      )}

      <Filtres
        recherche={{
          valeur: parametres.get("acteur") ?? "",
          onChange: (v) => modifier({ acteur: v }),
          indication: "Identifiant d’un utilisateur",
        }}
      >
        <Selection
          libelle="Action"
          tous="Action : toutes"
          valeur={(parametres.get("action") ?? "") as (typeof ACTIONS_AUDIT)[number] | ""}
          options={ACTIONS_AUDIT.map((a) => [a, a])}
          onChange={(v) => modifier({ action: v })}
        />
        <Selection
          libelle="Résultat"
          tous="Résultat : tous"
          valeur={(parametres.get("resultat") ?? "") as ResultatAudit | ""}
          options={entrees(RESULTATS_AUDIT)}
          onChange={(v) => modifier({ resultat: v })}
        />
        <Selection
          libelle="Période"
          tous="Période : toute"
          valeur={periode && periode in PERIODES ? periode : ""}
          options={entrees(PERIODES).map(([v, l]) => [v, `Période : ${l}`])}
          onChange={(v) => modifier({ periode: v })}
        />
      </Filtres>

      {erreur !== undefined && <Erreur erreur={erreur} />}
      {!page && erreur === undefined && <Chargement />}
      {page && page.contenu.length === 0 && (
        <Vide
          texte={filtresActifs ? "Aucune ligne ne correspond à ces filtres." : "Le journal est vide."}
          action={
            filtresActifs ? (
              <Bouton onClick={() => modifier({ action: null, resultat: null, acteur: null, periode: null })}>
                Effacer les filtres
              </Bouton>
            ) : undefined
          }
        />
      )}
      {page && page.contenu.length > 0 && (
        <>
          <table className={tableau.tableau}>
            <thead>
              <tr>
                <th scope="col">N°</th>
                <th scope="col">Date et heure</th>
                <th scope="col">Utilisateur</th>
                <th scope="col">Action</th>
                <th scope="col">Ressource</th>
                <th scope="col">Résultat</th>
                <th scope="col">Empreinte SHA-256</th>
              </tr>
            </thead>
            <tbody>
              {page.contenu.map((e) => {
                const { Icone, couleur, poids } = RESULTAT[e.resultat];
                return (
                  <tr key={e.numero} className={e.numero === ligneAlteree ? tableau.alerte : undefined}>
                    <td className="mono sec">{e.numero}</td>
                    <td className="mono">{dateSecondes(e.horodatage)}</td>
                    <td className="mono">{e.acteur ?? "—"}</td>
                    <td className="mono">{e.action}</td>
                    <td className="mono">{e.ressource ?? "—"}</td>
                    <td>
                      <span className={styles.resultat}>
                        <Icone size={16} color={couleur} weight={poids} aria-hidden="true" />
                        {RESULTATS_AUDIT[e.resultat]}
                      </span>
                    </td>
                    <td className="mono sec">
                      <abbr title={e.hash} className={styles.empreinte}>
                        {e.hash.slice(0, 16)}…
                      </abbr>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          <Pagination page={numeroPage} taille={TAILLE} total={page.total} onPage={(n) => modifier({ page: n ? String(n) : null })} />
        </>
      )}
    </>
  );
}
