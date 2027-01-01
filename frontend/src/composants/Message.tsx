"use client";

import { useEffect } from "react";
import { CheckCircle } from "@phosphor-icons/react";
import styles from "./Message.module.css";

const DUREE_MS = 5000;

/** Message de succès, court, en bas de l'écran (DESIGN.md § 7) ; disparaît seul. */
export function Message({ texte, onFermer }: { texte: string; onFermer: () => void }) {
  useEffect(() => {
    const minuterie = setTimeout(onFermer, DUREE_MS);
    return () => clearTimeout(minuterie);
  }, [texte, onFermer]);

  return (
    <div className={styles.message} role="status">
      <CheckCircle size={16} weight="fill" color="var(--success)" aria-hidden="true" />
      {texte}
    </div>
  );
}
