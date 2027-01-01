"use client";

import { CaretLeft, CaretRight } from "@phosphor-icons/react";
import { Bouton } from "./Bouton";
import styles from "./Pagination.module.css";

interface Props {
  page: number;
  taille: number;
  total: number;
  onPage: (page: number) => void;
}

/** « 1–15 sur 47 » et les deux flèches. */
export function Pagination({ page, taille, total, onPage }: Props) {
  if (total === 0) return null;
  const premier = page * taille + 1;
  const dernier = Math.min(total, (page + 1) * taille);
  return (
    <nav className={styles.pagination} aria-label="Pagination">
      <span>
        {premier}–{dernier} sur {total}
      </span>
      <Bouton variante="fantome" aria-label="Page précédente" disabled={page === 0} onClick={() => onPage(page - 1)}>
        <CaretLeft size={16} aria-hidden="true" />
      </Bouton>
      <Bouton variante="fantome" aria-label="Page suivante" disabled={dernier >= total} onClick={() => onPage(page + 1)}>
        <CaretRight size={16} aria-hidden="true" />
      </Bouton>
    </nav>
  );
}
