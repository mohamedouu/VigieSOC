/** Types écrits à la main depuis docs/api/openapi.json : seulement les schémas utilisés par l'interface. */

export type NiveauClassification = "PUBLIC" | "INTERNE" | "CONFIDENTIEL" | "SECRET";

export type CodeRole = "DECLARANT" | "ANALYSTE" | "RESPONSABLE" | "ADMINISTRATEUR" | "AUDITEUR";

/** Erreur de l'API (RFC 9457, application/problem+json). `erreurs` : message par champ pour un 400 de validation. */
export interface ProblemDetail {
  status?: number;
  title?: string;
  detail?: string;
  erreurs?: Record<string, string>;
}

export interface PageDto<T> {
  contenu: T[];
  page: number;
  taille: number;
  total: number;
}

// --- Connexion ---

export type EtapeConnexion = "CHANGER_MOT_DE_PASSE" | "ENROLER_MFA" | "CODE_MFA";

export interface EtapeDto {
  etape: EtapeConnexion;
}

export interface Enrolement {
  secret: string;
  uri: string;
}

export interface MoiDto {
  id: string;
  identifiant: string;
  nomComplet: string;
  role: CodeRole;
  libelleRole: string;
  habilitation: NiveauClassification | null;
  permissions: string[];
}

// --- Incidents ---

export type StatutIncident = "NOUVEAU" | "QUALIFIE" | "ASSIGNE" | "EN_COURS" | "RESOLU" | "CLOTURE" | "REJETE";

export type Gravite = "CRITIQUE" | "ELEVEE" | "MOYENNE" | "FAIBLE" | "INFO";

export type CategorieEnisa =
  | "ABUSIVE_CONTENT"
  | "MALICIOUS_CODE"
  | "INFORMATION_GATHERING"
  | "INTRUSION_ATTEMPTS"
  | "INTRUSIONS"
  | "AVAILABILITY"
  | "INFORMATION_CONTENT_SECURITY"
  | "FRAUD"
  | "VULNERABLE"
  | "OTHER"
  | "TEST";

export type ImpactFonctionnel = "AUCUN" | "FAIBLE" | "IMPORTANT" | "CRITIQUE";

export type ImpactInformation =
  | "AUCUNE"
  | "SUSPECTE"
  | "DONNEES_PERSONNELLES"
  | "DONNEES_INTERNES_SENSIBLES"
  | "IDENTIFIANTS_ADMIN"
  | "DESTRUCTION";

export type TriIncident = "DERNIERE_ACTIVITE" | "DATE_DECLARATION" | "REFERENCE" | "GRAVITE";

export interface PersonneDto {
  id: string;
  nomComplet: string;
}

export interface AnalyseResumeDto {
  categorie: CategorieEnisa | null;
  gravite: Gravite | null;
  classification: NiveauClassification;
  analyste: PersonneDto | null;
  escalade: boolean;
}

/** `analyse` est absente quand la personne ne voit que les informations qu'elle a fournies (RG-05). */
export interface IncidentResumeDto {
  id: string;
  reference: string;
  titre: string;
  statut: StatutIncident;
  dateDeclaration: string;
  derniereActivite: string;
  analyse?: AnalyseResumeDto;
}

export interface DeclarationRequete {
  titre: string;
  description: string;
  elementsTechniques: string;
  natureDeclaree: CategorieEnisa | null;
  fichiersChiffres: boolean;
  impactFonctionnel: ImpactFonctionnel | null;
  impactInformation: ImpactInformation | null;
}

// --- Tableau de bord ---

export interface JourDto {
  jour: string;
  nombre: number;
}

export interface IncidentsTableauDto {
  ouverts: number;
  aAssigner: number;
  plusAncienAAssigner: string | null;
  aCloturer: number;
  delaiMoyenMinutes: number | null;
  delaiMoyenSemainePrecedenteMinutes: number | null;
  declaresParJour: JourDto[];
  ouvertsParGravite: Partial<Record<Gravite, number>>;
  aTraiter: IncidentResumeDto[];
}

export type EtatCompte = "ACTIF" | "VERROUILLE" | "DESACTIVE";

/** Chaque bloc n'est présent que si le rôle a la permission correspondante. */
export interface TableauDeBordDto {
  incidents?: IncidentsTableauDto;
  comptes?: Partial<Record<EtatCompte, number>>;
  journal24h?: Partial<Record<"REFUS" | "ECHEC", number>>;
}

// --- Détail d'un incident ---
// Un champ sans valeur est absent du JSON : tester la présence avec un simple `if (x)`.

export type Recuperabilite = "REGULIERE" | "AVEC_RENFORT" | "ETENDUE" | "IMPOSSIBLE";

export type TypeEvenement =
  | "DECLARATION"
  | "DEMARRAGE"
  | "RESOLUTION"
  | "CLOTURE"
  | "REJET"
  | "DEMANDE"
  | "DEMANDE_ACCEPTEE"
  | "DEMANDE_REFUSEE"
  | "PROPOSITION_RECALCULEE"
  | "QUALIFICATION"
  | "A_REEVALUER"
  | "AFFECTATION"
  | "REAFFECTATION"
  | "ESCALADE"
  | "RECLASSEMENT"
  | "COMMENTAIRE"
  | "INDICATEUR";

export interface TechniqueDto {
  identifiant: string;
  nom: string;
}

export interface IndicateurDto {
  type: string;
  valeur: string;
}

export interface AnalyseDto {
  categorie: CategorieEnisa | null;
  gravite: Gravite | null;
  classification: NiveauClassification;
  recuperabilite: Recuperabilite | null;
  techniques: TechniqueDto[];
  analyste: PersonneDto | null;
  resoluPar: PersonneDto | null;
  cloturePar: PersonneDto | null;
  escaladeLe: string | null;
  compteRendu: string | null;
  motifRejet: string | null;
  indicateurs: IndicateurDto[];
}

/** `auteur` et les valeurs sont absents dans la vue limitée du déclarant (phrase neutre). */
export interface EvenementDto {
  type: TypeEvenement;
  date: string;
  description: string;
  auteur: PersonneDto | null;
  valeurAvant: string | null;
  valeurApres: string | null;
}

export interface CommentaireDto {
  id: string;
  auteur: PersonneDto;
  contenu: string;
  date: string;
}

export interface IncidentDto {
  id: string;
  reference: string;
  titre: string;
  description: string;
  elementsTechniques: string | null;
  natureDeclaree: CategorieEnisa | null;
  fichiersChiffres: boolean;
  impactFonctionnel: ImpactFonctionnel | null;
  impactInformation: ImpactInformation | null;
  source: "DECLARATION" | "WAZUH";
  declarant: PersonneDto | null;
  statut: StatutIncident;
  dateDeclaration: string;
  dateResolution: string | null;
  dateCloture: string | null;
  derniereActivite: string;
  commentaires: CommentaireDto[];
  chronologie: EvenementDto[];
  /** Absente dans la vue limitée (RG-05). */
  analyse: AnalyseDto | null;
}

export interface AnalysteDto {
  id: string;
  nomComplet: string;
  habilitation: NiveauClassification;
  incidentsOuverts: number;
}

export interface RegleDto {
  code: string;
  explication: string;
}

export interface PropositionDto {
  categorie: CategorieEnisa;
  gravite: Gravite;
  classification: NiveauClassification;
  technique: TechniqueDto | null;
  regles: RegleDto[];
  statut: "PROPOSEE" | "VALIDEE" | "CORRIGEE";
  justificationCorrection: string | null;
  dateCalcul: string;
  dateDecision: string | null;
  validePar: PersonneDto | null;
  techniquesPossibles: TechniqueDto[];
}

export interface QualificationRequete {
  categorie: CategorieEnisa;
  gravite: Gravite;
  classification: NiveauClassification;
  techniques: string[];
  justification: string | null;
}

// --- Demandes de modification ---

export type ChampModifiable =
  | "TITRE"
  | "DESCRIPTION"
  | "NATURE_DECLAREE"
  | "ELEMENTS_TECHNIQUES"
  | "IMPACT_FONCTIONNEL"
  | "IMPACT_INFORMATION";

export type StatutDemande = "EN_ATTENTE" | "ACCEPTEE" | "REFUSEE";

export interface DemandeDto {
  id: string;
  champ: ChampModifiable;
  ancienneValeur: string | null;
  nouvelleValeur: string;
  justification: string;
  statut: StatutDemande;
  demandeur: PersonneDto;
  dateDemande: string;
  decideur: PersonneDto | null;
  dateDecision: string | null;
  motifRefus: string | null;
}

export interface DemandeRequete {
  champ: ChampModifiable;
  nouvelleValeur: string;
  justification: string;
}

// --- Journal d'audit ---

export type ResultatAudit = "SUCCES" | "REFUS" | "ECHEC";

export interface EvenementAudit {
  numero: number;
  horodatage: string;
  /** Absent pour une action sans personne connectée (échec de connexion). */
  acteur?: string;
  action: string;
  ressource?: string;
  resultat: ResultatAudit;
  details?: string;
  hashPrecedent: string;
  hash: string;
}

export interface VerificationJournalDto {
  intact: boolean;
  lignesVerifiees: number;
  premiereLigneAlteree?: number;
}

// --- Comptes ---

export interface UtilisateurDto {
  id: string;
  identifiant: string;
  nomComplet: string;
  email: string;
  role: CodeRole;
  libelleRole: string;
  habilitation?: NiveauClassification;
  etat: EtatCompte;
  mfaActive: boolean;
}

export interface CreationCompteRequete {
  nomComplet: string;
  identifiant: string;
  email: string;
  role: CodeRole;
  habilitation: NiveauClassification | null;
}

/** Seuls les champs présents changent. */
export interface ModificationCompteRequete {
  role?: CodeRole;
  habilitation?: NiveauClassification;
  actif?: boolean;
}

export interface CompteCreeDto {
  utilisateur: UtilisateurDto;
  motDePasseTemporaire: string;
}

export interface CompteReinitialiseDto {
  motDePasseTemporaire: string;
}
