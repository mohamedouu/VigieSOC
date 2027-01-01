"use client";

import {
  CellSignalFull,
  CellSignalLow,
  CellSignalMedium,
  CheckCircle,
  Circle,
  CircleDashed,
  CircleHalf,
  Info,
  LockSimple,
  UserCircle,
  WarningOctagon,
  XCircle,
  type Icon,
  type IconWeight,
} from "@phosphor-icons/react";
import { CLASSIFICATIONS, GRAVITES, STATUTS } from "@/api/libelles";
import type { Gravite as CodeGravite, NiveauClassification, PersonneDto, StatutIncident } from "@/api/types";
import { initiales } from "./format";
import styles from "./Etiquettes.module.css";

interface Apparence {
  Icone: Icon;
  couleur: string;
  poids: IconWeight;
}

/** DESIGN.md § 3 : une icône et une couleur par gravité et par statut. */
const APPARENCE_GRAVITE: Record<CodeGravite, Apparence> = {
  CRITIQUE: { Icone: WarningOctagon, couleur: "#dc2626", poids: "fill" },
  ELEVEE: { Icone: CellSignalFull, couleur: "#ea580c", poids: "bold" },
  MOYENNE: { Icone: CellSignalMedium, couleur: "#b45309", poids: "bold" },
  FAIBLE: { Icone: CellSignalLow, couleur: "#71717a", poids: "bold" },
  INFO: { Icone: Info, couleur: "#71717a", poids: "regular" },
};

const APPARENCE_STATUT: Record<StatutIncident, Apparence> = {
  NOUVEAU: { Icone: CircleDashed, couleur: "#71717a", poids: "regular" },
  QUALIFIE: { Icone: Circle, couleur: "#52525b", poids: "regular" },
  ASSIGNE: { Icone: UserCircle, couleur: "#1f4e8c", poids: "regular" },
  EN_COURS: { Icone: CircleHalf, couleur: "#b45309", poids: "fill" },
  RESOLU: { Icone: CheckCircle, couleur: "#15803d", poids: "fill" },
  CLOTURE: { Icone: CheckCircle, couleur: "#71717a", poids: "fill" },
  REJETE: { Icone: XCircle, couleur: "#71717a", poids: "fill" },
};

export function Gravite({ valeur }: { valeur: CodeGravite | null | undefined }) {
  if (!valeur) {
    return <span className={`${styles.etiquette} mut`}>À qualifier</span>;
  }
  const { Icone, couleur, poids } = APPARENCE_GRAVITE[valeur];
  return (
    <span className={styles.etiquette}>
      <Icone size={16} color={couleur} weight={poids} aria-hidden="true" />
      {GRAVITES[valeur]}
    </span>
  );
}

export function Statut({ valeur }: { valeur: StatutIncident }) {
  const { Icone, couleur, poids } = APPARENCE_STATUT[valeur];
  return (
    <span className={styles.etiquette}>
      <Icone size={16} color={couleur} weight={poids} aria-hidden="true" />
      {STATUTS[valeur]}
    </span>
  );
}

/** Cadenas et mot en capitales, sans couleur, pour ne pas la confondre avec la gravité. */
export function Classification({ valeur }: { valeur: NiveauClassification }) {
  const classe =
    valeur === "SECRET" ? styles.secret : valeur === "CONFIDENTIEL" ? styles.confidentiel : styles.classification;
  return (
    <span className={`${styles.classification} ${classe}`}>
      <LockSimple size={12} aria-hidden="true" />
      {CLASSIFICATIONS[valeur].toUpperCase()}
    </span>
  );
}

export function Avatar({ nom }: { nom: string }) {
  return (
    <span className={styles.avatar} aria-hidden="true">
      {initiales(nom)}
    </span>
  );
}

/** Une personne avec ses initiales ; « Non assigné » quand il n'y en a pas. */
export function Personne({ valeur, vide = "Non assigné" }: { valeur: PersonneDto | null | undefined; vide?: string }) {
  if (!valeur) {
    return <span className="mut">{vide}</span>;
  }
  return (
    <span className={styles.etiquette}>
      <Avatar nom={valeur.nomComplet} />
      {valeur.nomComplet}
    </span>
  );
}
