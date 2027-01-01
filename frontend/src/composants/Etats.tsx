import type { Icon } from "@phosphor-icons/react";
import { ErreurApi } from "@/api/client";
import { Bandeau } from "./Bandeau";
import styles from "./Etats.module.css";

/** Lignes grises à la place du contenu (DESIGN.md § 7). */
export function Chargement() {
  return (
    <div className={styles.chargement} aria-busy="true" aria-label="Chargement">
      <span />
      <span />
      <span />
    </div>
  );
}

/** État vide : une phrase et, si possible, une action. */
export function Vide({ Icone, texte, action }: { Icone?: Icon; texte: string; action?: React.ReactNode }) {
  return (
    <div className={styles.vide}>
      {Icone && <Icone size={32} color="var(--text-secondary)" aria-hidden="true" />}
      <p>{texte}</p>
      {action}
    </div>
  );
}

/** Ce qui s'est passé et quoi faire, sans détail technique (ES-13). */
export function Erreur({ erreur }: { erreur: unknown }) {
  const message =
    erreur instanceof ErreurApi && erreur.statut !== 500
      ? erreur.detail
      : "Une erreur est survenue. Réessayez dans un instant.";
  return (
    <Bandeau type="erreur">
      <b>{message}</b>
    </Bandeau>
  );
}
