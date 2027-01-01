import { useId } from "react";
import styles from "./Champ.module.css";

interface Props extends Omit<React.InputHTMLAttributes<HTMLInputElement>, "id" | "className"> {
  libelle: string;
  /** Mention à droite du libellé, par exemple « facultatif ». */
  mention?: string;
  /** Aide sous le champ. */
  aide?: string;
  /** Erreur écrite sous le champ ; le champ est marqué invalide. */
  erreur?: string;
  mono?: boolean;
}

/** Un champ de formulaire avec son libellé, son aide et son erreur, tous reliés pour les lecteurs d'écran. */
export function Champ({ libelle, mention, aide, erreur, mono, ...input }: Props) {
  const id = useId();
  const description = [aide && `${id}-aide`, erreur && `${id}-erreur`].filter(Boolean).join(" ") || undefined;
  return (
    <div className={styles.champ}>
      <label htmlFor={id}>
        {libelle}
        {mention && <em>{mention}</em>}
      </label>
      <input
        id={id}
        className={mono ? "mono" : undefined}
        aria-invalid={erreur ? true : undefined}
        aria-describedby={description}
        {...input}
      />
      {aide && <small id={`${id}-aide`}>{aide}</small>}
      {erreur && (
        <small id={`${id}-erreur`} className={styles.erreur}>
          {erreur}
        </small>
      )}
    </div>
  );
}
