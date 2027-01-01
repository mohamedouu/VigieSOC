import type {
  CategorieEnisa,
  ChampModifiable,
  CodeRole,
  EtatCompte,
  Gravite,
  ImpactFonctionnel,
  ImpactInformation,
  NiveauClassification,
  Recuperabilite,
  ResultatAudit,
  StatutDemande,
  StatutIncident,
} from "./types";

/** Libellés affichés pour chaque valeur de l'API (cahier des charges § 4.5). */

export const STATUTS: Record<StatutIncident, string> = {
  NOUVEAU: "Nouveau",
  QUALIFIE: "Qualifié",
  ASSIGNE: "Assigné",
  EN_COURS: "En cours",
  RESOLU: "Résolu",
  CLOTURE: "Clôturé",
  REJETE: "Rejeté",
};

export const GRAVITES: Record<Gravite, string> = {
  CRITIQUE: "Critique",
  ELEVEE: "Élevée",
  MOYENNE: "Moyenne",
  FAIBLE: "Faible",
  INFO: "Info",
};

export const CLASSIFICATIONS: Record<NiveauClassification, string> = {
  PUBLIC: "Public",
  INTERNE: "Interne",
  CONFIDENTIEL: "Confidentiel",
  SECRET: "Secret",
};

/** Classes ENISA (Reference Incident Classification Taxonomy). */
export const CATEGORIES: Record<CategorieEnisa, string> = {
  FRAUD: "Fraude",
  MALICIOUS_CODE: "Code malveillant",
  INTRUSIONS: "Intrusion",
  INTRUSION_ATTEMPTS: "Tentative d’intrusion",
  AVAILABILITY: "Disponibilité",
  INFORMATION_CONTENT_SECURITY: "Sécurité du contenu",
  INFORMATION_GATHERING: "Collecte d’informations",
  VULNERABLE: "Vulnérabilité",
  ABUSIVE_CONTENT: "Contenu abusif",
  OTHER: "Autre",
  TEST: "Exercice",
};

/** Question Q1 du déclarant : une réponse par classe ENISA, en mots simples (cahier des charges, tableau c). */
export const QUESTION_1: { valeur: CategorieEnisa; libelle: string }[] = [
  { valeur: "FRAUD", libelle: "E-mail, message ou faux site frauduleux" },
  { valeur: "MALICIOUS_CODE", libelle: "Virus, logiciel suspect, fichiers chiffrés" },
  { valeur: "INTRUSIONS", libelle: "Compte utilisé par quelqu’un d’autre, accès non autorisé" },
  { valeur: "INTRUSION_ATTEMPTS", libelle: "Nombreuses tentatives de connexion suspectes" },
  { valeur: "AVAILABILITY", libelle: "Service ou site inaccessible" },
  { valeur: "INFORMATION_CONTENT_SECURITY", libelle: "Données consultées ou modifiées sans autorisation" },
  { valeur: "INFORMATION_GATHERING", libelle: "Scan, collecte d’informations, appel suspect" },
  { valeur: "VULNERABLE", libelle: "Faille ou mauvaise configuration découverte" },
  { valeur: "ABUSIVE_CONTENT", libelle: "Spam ou contenu abusif" },
  { valeur: "OTHER", libelle: "Autre / je ne sais pas" },
];

/** Question Q2 : impact fonctionnel (CISA). */
export const QUESTION_2: { valeur: ImpactFonctionnel; libelle: string; detail?: string }[] = [
  { valeur: "AUCUN", libelle: "Oui" },
  { valeur: "FAIBLE", libelle: "Oui, mais avec une gêne" },
  { valeur: "IMPORTANT", libelle: "Difficilement", detail: "un service est fortement perturbé" },
  { valeur: "CRITIQUE", libelle: "Non", detail: "un service critique est arrêté" },
];

/** Question Q3 : impact sur l'information (CISA). */
export const QUESTION_3: { valeur: ImpactInformation; libelle: string; detail?: string }[] = [
  { valeur: "AUCUNE", libelle: "Non" },
  { valeur: "SUSPECTE", libelle: "Peut-être", detail: "ce n’est pas confirmé" },
  { valeur: "DONNEES_PERSONNELLES", libelle: "Oui, des données personnelles" },
  { valeur: "DONNEES_INTERNES_SENSIBLES", libelle: "Oui, des données internes sensibles" },
  { valeur: "IDENTIFIANTS_ADMIN", libelle: "Oui, des identifiants d’administration" },
  { valeur: "DESTRUCTION", libelle: "Oui, des données ont été détruites" },
];

export const IMPACTS_FONCTIONNELS: Record<ImpactFonctionnel, string> = {
  AUCUN: "Aucun",
  FAIBLE: "Faible",
  IMPORTANT: "Important",
  CRITIQUE: "Critique",
};

export const IMPACTS_INFORMATION: Record<ImpactInformation, string> = {
  AUCUNE: "Aucune",
  SUSPECTE: "Suspectée",
  DONNEES_PERSONNELLES: "Données personnelles",
  DONNEES_INTERNES_SENSIBLES: "Données internes sensibles",
  IDENTIFIANTS_ADMIN: "Identifiants d’administration",
  DESTRUCTION: "Destruction",
};

/** Entrées d'une énumération, dans l'ordre d'affichage. */
export function entrees<K extends string>(libelles: Record<K, string>): [K, string][] {
  return Object.entries(libelles) as [K, string][];
}

/** Question Q4, posée à l'analyste (CISA Recoverability). */
export const RECUPERABILITES: Record<Recuperabilite, string> = {
  REGULIERE: "Régulière : moyens existants",
  AVEC_RENFORT: "Avec renfort",
  ETENDUE: "Étendue : délai imprévisible, aide extérieure",
  IMPOSSIBLE: "Impossible",
};

/** Les informations qu'un déclarant peut demander à corriger (RG-11). */
export const CHAMPS_MODIFIABLES: Record<ChampModifiable, string> = {
  DESCRIPTION: "Description",
  TITRE: "Titre",
  NATURE_DECLAREE: "Nature de l’incident",
  ELEMENTS_TECHNIQUES: "Éléments techniques",
  IMPACT_FONCTIONNEL: "Impact sur le travail",
  IMPACT_INFORMATION: "Impact sur les données",
};

export const STATUTS_DEMANDE: Record<StatutDemande, string> = {
  EN_ATTENTE: "En attente",
  ACCEPTEE: "Acceptée",
  REFUSEE: "Refusée",
};

/** Les réponses possibles d'un champ « réponse à une question », ou null pour un texte libre. */
export function reponsesDe(champ: ChampModifiable): { valeur: string; libelle: string }[] | null {
  switch (champ) {
    case "NATURE_DECLAREE":
      return QUESTION_1;
    case "IMPACT_FONCTIONNEL":
      return QUESTION_2;
    case "IMPACT_INFORMATION":
      return QUESTION_3;
    default:
      return null;
  }
}

/** Texte affiché pour une valeur d'un champ modifiable : le libellé de la réponse, ou le texte tel quel. */
export function valeurLisible(champ: ChampModifiable, valeur: string | null | undefined): string {
  if (!valeur) return "—";
  const reponse = reponsesDe(champ)?.find((r) => r.valeur === valeur);
  return reponse ? reponse.libelle : valeur;
}

export const ROLES: Record<CodeRole, string> = {
  ANALYSTE: "Analyste SOC",
  DECLARANT: "Déclarant",
  RESPONSABLE: "Responsable SOC",
  ADMINISTRATEUR: "Administrateur",
  AUDITEUR: "Auditeur",
};

/** Les rôles qui lisent des incidents ont une habilitation ; l'Administrateur et l'Auditeur n'en ont pas. */
export function roleAvecHabilitation(role: CodeRole): boolean {
  return role !== "ADMINISTRATEUR" && role !== "AUDITEUR";
}

export const ETATS_COMPTE: Record<EtatCompte, string> = {
  ACTIF: "Actif",
  VERROUILLE: "Verrouillé",
  DESACTIVE: "Désactivé",
};

export const RESULTATS_AUDIT: Record<ResultatAudit, string> = {
  SUCCES: "Succès",
  REFUS: "Refusé",
  ECHEC: "Échec",
};

/** Les actions journalisées, telles que l'API les nomme (filtre « Action » du journal). */
export const ACTIONS_AUDIT = [
  "LOGIN_SUCCES",
  "LOGIN_ECHEC",
  "LOGIN_REFUSE_COMPTE_VERROUILLE",
  "LOGIN_REFUSE_COMPTE_DESACTIVE",
  "COMPTE_VERROUILLE",
  "MOT_DE_PASSE_MODIFIE",
  "MFA_ACTIVEE",
  "MFA_ECHEC",
  "DECONNEXION",
  "COMPTE_CREE",
  "COMPTE_MODIFIE",
  "ROLE_MODIFIE",
  "HABILITATION_MODIFIEE",
  "COMPTE_DESACTIVE",
  "COMPTE_REACTIVE",
  "COMPTE_REINITIALISE",
  "INCIDENT_DECLARE",
  "INCIDENT_LECTURE",
  "INCIDENT_ASSIGNE",
  "INCIDENT_REASSIGNE",
  "INCIDENT_DEMARRE",
  "INCIDENT_ESCALADE",
  "INCIDENT_RESOLU",
  "INCIDENT_REJETE",
  "INCIDENT_CLOTURE",
  "INCIDENT_RECLASSE",
  "COMMENTAIRE_AJOUTE",
  "INDICATEUR_AJOUTE",
  "PROPOSITION_RECALCULEE",
  "QUALIFICATION_VALIDEE",
  "QUALIFICATION_CORRIGEE",
  "MODIFICATION_DEMANDEE",
  "MODIFICATION_ACCEPTEE",
  "MODIFICATION_REFUSEE",
  "ACCES_REFUSE",
  "JOURNAL_VERIFIE",
] as const;
