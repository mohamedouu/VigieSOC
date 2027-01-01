import { LockSimple } from "@phosphor-icons/react/dist/ssr";
import { Bouton } from "./Bouton";
import styles from "./PageIndisponible.module.css";

/** Page introuvable ou accès refusé : le même message dans les deux cas, pour ne rien révéler (ES-13). */
export function PageIndisponible() {
  return (
    <div className={styles.vide}>
      <LockSimple size={32} color="var(--text-secondary)" aria-hidden="true" />
      <h1>Page indisponible</h1>
      <p>Cette page n’existe pas ou vous n’y avez pas accès.</p>
      <Bouton href="/incidents">Revenir aux incidents</Bouton>
    </div>
  );
}
