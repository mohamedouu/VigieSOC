"use client";

import { useEffect, useId, useRef } from "react";
import { X } from "@phosphor-icons/react";
import styles from "./Fenetre.module.css";

interface Props {
  titre: string;
  ouverte: boolean;
  onFermer: () => void;
  /** Boutons du pied de fenêtre. */
  actions?: React.ReactNode;
  large?: boolean;
  children: React.ReactNode;
}

/**
 * Fenêtre modale sur l'élément natif <dialog> : le navigateur garde le focus dedans, Échap la ferme,
 * et le reste de la page est inerte (aria-modal implicite).
 */
export function Fenetre({ titre, ouverte, onFermer, actions, large = false, children }: Props) {
  const ref = useRef<HTMLDialogElement>(null);
  const idTitre = useId();

  useEffect(() => {
    const dialogue = ref.current;
    if (!dialogue) return;
    if (ouverte && !dialogue.open) {
      dialogue.showModal();
    } else if (!ouverte && dialogue.open) {
      dialogue.close();
    }
  }, [ouverte]);

  return (
    <dialog
      ref={ref}
      className={large ? `${styles.fenetre} ${styles.large}` : styles.fenetre}
      aria-labelledby={idTitre}
      onCancel={(e) => {
        e.preventDefault();
        onFermer();
      }}
      onClose={onFermer}
    >
      {ouverte && (
        <>
          <header>
            <h2 id={idTitre}>{titre}</h2>
            <button type="button" onClick={onFermer} aria-label="Fermer la fenêtre">
              <X size={16} aria-hidden="true" />
            </button>
          </header>
          <div className={styles.corps}>{children}</div>
          {actions && <footer>{actions}</footer>}
        </>
      )}
    </dialog>
  );
}
