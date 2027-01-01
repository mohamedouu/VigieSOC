"use client";

import { MagnifyingGlass } from "@phosphor-icons/react";
import styles from "./Filtres.module.css";

interface Props {
  recherche?: { valeur: string; onChange: (valeur: string) => void; indication: string };
  children?: React.ReactNode;
}

/** Barre de filtres : une recherche (appliquée à l'envoi) et des listes déroulantes. */
export function Filtres({ recherche, children }: Props) {
  return (
    <div className={styles.filtres}>
      {recherche && (
        <form
          className={styles.recherche}
          role="search"
          onSubmit={(e) => {
            e.preventDefault();
            recherche.onChange(String(new FormData(e.currentTarget).get("recherche") ?? "").trim());
          }}
        >
          <MagnifyingGlass size={16} color="var(--text-secondary)" aria-hidden="true" />
          <input
            name="recherche"
            type="search"
            aria-label="Rechercher"
            placeholder={recherche.indication}
            defaultValue={recherche.valeur}
            key={recherche.valeur}
            maxLength={100}
          />
        </form>
      )}
      {children}
    </div>
  );
}

interface PropsSelection<V extends string> {
  libelle: string;
  /** Texte de l'option « tous » : « Statut : tous ». */
  tous: string;
  valeur: V | "";
  options: [V, string][];
  onChange: (valeur: V | "") => void;
}

/** Une liste déroulante de filtre dont la première option efface le critère. */
export function Selection<V extends string>({ libelle, tous, valeur, options, onChange }: PropsSelection<V>) {
  return (
    <select aria-label={libelle} value={valeur} onChange={(e) => onChange(e.target.value as V | "")}>
      <option value="">{tous}</option>
      {options.map(([v, texte]) => (
        <option key={v} value={v}>
          {texte}
        </option>
      ))}
    </select>
  );
}
