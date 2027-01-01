import { CheckCircle, Info, Warning, WarningOctagon } from "@phosphor-icons/react/dist/ssr";
import styles from "./Bandeau.module.css";

type Type = "erreur" | "succes" | "avertissement" | "info";

const ICONES = {
  erreur: { Icone: WarningOctagon, couleur: "var(--danger)" },
  succes: { Icone: CheckCircle, couleur: "var(--success)" },
  avertissement: { Icone: Warning, couleur: "var(--warning)" },
  info: { Icone: Info, couleur: "var(--accent)" },
} as const;

/** Message en bandeau : erreur, succès, avertissement ou information. Le texte reste court et sans détail technique. */
export function Bandeau({ type, children }: { type: Type; children: React.ReactNode }) {
  const { Icone, couleur } = ICONES[type];
  return (
    <div className={`${styles.bandeau} ${styles[type]}`} role={type === "erreur" ? "alert" : "status"}>
      <Icone size={16} weight="fill" color={couleur} aria-hidden="true" />
      <div>{children}</div>
    </div>
  );
}
