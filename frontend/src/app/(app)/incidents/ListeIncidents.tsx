"use client";

import { useEffect, useState } from "react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { MagnifyingGlass, Plus } from "@phosphor-icons/react";
import { appelerApi } from "@/api/client";
import { CATEGORIES, CLASSIFICATIONS, entrees, GRAVITES, STATUTS } from "@/api/libelles";
import type {
  CategorieEnisa,
  Gravite,
  IncidentResumeDto,
  NiveauClassification,
  PageDto,
  StatutIncident,
  TriIncident,
} from "@/api/types";
import { Bouton } from "@/composants/Bouton";
import { useMoi } from "@/composants/Coquille";
import { EnTete } from "@/composants/EnTete";
import { Chargement, Erreur, Vide } from "@/composants/Etats";
import { Filtres, Selection } from "@/composants/Filtres";
import { Pagination } from "@/composants/Pagination";
import { TableauIncidents } from "@/composants/TableauIncidents";

const FILTRES = ["statut", "gravite", "classification", "categorie", "recherche"] as const;
const TAILLE = 15;

/** E04 : les critères vivent dans l'adresse, pour pouvoir recharger ou partager la page. */
export function ListeIncidents() {
  const moi = useMoi();
  const routeur = useRouter();
  const chemin = usePathname();
  const parametres = useSearchParams();
  // Le résultat garde la requête qui l'a produit : un changement de critère repasse aussitôt en chargement
  const [resultat, setResultat] = useState<{ requete: string; page?: PageDto<IncidentResumeDto>; erreur?: unknown }>();

  const requete = parametres.toString();
  const page = resultat?.requete === requete ? resultat.page : undefined;
  const erreur = resultat?.requete === requete ? resultat.erreur : undefined;
  const assigneAMoi = parametres.get("assigneAMoi") === "1";
  const numeroPage = Number(parametres.get("page") ?? 0);
  const tri = (parametres.get("tri") as TriIncident | null) ?? "DERNIERE_ACTIVITE";
  const croissant = parametres.get("croissant") === "1";
  const filtresActifs = FILTRES.some((f) => parametres.get(f));
  const declarant = moi.role === "DECLARANT";

  useEffect(() => {
    const p = new URLSearchParams(requete);
    p.set("taille", String(TAILLE));
    appelerApi<PageDto<IncidentResumeDto>>("GET", `/api/incidents?${p}`)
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

  function effacerFiltres() {
    modifier(Object.fromEntries(FILTRES.map((f) => [f, null])));
  }

  function trier(cle: TriIncident) {
    modifier({ tri: cle, croissant: cle === tri && !croissant ? "1" : null });
  }

  const declarer = moi.permissions.includes("INCIDENT_CREATE") && (
    <Bouton href="/incidents/nouveau" variante="primaire">
      <Plus size={16} aria-hidden="true" />
      Déclarer un incident
    </Bouton>
  );

  return (
    <>
      <EnTete titre={declarant || assigneAMoi ? "Mes incidents" : "Incidents"} compte={page?.total} actions={declarer} />
      <Filtres
        recherche={{
          valeur: parametres.get("recherche") ?? "",
          onChange: (valeur) => modifier({ recherche: valeur }),
          indication: "Rechercher un titre ou un identifiant",
        }}
      >
        <Selection<StatutIncident>
          libelle="Statut"
          tous="Statut : tous"
          valeur={(parametres.get("statut") as StatutIncident | null) ?? ""}
          options={entrees(STATUTS)}
          onChange={(v) => modifier({ statut: v })}
        />
        {!declarant && (
          <>
            <Selection<Gravite>
              libelle="Gravité"
              tous="Gravité : toutes"
              valeur={(parametres.get("gravite") as Gravite | null) ?? ""}
              options={entrees(GRAVITES)}
              onChange={(v) => modifier({ gravite: v })}
            />
            <Selection<NiveauClassification>
              libelle="Classification"
              tous="Classification : toutes"
              valeur={(parametres.get("classification") as NiveauClassification | null) ?? ""}
              options={entrees(CLASSIFICATIONS)}
              onChange={(v) => modifier({ classification: v })}
            />
            <Selection<CategorieEnisa>
              libelle="Catégorie"
              tous="Catégorie : toutes"
              valeur={(parametres.get("categorie") as CategorieEnisa | null) ?? ""}
              options={entrees(CATEGORIES)}
              onChange={(v) => modifier({ categorie: v })}
            />
          </>
        )}
      </Filtres>

      {erreur && <Erreur erreur={erreur} />}
      {!page && !erreur && <Chargement />}
      {page && page.total === 0 && filtresActifs && (
        <Vide
          Icone={MagnifyingGlass}
          texte="Aucun incident ne correspond à ces filtres."
          action={<Bouton onClick={effacerFiltres}>Effacer les filtres</Bouton>}
        />
      )}
      {page && page.total === 0 && !filtresActifs && (
        <Vide texte={assigneAMoi ? "Aucun incident ne vous est assigné." : "Aucun incident pour le moment."} action={declarer} />
      )}
      {page && page.total > 0 && (
        <>
          <TableauIncidents
            incidents={page.contenu}
            avecAnalyse={!declarant}
            avecClassification
            tri={{ cle: tri, croissant, onChange: trier }}
          />
          <Pagination page={numeroPage} taille={TAILLE} total={page.total} onPage={(n) => modifier({ page: n ? String(n) : null })} />
        </>
      )}
    </>
  );
}
