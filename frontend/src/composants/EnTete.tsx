import styles from "./EnTete.module.css";

interface Props {
  /** Fil d'Ariane, au-dessus du titre. */
  filAriane?: React.ReactNode;
  titre: React.ReactNode;
  /** Nombre affiché à côté du titre (liste). */
  compte?: number;
  /** Action principale, à droite. */
  actions?: React.ReactNode;
}

/** En-tête de page : fil d'Ariane, titre, action principale à droite (DESIGN.md § 4). */
export function EnTete({ filAriane, titre, compte, actions }: Props) {
  return (
    <header className={styles.entete}>
      <div>
        {filAriane && <div className={styles.filAriane}>{filAriane}</div>}
        <h1>
          {titre}
          {compte !== undefined && <span className={styles.compte}>{compte}</span>}
        </h1>
      </div>
      {actions && <div className={styles.actions}>{actions}</div>}
    </header>
  );
}
