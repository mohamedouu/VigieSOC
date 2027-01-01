"use client";

import { createContext, Suspense, useContext, useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { Scroll, SignOut, Siren, SquaresFour, User, UsersThree, type Icon } from "@phosphor-icons/react";
import { appelerApi, ErreurApi } from "@/api/client";
import type { CodeRole, MoiDto } from "@/api/types";
import { Chargement } from "./Etats";
import { initiales } from "./format";
import { Marque } from "./Marque";
import styles from "./Coquille.module.css";

interface Entree {
  libelle: string;
  href: string;
  Icone: Icon;
}

const TABLEAU_DE_BORD: Entree = { libelle: "Tableau de bord", href: "/", Icone: SquaresFour };
const INCIDENTS: Entree = { libelle: "Incidents", href: "/incidents", Icone: Siren };
/** Pour l'analyste : les incidents qui lui sont assignés. */
const MES_INCIDENTS: Entree = { libelle: "Mes incidents", href: "/incidents?assigneAMoi=1", Icone: User };
/** Pour le déclarant : la liste ne contient déjà que ses incidents (RG-05, filtre du serveur). */
const MES_DECLARATIONS: Entree = { libelle: "Mes incidents", href: "/incidents", Icone: User };
const UTILISATEURS: Entree = { libelle: "Utilisateurs", href: "/utilisateurs", Icone: UsersThree };
const AUDIT: Entree = { libelle: "Journal d’audit", href: "/audit", Icone: Scroll };

/** Menu par rôle (DESIGN.md § 4) : seulement la navigation ; les droits sont vérifiés par le serveur à chaque appel. */
const MENUS: Record<CodeRole, Entree[]> = {
  DECLARANT: [TABLEAU_DE_BORD, MES_DECLARATIONS],
  ANALYSTE: [TABLEAU_DE_BORD, INCIDENTS, MES_INCIDENTS],
  RESPONSABLE: [TABLEAU_DE_BORD, INCIDENTS],
  ADMINISTRATEUR: [TABLEAU_DE_BORD, UTILISATEURS],
  AUDITEUR: [TABLEAU_DE_BORD, AUDIT],
};

const MoiContexte = createContext<MoiDto | null>(null);

/** La personne connectée, disponible dans toutes les pages de l'application. */
export function useMoi(): MoiDto {
  const moi = useContext(MoiContexte);
  if (!moi) {
    throw new Error("useMoi s'utilise dans la coquille de l'application.");
  }
  return moi;
}

/** Barre latérale et zone de contenu. Sans session valable, renvoie à la connexion. */
export function Coquille({ children }: { children: React.ReactNode }) {
  const [moi, setMoi] = useState<MoiDto | null>(null);
  const routeur = useRouter();

  useEffect(() => {
    let actif = true;
    appelerApi<MoiDto>("GET", "/api/auth/moi", undefined, { rediriger401: false })
      .then((m) => {
        if (actif) setMoi(m);
      })
      .catch((e: unknown) => {
        if (e instanceof ErreurApi && e.statut === 401) {
          routeur.replace("/connexion");
        }
      });
    return () => {
      actif = false;
    };
  }, [routeur]);

  async function seDeconnecter() {
    try {
      await appelerApi("POST", "/api/auth/deconnexion", undefined, { rediriger401: false });
    } finally {
      routeur.replace("/connexion");
    }
  }

  return (
    <div className={styles.app}>
      <aside>
        <Marque />
        {moi && (
          <>
            <Suspense>
              <Navigation entrees={MENUS[moi.role]} />
            </Suspense>
            <div className={styles.moi}>
              <span className={styles.avatar} aria-hidden="true">
                {initiales(moi.nomComplet)}
              </span>
              <div>
                <b>{moi.nomComplet}</b>
                <small>{moi.libelleRole}</small>
              </div>
              <button type="button" onClick={seDeconnecter} aria-label="Se déconnecter" title="Se déconnecter">
                <SignOut size={16} aria-hidden="true" />
              </button>
            </div>
          </>
        )}
      </aside>
      <main>{moi ? <MoiContexte.Provider value={moi}>{children}</MoiContexte.Provider> : <Chargement />}</main>
    </div>
  );
}

function Navigation({ entrees }: { entrees: Entree[] }) {
  const chemin = usePathname();
  const parametres = useSearchParams();
  const mesIncidents = parametres.get("assigneAMoi") === "1";

  function estActive(href: string) {
    if (href === "/") return chemin === "/";
    const [base, requete] = href.split("?");
    const dansLaSection = chemin === base || chemin.startsWith(base + "/");
    return dansLaSection && (requete ? mesIncidents : !mesIncidents);
  }

  return (
    <nav aria-label="Menu principal">
      {entrees.map(({ libelle, href, Icone }) => (
        <Link key={href} href={href} aria-current={estActive(href) ? "page" : undefined}>
          <Icone size={16} aria-hidden="true" />
          <span>{libelle}</span>
        </Link>
      ))}
    </nav>
  );
}
