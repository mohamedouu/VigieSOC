import { Marque } from "./Marque";
import styles from "./PageCentree.module.css";

/** Gabarit des pages sans barre latérale (connexion, double authentification, session expirée). */
export function PageCentree({ large = false, children }: { large?: boolean; children: React.ReactNode }) {
  return (
    <div className={styles.centre}>
      <div className={large ? `${styles.boite} ${styles.large}` : styles.boite}>
        <Marque grande />
        {children}
      </div>
    </div>
  );
}
