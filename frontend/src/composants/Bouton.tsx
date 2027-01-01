import Link from "next/link";
import styles from "./Bouton.module.css";

type Variante = "primaire" | "secondaire" | "fantome";

interface Commun {
  variante?: Variante;
  /** Pleine largeur (formulaires centrés). */
  plein?: boolean;
  /** Petit bouton texte, couleur accent (en ligne dans un tableau). */
  petit?: boolean;
  children: React.ReactNode;
  className?: string;
}

type PropsBouton = Commun & Omit<React.ButtonHTMLAttributes<HTMLButtonElement>, "className"> & { href?: undefined };
type PropsLien = Commun & { href: string; "aria-label"?: string };

function classes({ variante = "secondaire", plein, petit, className }: Commun) {
  return [styles.bouton, styles[variante], plein && styles.plein, petit && styles.petit, className]
    .filter(Boolean)
    .join(" ");
}

/** Bouton d'action, ou lien présenté comme un bouton quand `href` est donné. */
export function Bouton(props: PropsBouton | PropsLien) {
  if (props.href !== undefined) {
    const { href, children, variante, plein, petit, className, ...reste } = props;
    return (
      <Link href={href} className={classes({ variante, plein, petit, className, children })} {...reste}>
        {children}
      </Link>
    );
  }
  const { children, variante, plein, petit, className, type = "button", ...reste } = props;
  return (
    <button type={type} className={classes({ variante, plein, petit, className, children })} {...reste}>
      {children}
    </button>
  );
}
