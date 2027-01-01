import { ShieldCheck } from "@phosphor-icons/react/dist/ssr";
import styles from "./Marque.module.css";

/** Nom du produit avec son icône : en haut de la barre latérale, ou en grand sur les pages centrées. */
export function Marque({ grande = false }: { grande?: boolean }) {
  const taille = grande ? 24 : 20;
  return (
    <div className={grande ? `${styles.marque} ${styles.grande}` : styles.marque}>
      <ShieldCheck size={taille} weight="fill" color="var(--accent)" aria-hidden="true" />
      VigieSOC
    </div>
  );
}
